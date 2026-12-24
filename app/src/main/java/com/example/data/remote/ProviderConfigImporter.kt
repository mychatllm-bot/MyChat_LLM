package com.example.data.remote

import com.example.data.local.ProtocolType
import com.example.data.security.SecurityGuard
import org.json.JSONObject
import java.net.URI

data class ImportedProviderConfig(
  val sourceFormat: String, // JSON | Python / JS Snippet | cURL
  val presetId: String,
  val displayName: String,
  val protocol: ProtocolType,
  val baseUrl: String,
  val modelId: String,
  val literalApiKey: String = "",
  val apiKeyEnvVar: String? = null,
  val temperature: Float? = null,
  val topP: Float? = null,
  val maxTokens: Int? = null,
  val enableThinking: Boolean? = null
)

/**
 * Safely parses provider connection configs pasted as:
 * - JSON objects (e.g. {"base_url": "...", "model": "...", "api_key": "..."})
 * - Python / JavaScript OpenAI SDK snippets (including single-line minified pastes)
 * - cURL commands targeting /chat/completions or /api/chat
 *
 * Never executes pasted code and never stores env-var expressions (like os.environ[...]) as keys.
 */
object ProviderConfigImporter {

  fun parse(rawInput: String): Result<ImportedProviderConfig> {
    val raw = rawInput.trim()
    if (raw.isEmpty()) {
      return Result.failure(IllegalArgumentException("Paste a JSON config, OpenAI SDK snippet, or cURL command."))
    }

    val jsonResult = if (raw.startsWith("{")) parseJson(raw) else null
    if (jsonResult != null) return jsonResult

    if (raw.contains("curl ", ignoreCase = true) || raw.startsWith("curl\n", ignoreCase = true)) {
      val curlResult = parseCurl(raw)
      if (curlResult.isSuccess) return curlResult
    }

    return parseSdkSnippet(raw)
  }

  private fun parseJson(raw: String): Result<ImportedProviderConfig> = runCatching {
    val obj = JSONObject(raw)
    val rawUrl = firstNonBlank(
      obj.optString("base_url"),
      obj.optString("baseUrl"),
      obj.optString("url"),
      obj.optString("endpoint"),
      obj.optString("host")
    )
    val cleanedUrl = normalizeEndpointBase(rawUrl)
    val urlCheck = SecurityGuard.validateEndpointUrl(cleanedUrl)
    require(urlCheck.isValid) { urlCheck.error ?: "JSON is missing a valid base_url." }

    val model = SecurityGuard.sanitizeModelId(
      firstNonBlank(
        obj.optString("model"),
        obj.optString("defaultModel"),
        obj.optString("default_model")
      )
    )
    val rawKey = firstNonBlank(
      obj.optString("api_key"),
      obj.optString("apiKey"),
      obj.optString("token")
    )
    val (literalKey, envVar) = classifyKeyExpression(rawKey)

    val protocol = parseProtocol(obj.optString("protocol"), urlCheck.normalizedUrl)
    val presetId = obj.optString("presetId").takeIf { it.isNotBlank() }
      ?: ProviderPresets.matchPresetIdForUrl(urlCheck.normalizedUrl)
    val preset = ProviderPresets.findById(presetId)
    val displayName = firstNonBlank(obj.optString("name"), obj.optString("displayName"))
      .ifBlank { deriveDisplayName(urlCheck.normalizedUrl, preset) }

    val temp = if (obj.has("temperature") && !obj.isNull("temperature")) {
      obj.optDouble("temperature", Double.NaN).takeIf { !it.isNaN() }?.toFloat()?.coerceIn(0f, 2f)
    } else null
    val topP = if (obj.has("top_p") && !obj.isNull("top_p")) {
      obj.optDouble("top_p", Double.NaN).takeIf { !it.isNaN() }?.toFloat()?.coerceIn(0.1f, 1.0f)
    } else null
    val maxTokens = when {
      obj.has("max_tokens") && !obj.isNull("max_tokens") -> obj.optInt("max_tokens", 0).takeIf { it > 0 }
      obj.has("maxTokens") && !obj.isNull("maxTokens") -> obj.optInt("maxTokens", 0).takeIf { it > 0 }
      else -> null
    }
    val extraBody = obj.optJSONObject("extra_body")
    val enableThinking = extraBody?.optJSONObject("chat_template_kwargs")?.let { kwargs ->
      if (kwargs.has("enable_thinking")) kwargs.optBoolean("enable_thinking") else null
    } ?: if (obj.has("enable_thinking")) obj.optBoolean("enable_thinking") else null

    ImportedProviderConfig(
      sourceFormat = "JSON",
      presetId = presetId,
      displayName = SecurityGuard.sanitizeText(displayName, SecurityGuard.MAX_PROVIDER_NAME_LENGTH),
      protocol = protocol,
      baseUrl = urlCheck.normalizedUrl,
      modelId = model,
      literalApiKey = literalKey,
      apiKeyEnvVar = envVar,
      temperature = temp,
      topP = topP,
      maxTokens = maxTokens,
      enableThinking = enableThinking
    )
  }

