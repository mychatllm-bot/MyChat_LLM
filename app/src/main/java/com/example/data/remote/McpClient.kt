package com.example.data.remote

import com.example.data.security.RequestRateLimiter
import com.example.data.security.SecurityGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

enum class McpAuthMode(val label: String) {
  NO_AUTH("No auth"),
  BEARER("Bearer token"),
  API_KEY_HEADER("API key header");

  companion object {
    fun fromName(raw: String?): McpAuthMode {
      return entries.firstOrNull { it.name == raw } ?: NO_AUTH
    }
  }
}

data class McpHeaderEntry(
  val name: String = "",
  val value: String = ""
)

data class McpConnectionConfig(
  val authMode: McpAuthMode = McpAuthMode.NO_AUTH,
  val authSecret: String = "",
  val apiKeyHeaderName: String = DEFAULT_API_KEY_HEADER,
  val customHeaders: List<McpHeaderEntry> = emptyList()
) {
  companion object {
    const val DEFAULT_API_KEY_HEADER = "X-API-Key"
  }
}

data class McpToolInfo(
  val name: String,
  val description: String
)

data class McpTestResult(
  val ok: Boolean,
  val latencyMs: Long,
  val serverName: String = "",
  val tools: List<McpToolInfo> = emptyList(),
  val message: String
)

object McpHeaderCodec {
  fun encode(headers: List<McpHeaderEntry>): String {
    val arr = JSONArray()
    headers
      .filter { it.name.isNotBlank() }
      .take(SecurityGuard.MAX_CUSTOM_HEADERS)
      .forEach { entry ->
        arr.put(
          JSONObject()
            .put("name", entry.name.trim())
            .put("value", entry.value.trim())
        )
      }
    return arr.toString()
  }

  fun decode(rawJson: String): List<McpHeaderEntry> {
    if (rawJson.isBlank()) return emptyList()
    return runCatching {
      val arr = JSONArray(rawJson)
      buildList {
        for (i in 0 until minOf(arr.length(), SecurityGuard.MAX_CUSTOM_HEADERS)) {
          val obj = arr.optJSONObject(i) ?: continue
          val name = obj.optString("name", "").trim()
          val value = obj.optString("value", "").trim()
          if (name.isNotBlank()) add(McpHeaderEntry(name, value))
        }
      }
    }.getOrDefault(emptyList())
  }
}

object McpToolCodec {
  fun encode(tools: List<McpToolInfo>): String {
    val arr = JSONArray()
    tools.take(100).forEach { tool ->
      arr.put(
        JSONObject()
          .put("name", SecurityGuard.sanitizeText(tool.name, 80))
          .put("description", SecurityGuard.sanitizeText(tool.description, 240))
      )
    }
    return arr.toString()
  }

  fun decode(rawJson: String): List<McpToolInfo> {
    if (rawJson.isBlank()) return emptyList()
    return runCatching {
      val arr = JSONArray(rawJson)
      buildList {
        for (i in 0 until minOf(arr.length(), 100)) {
          val obj = arr.optJSONObject(i) ?: continue
          val name = SecurityGuard.sanitizeText(obj.optString("name", ""), 80)
          val desc = SecurityGuard.sanitizeText(obj.optString("description", ""), 240)
          if (name.isNotBlank()) add(McpToolInfo(name, desc))
        }
      }
    }.getOrDefault(emptyList())
  }
}

/**
 * Hardened Model Context Protocol (MCP) Streamable HTTP client implementing JSON-RPC 2.0
 * `initialize` and `tools/list` discovery. Rejects legacy SSE endpoints and does not
 * execute local shell/stdio binaries.
 */
class McpClient {

  private val httpClient: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .writeTimeout(15, TimeUnit.SECONDS)
    .readTimeout(30, TimeUnit.SECONDS)
    .callTimeout(45, TimeUnit.SECONDS)
    .followRedirects(false)
    .followSslRedirects(false)
    .retryOnConnectionFailure(false)
    .build()

  private val rateLimiter = RequestRateLimiter(
    maxRequestsPerWindow = 6,
    windowMs = 60_000L,
    minIntervalMs = 1_500L
  )

  private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

  suspend fun testAndDiscoverTools(
    serverUrl: String,
    bearerToken: String
  ): McpTestResult = testAndDiscoverTools(
    serverUrl = serverUrl,
    config = McpConnectionConfig(
      authMode = if (bearerToken.isNotBlank()) McpAuthMode.BEARER else McpAuthMode.NO_AUTH,
      authSecret = bearerToken
    )
  )

