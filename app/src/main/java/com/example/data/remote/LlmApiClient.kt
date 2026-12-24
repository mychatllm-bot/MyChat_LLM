package com.example.data.remote

import com.example.data.local.ProtocolType
import com.example.data.local.ProviderEntity
import com.example.data.security.RequestRateLimiter
import com.example.data.security.SecurityGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

/**
 * Hardened streaming HTTP client for Ollama Native and OpenAI-Compatible APIs.
 *
 * Security protections:
 * - Strict HTTPS enforcement for remote hosts (loopback HTTP allowed for local testing).
 * - Automatic redirects disabled so Bearer API keys are never forwarded or downgraded.
 * - Client-side sliding-window rate limiting to prevent accidental request flooding.
 * - Bounded timeouts, bounded context window, and bounded response size caps.
 * - No HTTP body/header logging interceptors; errors redact any echoed secrets.
 */
class LlmApiClient {

  private val httpClient: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .writeTimeout(20, TimeUnit.SECONDS)
    .readTimeout(90, TimeUnit.SECONDS)
    .callTimeout(180, TimeUnit.SECONDS)
    .followRedirects(false)
    .followSslRedirects(false)
    .retryOnConnectionFailure(false)
    .build()

  private val chatRateLimiter = RequestRateLimiter(
    maxRequestsPerWindow = 12,
    windowMs = 60_000L,
    minIntervalMs = 800L
  )

  private val testRateLimiter = RequestRateLimiter(
    maxRequestsPerWindow = 6,
    windowMs = 60_000L,
    minIntervalMs = 1_500L
  )

  private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