  private fun parseCurl(raw: String): Result<ImportedProviderConfig> = runCatching {
    val urlRegex = Regex("""https?://[^\s'"\\]+""")
    val rawUrl = urlRegex.find(raw)?.value.orEmpty()
    val normalized = normalizeEndpointBase(rawUrl)
    val urlCheck = SecurityGuard.validateEndpointUrl(normalized)
    require(urlCheck.isValid) { urlCheck.error ?: "Could not find a valid endpoint URL in cURL snippet." }

    val bearerRegex = Regex("""Authorization\s*:\s*Bearer\s+([^\s'"\\]+)""", RegexOption.IGNORE_CASE)
    val rawKey = bearerRegex.find(raw)?.groupValues?.getOrNull(1).orEmpty()
    val (literalKey, envVar) = classifyKeyExpression(rawKey)

    val dataRegex = Regex("""(?:-d|--data|--data-raw)\s+['"](\{.*\})['"]""", RegexOption.DOT_MATCHES_ALL)
    val jsonBody = dataRegex.find(raw)?.groupValues?.getOrNull(1)?.let {
      runCatching { JSONObject(it) }.getOrNull()
    }

    val model = SecurityGuard.sanitizeModelId(jsonBody?.optString("model").orEmpty())
    val temp = jsonBody?.takeIf { it.has("temperature") }?.optDouble("temperature", Double.NaN)
      ?.takeIf { !it.isNaN() }?.toFloat()?.coerceIn(0f, 2f)
    val topP = jsonBody?.takeIf { it.has("top_p") }?.optDouble("top_p", Double.NaN)
      ?.takeIf { !it.isNaN() }?.toFloat()?.coerceIn(0.1f, 1.0f)
    val maxTokens = jsonBody?.takeIf { it.has("max_tokens") }?.optInt("max_tokens", 0)?.takeIf { it > 0 }
    val enableThinking = jsonBody?.optJSONObject("chat_template_kwargs")?.let {
      if (it.has("enable_thinking")) it.optBoolean("enable_thinking") else null
    }

    val presetId = ProviderPresets.matchPresetIdForUrl(urlCheck.normalizedUrl)
    val preset = ProviderPresets.findById(presetId)
    ImportedProviderConfig(
      sourceFormat = "cURL",
      presetId = presetId,
      displayName = SecurityGuard.sanitizeText(
        deriveDisplayName(urlCheck.normalizedUrl, preset),
        SecurityGuard.MAX_PROVIDER_NAME_LENGTH
      ),
      protocol = parseProtocol("", urlCheck.normalizedUrl),
      baseUrl = urlCheck.normalizedUrl,
      modelId = model,
      literalApiKey = literalKey,
      apiKeyEnvVar = envVar,
      temperature = temp,
      topP = topP,
      maxTokens = maxTokens,
      enableThinking = enableThinking
    )
  }