  suspend fun testAndDiscoverTools(
    serverUrl: String,
    config: McpConnectionConfig
  ): McpTestResult = withContext(Dispatchers.IO) {
    val validation = SecurityGuard.validateMcpEndpointUrl(serverUrl)
    if (!validation.isValid) {
      return@withContext McpTestResult(
        ok = false,
        latencyMs = 0L,
        message = validation.error ?: "Invalid MCP server URL."
      )
    }

    val secretError = SecurityGuard.validateApiKey(config.authSecret)
    if (secretError != null) {
      return@withContext McpTestResult(ok = false, latencyMs = 0L, message = secretError)
    }

    if (config.authMode == McpAuthMode.API_KEY_HEADER) {
      val hdrErr = SecurityGuard.validateHttpHeaderName(
        config.apiKeyHeaderName.ifBlank { McpConnectionConfig.DEFAULT_API_KEY_HEADER },
        allowAuthorization = true
      )
      if (hdrErr != null) {
        return@withContext McpTestResult(ok = false, latencyMs = 0L, message = hdrErr)
      }
    }

    val validatedHeaders = mutableListOf<McpHeaderEntry>()
    for (entry in config.customHeaders) {
      if (entry.name.isBlank() && entry.value.isBlank()) continue
      val nameErr = SecurityGuard.validateHttpHeaderName(entry.name)
      if (nameErr != null) {
        return@withContext McpTestResult(ok = false, latencyMs = 0L, message = nameErr)
      }
      val valErr = SecurityGuard.validateHttpHeaderValue(entry.value)
      if (valErr != null) {
        return@withContext McpTestResult(ok = false, latencyMs = 0L, message = valErr)
      }
      validatedHeaders.add(McpHeaderEntry(entry.name.trim(), entry.value.trim()))
    }

    val secretsToRedact = buildList {
      if (config.authSecret.isNotBlank()) add(config.authSecret)
      validatedHeaders.forEach { if (it.value.isNotBlank()) add(it.value) }
    }

    val decision = rateLimiter.tryAcquire("mcp_${validation.normalizedUrl}")
    if (!decision.allowed) {
      val secs = ((decision.retryAfterMs + 999) / 1000).coerceAtLeast(1)
      return@withContext McpTestResult(
        ok = false,
        latencyMs = 0L,
        message = "Please wait ${secs}s before testing this MCP server again."
      )
    }

    val startMs = System.currentTimeMillis()
    return@withContext try {
      // Step 1: JSON-RPC 2.0 initialize
      val initPayload = JSONObject()
        .put("jsonrpc", "2.0")
        .put("id", 1)
        .put("method", "initialize")
        .put(
          "params",
          JSONObject()
            .put("protocolVersion", "2025-03-26")
            .put("capabilities", JSONObject())
            .put(
              "clientInfo",
              JSONObject()
                .put("name", "MychatLLM")
                .put("version", "1.0.0")
            )
        )

      val (initObj, sessionId, initError) = postJsonRpc(
        url = validation.normalizedUrl,
        payload = initPayload,
        config = config.copy(customHeaders = validatedHeaders),
        sessionId = null
      )

      val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
      if (initError != null || initObj == null) {
        return@withContext McpTestResult(
          ok = false,
          latencyMs = latency,
          message = SecurityGuard.redactSecrets(initError ?: "Invalid MCP initialize response.", secretsToRedact)
        )
      }

      val rpcErr = initObj.optJSONObject("error")
      if (rpcErr != null) {
        return@withContext McpTestResult(
          ok = false,
          latencyMs = latency,
          message = SecurityGuard.redactSecrets(rpcErr.optString("message", "MCP initialize failed."), secretsToRedact)
        )
      }

      val serverName = initObj.optJSONObject("result")
        ?.optJSONObject("serverInfo")
        ?.optString("name", "")
        .orEmpty()
        .let { SecurityGuard.sanitizeText(it, 60) }

      // Step 2: Best-effort JSON-RPC 2.0 tools/list
      val listPayload = JSONObject()
        .put("jsonrpc", "2.0")
        .put("id", 2)
        .put("method", "tools/list")
        .put("params", JSONObject())

      val (toolsObj, _, _) = postJsonRpc(
        url = validation.normalizedUrl,
        payload = listPayload,
        config = config.copy(customHeaders = validatedHeaders),
        sessionId = sessionId
      )

      val tools = mutableListOf<McpToolInfo>()
      val toolsArray = toolsObj?.optJSONObject("result")?.optJSONArray("tools")
      if (toolsArray != null) {
        for (i in 0 until minOf(toolsArray.length(), 100)) {
          val item = toolsArray.optJSONObject(i) ?: continue
          val name = SecurityGuard.sanitizeText(item.optString("name", ""), 80)
          val desc = SecurityGuard.sanitizeText(item.optString("description", ""), 240)
          if (name.isNotBlank()) tools.add(McpToolInfo(name, desc))
        }
      }

      val label = serverName.ifBlank { "MCP server" }
      val summary = "$label connected (${latency}ms) · ${tools.size} ${if (tools.size == 1) "tool" else "tools"} found"
      McpTestResult(
        ok = true,
        latencyMs = latency,
        serverName = serverName,
        tools = tools,
        message = summary
      )
    } catch (e: IOException) {
      val msg = when (e) {
        is UnknownHostException -> "Could not resolve MCP server host."
        is ConnectException -> "Connection refused by MCP server."
        is SocketTimeoutException -> "MCP server connection timed out."
        is SSLException -> "Secure TLS connection failed."
        else -> e.message ?: "Network error contacting MCP server."
      }
      McpTestResult(
        ok = false,
        latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
        message = SecurityGuard.redactSecrets(msg, secretsToRedact)
      )
    } catch (e: Exception) {
      McpTestResult(
        ok = false,
        latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
        message = SecurityGuard.redactSecrets(e.message ?: "Failed to verify MCP server.", secretsToRedact)
      )
    }
  }