  fun streamChat(config: ChatRequestConfig): Flow<StreamEvent> = callbackFlow {
    val validation = SecurityGuard.validateEndpointUrl(config.provider.baseUrl)
    if (!validation.isValid) {
      trySend(StreamEvent.Failed(validation.error ?: "Invalid server URL."))
      close()
      return@callbackFlow
    }

    val safeModel = SecurityGuard.sanitizeModelId(config.modelId)
    if (!SecurityGuard.isValidModelId(safeModel)) {
      trySend(StreamEvent.Failed("Select or enter a valid model ID before sending."))
      close()
      return@callbackFlow
    }

    val keyError = SecurityGuard.validateApiKey(config.apiKey)
    if (keyError != null) {
      trySend(StreamEvent.Failed(keyError))
      close()
      return@callbackFlow
    }
    if (config.provider.requiresApiKey && config.apiKey.isBlank()) {
      trySend(StreamEvent.Failed("Add your API key for ${config.provider.name} in Settings."))
      close()
      return@callbackFlow
    }

    val decision = chatRateLimiter.tryAcquire(config.provider.id)
    if (!decision.allowed) {
      val secs = ((decision.retryAfterMs + 999) / 1000).coerceAtLeast(1)
      trySend(StreamEvent.Failed("Sending too fast. Please wait ${secs}s before trying again."))
      close()
      return@callbackFlow
    }

    val startMs = System.currentTimeMillis()
    val url = buildChatEndpoint(validation.normalizedUrl, config.provider.protocolType)
    val sanitizedConfig = config.copy(
      modelId = safeModel,
      messages = config.messages.takeLast(SecurityGuard.MAX_CONTEXT_MESSAGES).map { msg ->
        msg.copy(content = SecurityGuard.sanitizeText(msg.content, SecurityGuard.MAX_PROMPT_LENGTH))
      }
    )
    val bodyJson = buildChatPayload(sanitizedConfig)

    val requestBuilder = Request.Builder()
      .url(url)
      .post(bodyJson.toString().toRequestBody(jsonMediaType))
      .header(
        "Accept",
        if (sanitizedConfig.stream) "text/event-stream, application/x-ndjson, application/json" else "application/json"
      )
      .header("Content-Type", "application/json")
      .header("X-Requested-With", "MychatLLM")

    if (config.apiKey.isNotBlank()) {
      requestBuilder.header("Authorization", "Bearer ${config.apiKey.trim()}")
    }

    val call = httpClient.newCall(requestBuilder.build())
    call.enqueue(object : Callback {
      override fun onFailure(call: Call, e: IOException) {
        if (!call.isCanceled()) {
          val msg = SecurityGuard.redactSecrets(friendlyNetworkError(e, config.provider), config.apiKey)
          trySend(StreamEvent.Failed(msg))
        }
        close()
      }

      override fun onResponse(call: Call, response: Response) {
        response.use { res ->
          if (res.code in 300..399) {
            trySend(StreamEvent.Failed("Server returned a redirect (HTTP ${res.code}). Redirects are blocked to protect your API key. Verify the exact base URL."))
            close()
            return
          }
          if (!res.isSuccessful) {
            val rawErr = readBoundedString(res, 16_384)
            trySend(StreamEvent.Failed(parseHttpError(res.code, rawErr, config.provider, config.apiKey)))
            close()
            return
          }

          val contentType = res.header("Content-Type").orEmpty().lowercase()
          if (contentType.isNotEmpty() && !isAllowedResponseContentType(contentType)) {
            trySend(StreamEvent.Failed("Unexpected response format ($contentType). Verify the provider URL and protocol."))
            close()
            return
          }

          val body = res.body
          if (body == null) {
            trySend(StreamEvent.Failed("Empty response received from server."))
            close()
            return
          }

          try {
            if (!sanitizedConfig.stream) {
              val raw = readBoundedString(res, SecurityGuard.MAX_RESPONSE_BYTES)
              handleNonStreamingResponse(raw, config.provider.protocolType, config.apiKey, startMs) { trySend(it) }
            } else {
              val source = body.source()
              var totalTokens = 0
              var totalBytesRead = 0L
              when (config.provider.protocolType) {
                ProtocolType.OLLAMA_NATIVE -> {
                  while (!source.exhausted() && !call.isCanceled()) {
                    val line = source.readUtf8Line()?.trim() ?: continue
                    totalBytesRead += line.length
                    if (totalBytesRead > SecurityGuard.MAX_RESPONSE_BYTES) {
                      trySend(StreamEvent.Failed("Response exceeded the 1 MB safety limit and was stopped."))
                      close()
                      return
                    }
                    if (line.isEmpty()) continue
                    val obj = runCatching { JSONObject(line) }.getOrNull() ?: continue
                    val errorMsg = obj.optString("error", "")
                    if (errorMsg.isNotBlank()) {
                      trySend(StreamEvent.Failed(SecurityGuard.redactSecrets(errorMsg, config.apiKey)))
                      close()
                      return
                    }
                    val msgObj = obj.optJSONObject("message")
                    val thinkingChunk = msgObj?.optString("thinking", "").orEmpty()
                    if (thinkingChunk.isNotEmpty()) {
                      trySend(StreamEvent.ThinkingDelta(thinkingChunk))
                    }
                    val contentChunk = msgObj?.optString("content", "").orEmpty()
                    if (contentChunk.isNotEmpty()) {
                      trySend(StreamEvent.Delta(contentChunk))
                    }
                    if (obj.optBoolean("done", false)) {
                      totalTokens = obj.optInt("eval_count", 0)
                      break
                    }
                  }
                }

                ProtocolType.OPENAI_COMPATIBLE -> {
                  val rawFallback = StringBuilder()
                  var sawSseData = false
                  while (!source.exhausted() && !call.isCanceled()) {
                    val line = source.readUtf8Line() ?: break
                    totalBytesRead += line.length
                    if (totalBytesRead > SecurityGuard.MAX_RESPONSE_BYTES) {
                      trySend(StreamEvent.Failed("Response exceeded the 1 MB safety limit and was stopped."))
                      close()
                      return
                    }
                    val trimmed = line.trim()
                    if (trimmed.isEmpty() || trimmed.startsWith(":")) continue
                    if (trimmed.startsWith("data:")) {
                      sawSseData = true
                      val payload = trimmed.removePrefix("data:").trim()
                      if (payload == "[DONE]") break
                      val obj = runCatching { JSONObject(payload) }.getOrNull() ?: continue
                      val errorObj = obj.optJSONObject("error")
                      if (errorObj != null) {
                        val msg = errorObj.optString("message", "Stream error from provider.")
                        trySend(StreamEvent.Failed(SecurityGuard.redactSecrets(msg, config.apiKey)))
                        close()
                        return
                      }
                      val usage = obj.optJSONObject("usage")
                      if (usage != null) {
                        val c = usage.optInt("completion_tokens", 0)
                        if (c > 0) totalTokens = c
                      }
                      val choices = obj.optJSONArray("choices")
                      if (choices != null && choices.length() > 0) {
                        val delta = choices.getJSONObject(0).optJSONObject("delta")
                        if (delta != null) {
                          val reasoning = delta.optString("reasoning_content", "")
                            .ifEmpty { delta.optString("reasoning", "") }
                          if (reasoning.isNotEmpty()) {
                            trySend(StreamEvent.ThinkingDelta(reasoning))
                          }
                          val content = delta.optString("content", "")
                          if (content.isNotEmpty()) {
                            trySend(StreamEvent.Delta(content))
                          }
                        }
                      }
                    } else if (!sawSseData) {
                      rawFallback.append(line)
                    }
                  }
                  if (!sawSseData && rawFallback.isNotBlank()) {
                    handleNonStreamingResponse(
                      rawFallback.toString(),
                      ProtocolType.OPENAI_COMPATIBLE,
                      config.apiKey,
                      startMs
                    ) { trySend(it) }
                    close()
                    return
                  }
                }
              }
              if (!call.isCanceled()) {
                trySend(
                  StreamEvent.Completed(
                    tokenCount = totalTokens,
                    durationMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                  )
                )
              }
            }
          } catch (e: IOException) {
            if (!call.isCanceled()) {
              trySend(StreamEvent.Failed(SecurityGuard.redactSecrets(friendlyNetworkError(e, config.provider), config.apiKey)))
            }
          } catch (e: Exception) {
            if (!call.isCanceled()) {
              trySend(StreamEvent.Failed(SecurityGuard.redactSecrets(e.message ?: "Unexpected error parsing response.", config.apiKey)))
            }
          } finally {
            close()
          }
        }
      }
    })

    awaitClose {
      call.cancel()
    }
  }.flowOn(Dispatchers.IO)