  private fun parseSdkSnippet(raw: String): Result<ImportedProviderConfig> = runCatching {
    val baseUrlRegex = Regex("""(?:base_url|baseURL|api_base)\s*[:=]\s*['"]([^'"]+)['"]""", RegexOption.IGNORE_CASE)
    val rawUrl = baseUrlRegex.find(raw)?.groupValues?.getOrNull(1).orEmpty()
    val cleanedUrl = normalizeEndpointBase(rawUrl)
    val urlCheck = SecurityGuard.validateEndpointUrl(cleanedUrl)
    require(urlCheck.isValid) {
      urlCheck.error ?: "Could not find base_url in snippet. Supported formats: JSON, Python/JS OpenAI SDK, or cURL."
    }

    val modelRegex = Regex("""\bmodel\s*[:=]\s*['"]([^'"]+)['"]""", RegexOption.IGNORE_CASE)
    val model = SecurityGuard.sanitizeModelId(modelRegex.find(raw)?.groupValues?.getOrNull(1).orEmpty())

    // Match api_key from either env lookup or quoted literal
    val envKeyRegex = Regex(
      """(?:os\.environ\s*(?:\[\s*['"]([^'"]+)['"]\s*\]|\.get\(\s*['"]([^'"]+)['"])|process\.env\.([A-Za-z_][A-Za-z0-9_]*))"""
    )
    val envMatch = envKeyRegex.find(raw)
    val envVarFromExpr = envMatch?.let { m ->
      listOf(m.groupValues[1], m.groupValues[2], m.groupValues[3]).firstOrNull { it.isNotBlank() }
    }

    val literalKeyRegex = Regex("""(?:api_key|apiKey)\s*[:=]\s*['"]([^'"]+)['"]""", RegexOption.IGNORE_CASE)
    val rawLiteralKey = literalKeyRegex.find(raw)?.groupValues?.getOrNull(1).orEmpty()
    val (literalKey, envVarFromLiteral) = classifyKeyExpression(rawLiteralKey)

    val tempRegex = Regex("""\btemperature\s*[:=]\s*([0-9]+(?:\.[0-9]+)?)""")
    val temp = tempRegex.find(raw)?.groupValues?.getOrNull(1)?.toFloatOrNull()?.coerceIn(0f, 2f)

    val topPRegex = Regex("""\btop_p\s*[:=]\s*([0-9]+(?:\.[0-9]+)?)""")
    val topP = topPRegex.find(raw)?.groupValues?.getOrNull(1)?.toFloatOrNull()?.coerceIn(0.1f, 1.0f)

    val maxTokensRegex = Regex("""\bmax_tokens\s*[:=]\s*([0-9]+)""")
    val maxTokens = maxTokensRegex.find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 }

    val thinkingRegex = Regex("""['"]?enable_thinking['"]?\s*:\s*(true|false)""", RegexOption.IGNORE_CASE)
    val enableThinking = thinkingRegex.find(raw)?.groupValues?.getOrNull(1)?.lowercase()?.toBooleanStrictOrNull()

    val presetId = ProviderPresets.matchPresetIdForUrl(urlCheck.normalizedUrl)
    val preset = ProviderPresets.findById(presetId)
    ImportedProviderConfig(
      sourceFormat = "Python / JS Snippet",
      presetId = presetId,
      displayName = SecurityGuard.sanitizeText(
        deriveDisplayName(urlCheck.normalizedUrl, preset),
        SecurityGuard.MAX_PROVIDER_NAME_LENGTH
      ),
      protocol = parseProtocol("", urlCheck.normalizedUrl),
      baseUrl = urlCheck.normalizedUrl,
      modelId = model,
      literalApiKey = literalKey,
      apiKeyEnvVar = envVarFromExpr ?: envVarFromLiteral,
      temperature = temp,
      topP = topP,
      maxTokens = maxTokens,
      enableThinking = enableThinking
    )
  }

  private fun normalizeEndpointBase(rawUrl: String): String {
    return rawUrl.trim()
      .trimEnd('/')
      .removeSuffix("/chat/completions")
      .removeSuffix("/completions")
      .removeSuffix("/api/chat")
      .trimEnd('/')
  }

  private fun parseProtocol(rawProtocol: String, normalizedUrl: String): ProtocolType {
    val p = rawProtocol.trim().uppercase()
    return when {
      p.contains("OLLAMA") -> ProtocolType.OLLAMA_NATIVE
      p.contains("OPENAI") -> ProtocolType.OPENAI_COMPATIBLE
      ":11434" in normalizedUrl || "ollama.com" in normalizedUrl.lowercase() && !normalizedUrl.endsWith("/v1") ->
        ProtocolType.OLLAMA_NATIVE
      else -> ProtocolType.OPENAI_COMPATIBLE
    }
  }

  private fun classifyKeyExpression(raw: String): Pair<String, String?> {
    val t = raw.trim()
    if (t.isEmpty()) return "" to null
    val upper = t.uppercase()
    if (t.startsWith("$") || t.startsWith("<") || "YOUR_API_KEY" in upper || "YOUR_KEY" in upper || t == "...") {
      val envName = t.removePrefix("$").trim('{', '}', '<', '>')
      return "" to envName.takeIf { it.isNotBlank() && it.length <= 64 }
    }
    if ("os.environ" in t || "process.env" in t) {
      return "" to t.take(64)
    }
    if (SecurityGuard.validateApiKey(t) != null) return "" to null
    return t to null
  }

  private fun deriveDisplayName(normalizedUrl: String, preset: ProviderPreset): String {
    if (preset.id != "custom") return preset.displayName
    val host = runCatching { URI(normalizedUrl).host }.getOrNull().orEmpty()
      .removePrefix("www.")
      .removePrefix("api.")
    return host.takeIf { it.isNotBlank() }?.replaceFirstChar { it.uppercaseChar() } ?: preset.displayName
  }

  private fun firstNonBlank(vararg values: String): String =
    values.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
}