  private data class RpcResponse(
    val json: JSONObject?,
    val sessionId: String?,
    val error: String?
  )

  private fun postJsonRpc(
    url: String,
    payload: JSONObject,
    config: McpConnectionConfig,
    sessionId: String?
  ): RpcResponse {
    val reqBuilder = Request.Builder()
      .url(url)
      .post(payload.toString().toRequestBody(jsonMediaType))
      .header("Accept", "application/json, text/event-stream")
      .header("Content-Type", "application/json")

    when (config.authMode) {
      McpAuthMode.NO_AUTH -> Unit
      McpAuthMode.BEARER -> {
        if (config.authSecret.isNotBlank()) {
          reqBuilder.header("Authorization", "Bearer ${config.authSecret.trim()}")
        }
      }
      McpAuthMode.API_KEY_HEADER -> {
        val headerName = config.apiKeyHeaderName.trim().ifBlank { McpConnectionConfig.DEFAULT_API_KEY_HEADER }
        if (config.authSecret.isNotBlank()) {
          reqBuilder.header(headerName, config.authSecret.trim())
        }
      }
    }

    config.customHeaders.forEach { entry ->
      if (entry.name.isNotBlank()) {
        reqBuilder.header(entry.name.trim(), entry.value.trim())
      }
    }

    if (!sessionId.isNullOrBlank()) {
      reqBuilder.header("Mcp-Session-Id", sessionId.trim())
    }

    httpClient.newCall(reqBuilder.build()).execute().use { res ->
      if (res.code in 300..399) {
        return RpcResponse(null, null, "Redirects (HTTP ${res.code}) are blocked for security.")
      }
      val newSession = res.header("Mcp-Session-Id")?.take(128) ?: sessionId
      val raw = readBounded(res, SecurityGuard.MAX_MODELS_RESPONSE_BYTES)
      if (!res.isSuccessful) {
        return RpcResponse(null, newSession, "MCP server returned HTTP ${res.code}.")
      }
      val jsonObj = extractJsonFromBody(raw)
        ?: return RpcResponse(null, newSession, "MCP server did not return valid JSON-RPC.")
      return RpcResponse(jsonObj, newSession, null)
    }
  }

  private fun extractJsonFromBody(raw: String): JSONObject? {
    val trimmed = raw.trim()
    if (trimmed.startsWith("{")) {
      return runCatching { JSONObject(trimmed) }.getOrNull()
    }
    // Support Streamable HTTP SSE framing: data: {...}
    trimmed.lines().forEach { line ->
      val t = line.trim()
      if (t.startsWith("data:")) {
        val data = t.removePrefix("data:").trim()
        if (data.startsWith("{")) {
          val parsed = runCatching { JSONObject(data) }.getOrNull()
          if (parsed != null) return parsed
        }
      }
    }
    return null
  }

  private fun readBounded(response: Response, maxBytes: Int): String {
    val body = response.body ?: return ""
    val source = body.source()
    source.request(maxBytes.toLong() + 1L)
    val available = minOf(source.buffer.size, maxBytes.toLong())
    return source.buffer.snapshot(available.toInt()).utf8()
  }
}