  suspend fun testAndFetchModels(
    baseUrl: String,
    protocol: ProtocolType,
    apiKey: String
  ): ConnectionTestResult = withContext(Dispatchers.IO) {
    val validation = SecurityGuard.validateEndpointUrl(baseUrl)
    if (!validation.isValid) {
      return@withContext ConnectionTestResult(
        ok = false,
        latencyMs = 0L,
        message = validation.error ?: "Invalid server URL."
      )
    }

    val keyError = SecurityGuard.validateApiKey(apiKey)
    if (keyError != null) {
      return@withContext ConnectionTestResult(ok = false, latencyMs = 0L, message = keyError)
    }

    val decision = testRateLimiter.tryAcquire("test_${validation.normalizedUrl}")
    if (!decision.allowed) {
      val secs = ((decision.retryAfterMs + 999) / 1000).coerceAtLeast(1)
      return@withContext ConnectionTestResult(
        ok = false,
        latencyMs = 0L,
        message = "Please wait ${secs}s before testing again."
      )
    }

    val endpoint = buildModelsEndpoint(validation.normalizedUrl, protocol)
    val startMs = System.currentTimeMillis()
    val requestBuilder = Request.Builder()
      .url(endpoint)
      .get()
      .header("Accept", "application/json")
      .header("X-Requested-With", "MychatLLM")
    if (apiKey.isNotBlank()) {
      requestBuilder.header("Authorization", "Bearer ${apiKey.trim()}")
    }

    return@withContext try {
      httpClient.newCall(requestBuilder.build()).execute().use { res ->
        val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        if (res.code in 300..399) {
          return@withContext ConnectionTestResult(
            ok = false,
            latencyMs = latency,
            message = "Server returned a redirect (HTTP ${res.code}). Redirects are blocked to protect your API key."
          )
        }
        val raw = readBoundedString(res, SecurityGuard.MAX_MODELS_RESPONSE_BYTES)
        if (!res.isSuccessful) {
          val dummy = ProviderEntity(
            id = "tmp", name = "server", presetId = "custom", protocol = protocol.name,
            baseUrl = validation.normalizedUrl, defaultModel = "", requiresApiKey = false
          )
          return@withContext ConnectionTestResult(
            ok = false,
            latencyMs = latency,
            message = parseHttpError(res.code, raw, dummy, apiKey)
          )
        }
        val models = parseModelsResponse(raw, protocol)
        val msg = if (models.isEmpty()) {
          "Connected (${latency}ms), but no models were returned."
        } else {
          "Connected (${latency}ms) · ${models.size} ${if (models.size == 1) "model" else "models"} found"
        }
        ConnectionTestResult(ok = true, latencyMs = latency, models = models, message = msg)
      }
    } catch (e: IOException) {
      val dummy = ProviderEntity(
        id = "tmp", name = "server", presetId = "custom", protocol = protocol.name,
        baseUrl = validation.normalizedUrl, defaultModel = "", requiresApiKey = false
      )
      ConnectionTestResult(
        ok = false,
        latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
        message = SecurityGuard.redactSecrets(friendlyNetworkError(e, dummy), apiKey)
      )
    } catch (e: Exception) {
      ConnectionTestResult(
        ok = false,
        latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
        message = SecurityGuard.redactSecrets(e.message ?: "Failed to connect.", apiKey)
      )
    }
  }

  private fun isAllowedResponseContentType(contentType: String): Boolean {
    return contentType.contains("json") ||
      contentType.contains("event-stream") ||
      contentType.contains("ndjson") ||
      contentType.startsWith("text/plain")
  }

  private fun readBoundedString(response: Response, maxBytes: Int): String {
    val body = response.body ?: return ""
    val source = body.source()
    source.request(maxBytes.toLong() + 1L)
    val available = minOf(source.buffer.size, maxBytes.toLong())
    return source.buffer.snapshot(available.toInt()).utf8()
  }

  private fun buildChatEndpoint(normalizedUrl: String, protocol: ProtocolType): String {
    return when (protocol) {
      ProtocolType.OLLAMA_NATIVE -> when {
        normalizedUrl.endsWith("/api/chat") -> normalizedUrl
        normalizedUrl.endsWith("/api") -> "$normalizedUrl/chat"
        else -> "$normalizedUrl/api/chat"
      }

      ProtocolType.OPENAI_COMPATIBLE -> when {
        normalizedUrl.endsWith("/chat/completions") -> normalizedUrl
        normalizedUrl.endsWith("/v1") || normalizedUrl.endsWith("/openai") -> "$normalizedUrl/chat/completions"
        normalizedUrl.matches(Regex(".*/v\\d+$")) -> "$normalizedUrl/chat/completions"
        else -> "$normalizedUrl/v1/chat/completions"
      }
    }
  }

  private fun buildModelsEndpoint(normalizedUrl: String, protocol: ProtocolType): String {
    return when (protocol) {
      ProtocolType.OLLAMA_NATIVE -> when {
        normalizedUrl.endsWith("/api/tags") -> normalizedUrl
        normalizedUrl.endsWith("/api") -> "$normalizedUrl/tags"
        else -> "$normalizedUrl/api/tags"
      }

      ProtocolType.OPENAI_COMPATIBLE -> when {
        normalizedUrl.endsWith("/models") -> normalizedUrl
        normalizedUrl.endsWith("/v1") || normalizedUrl.endsWith("/openai") -> "$normalizedUrl/models"
        normalizedUrl.matches(Regex(".*/v\\d+$")) -> "$normalizedUrl/models"
        else -> "$normalizedUrl/v1/models"
      }
    }
  }

  private fun buildChatPayload(config: ChatRequestConfig): JSONObject {
    val messagesArray = JSONArray()
    config.messages.forEach { msg ->
      messagesArray.put(
        JSONObject()
          .put("role", msg.role)
          .put("content", msg.content)
      )
    }

    return when (config.provider.protocolType) {
      ProtocolType.OLLAMA_NATIVE -> {
        val options = JSONObject()
          .put("temperature", config.temperature.toDouble())
          .put("top_p", config.ollamaTopP.toDouble())
          .put("repeat_penalty", config.ollamaRepeatPenalty.toDouble())
        if (config.maxTokens > 0) {
          options.put("num_predict", config.maxTokens)
        }
        if (config.ollamaNumCtx > 0) {
          options.put("num_ctx", config.ollamaNumCtx)
        }
        JSONObject()
          .put("model", config.modelId)
          .put("messages", messagesArray)
          .put("stream", config.stream)
          .put("keep_alive", config.ollamaKeepAlive.ifBlank { "5m" })
          .put("options", options)
      }

      ProtocolType.OPENAI_COMPATIBLE -> {
        val json = JSONObject()
          .put("model", config.modelId)
          .put("messages", messagesArray)
          .put("stream", config.stream)
          .put("temperature", config.temperature.toDouble())
        if (config.maxTokens > 0) {
          json.put("max_tokens", config.maxTokens)
        }
        json
      }
    }
  }

  private fun handleNonStreamingResponse(
    raw: String,
    protocol: ProtocolType,
    apiKey: String,
    startMs: Long,
    emit: (StreamEvent) -> Unit
  ) {
    val obj = JSONObject(raw)
    var tokens = 0
    when (protocol) {
      ProtocolType.OLLAMA_NATIVE -> {
        val error = obj.optString("error", "")
        if (error.isNotBlank()) {
          emit(StreamEvent.Failed(SecurityGuard.redactSecrets(error, apiKey)))
          return
        }
        val msg = obj.optJSONObject("message")
        val thinking = msg?.optString("thinking", "").orEmpty()
        val content = msg?.optString("content", "").orEmpty()
        if (thinking.isNotEmpty()) emit(StreamEvent.ThinkingDelta(thinking))
        if (content.isNotEmpty()) emit(StreamEvent.Delta(content))
        tokens = obj.optInt("eval_count", 0)
      }

      ProtocolType.OPENAI_COMPATIBLE -> {
        val err = obj.optJSONObject("error")
        if (err != null) {
          emit(StreamEvent.Failed(SecurityGuard.redactSecrets(err.optString("message", "Provider returned an error."), apiKey)))
          return
        }
        val choices = obj.optJSONArray("choices")
        if (choices != null && choices.length() > 0) {
          val msg = choices.getJSONObject(0).optJSONObject("message")
          val reasoning = msg?.optString("reasoning_content", "")
            ?.ifEmpty { msg.optString("reasoning", "") }.orEmpty()
          val content = msg?.optString("content", "").orEmpty()
          if (reasoning.isNotEmpty()) emit(StreamEvent.ThinkingDelta(reasoning))
          if (content.isNotEmpty()) emit(StreamEvent.Delta(content))
        }
        tokens = obj.optJSONObject("usage")?.optInt("completion_tokens", 0) ?: 0
      }
    }
    emit(StreamEvent.Completed(tokens, (System.currentTimeMillis() - startMs).coerceAtLeast(1L)))
  }

  private fun parseModelsResponse(raw: String, protocol: ProtocolType): List<String> {
    return runCatching {
      val obj = JSONObject(raw)
      val list = mutableListOf<String>()
      when (protocol) {
        ProtocolType.OLLAMA_NATIVE -> {
          val arr = obj.optJSONArray("models")
          if (arr != null) {
            for (i in 0 until minOf(arr.length(), SecurityGuard.MAX_MODELS_RETURNED)) {
              val item = arr.optJSONObject(i)
              val name = item?.optString("name", "").orEmpty().ifEmpty { item?.optString("model", "").orEmpty() }
              val safe = SecurityGuard.sanitizeModelId(name)
              if (SecurityGuard.isValidModelId(safe)) list.add(safe)
            }
          }
        }

        ProtocolType.OPENAI_COMPATIBLE -> {
          val arr = obj.optJSONArray("data")
          if (arr != null) {
            for (i in 0 until minOf(arr.length(), SecurityGuard.MAX_MODELS_RETURNED)) {
              val safe = SecurityGuard.sanitizeModelId(arr.optJSONObject(i)?.optString("id", "").orEmpty())
              if (SecurityGuard.isValidModelId(safe)) list.add(safe)
            }
          }
        }
      }
      list.distinct().sorted()
    }.getOrDefault(emptyList())
  }

  private fun parseHttpError(code: Int, rawBody: String, provider: ProviderEntity, apiKey: String): String {
    val serverMessage = runCatching {
      val obj = JSONObject(rawBody)
      obj.optJSONObject("error")?.optString("message", "").orEmpty()
        .ifEmpty { obj.optString("error", "") }
        .ifEmpty { obj.optString("message", "") }
    }.getOrDefault("").trim()
    val safeMsg = SecurityGuard.redactSecrets(serverMessage, apiKey).take(220)

    return when (code) {
      401, 403 -> safeMsg.ifEmpty { "Authentication failed (HTTP $code). Double-check your API key for ${provider.name}." }
      404 -> safeMsg.ifEmpty { "Endpoint or model not found (HTTP 404). Verify the base URL and model name." }
      429 -> safeMsg.ifEmpty { "Rate limit reached (HTTP 429). Wait a moment and try again." }
      in 500..599 -> safeMsg.ifEmpty { "Server error (HTTP $code) from ${provider.name}. Try again shortly." }
      else -> safeMsg.ifEmpty { "Request failed with HTTP $code." }
    }
  }

  private fun friendlyNetworkError(e: IOException, provider: ProviderEntity): String {
    return when (e) {
      is UnknownHostException -> "Could not resolve host for ${provider.name}. Check your internet connection or URL."
      is ConnectException -> "Connection refused by ${provider.baseUrl}. Make sure the server is running and reachable."
      is SocketTimeoutException -> "Connection timed out. Large models may still be loading — try again."
      is SSLException -> "Secure connection (TLS) failed. Check that the endpoint supports valid HTTPS."
      else -> e.message?.take(180) ?: "Network error while contacting ${provider.name}."
    }
  }
}
