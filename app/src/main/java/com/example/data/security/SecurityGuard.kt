package com.example.data.security

import java.net.URI
import java.util.concurrent.ConcurrentHashMap

/**
 * Centralized input validation, URL hardening, secret redaction, and client-side
 * rate limiting to protect Mychat LLM against injection, malformed endpoints,
 * credential leaks, and accidental request flooding.
 */
object SecurityGuard {
  const val MAX_URL_LENGTH = 512
  const val MAX_MODEL_ID_LENGTH = 160
  const val MAX_PROVIDER_NAME_LENGTH = 60
  const val MAX_API_KEY_LENGTH = 512
  const val MAX_PROMPT_LENGTH = 32_000
  const val MAX_SYSTEM_PROMPT_LENGTH = 8_000
  const val MAX_TITLE_LENGTH = 80
  const val MAX_CONTEXT_MESSAGES = 40
  const val MAX_RESPONSE_BYTES = 1_048_576 // 1 MiB cap per chat completion
  const val MAX_MODELS_RESPONSE_BYTES = 512_000 // 512 KiB cap for /models or /api/tags
  const val MAX_MODELS_RETURNED = 200

  private val SAFE_MODEL_ID_REGEX = Regex("^[A-Za-z0-9][A-Za-z0-9._:/+@\\-]{0,159}$")
  private val SAFE_HEADER_NAME_REGEX = Regex("^[A-Za-z0-9\\-]+$")
  private val ALLOWED_SCHEMES = setOf("http", "https")

  private val BLOCKED_CUSTOM_HEADERS = setOf(
    "host",
    "content-length",
    "transfer-encoding",
    "connection",
    "keep-alive",
    "upgrade",
    "cookie",
    "set-cookie",
    "proxy-authorization",
    "te",
    "trailer",
    "content-type",
    "accept",
    "mcp-session-id"
  )

  private val BLOCKED_METADATA_HOSTS = setOf(
    "169.254.169.254",
    "metadata.google.internal",
    "metadata.goog",
    "metadata",
    "0.0.0.0"
  )

  const val MAX_HEADER_NAME_LENGTH = 64
  const val MAX_HEADER_VALUE_LENGTH = 1024
  const val MAX_CUSTOM_HEADERS = 20

  data class UrlValidationResult(
    val isValid: Boolean,
    val normalizedUrl: String,
    val error: String? = null,
    val requiresHttpsWarning: Boolean = false
  )

  fun validateEndpointUrl(rawUrl: String): UrlValidationResult {
    val trimmed = rawUrl.trim().trimEnd('/')
    if (trimmed.isEmpty()) {
      return UrlValidationResult(false, "", "Enter a server URL.")
    }
    if (trimmed.length > MAX_URL_LENGTH) {
      return UrlValidationResult(false, "", "URL is too long (max $MAX_URL_LENGTH characters).")
    }
    if (trimmed.any { it.isISOControl() || it.isWhitespace() }) {
      return UrlValidationResult(false, "", "URL cannot contain spaces or control characters.")
    }

    val uri = runCatching { URI(trimmed) }.getOrNull()
      ?: return UrlValidationResult(false, "", "Invalid URL format.")

    val scheme = uri.scheme?.lowercase()
    if (scheme !in ALLOWED_SCHEMES) {
      return UrlValidationResult(false, "", "Start the URL with http:// (local AI) or https:// (remote API).")
    }
    if (!uri.rawUserInfo.isNullOrEmpty()) {
      return UrlValidationResult(false, "", "Credentials in URLs are blocked. Use the API Key field instead.")
    }
    if (!uri.rawFragment.isNullOrEmpty()) {
      return UrlValidationResult(false, "", "URL fragments (#...) are not allowed.")
    }

    val host = uri.host?.lowercase()?.trim('[', ']')
    if (host.isNullOrBlank()) {
      return UrlValidationResult(false, "", "URL is missing a hostname or IP address.")
    }
    if (host in BLOCKED_METADATA_HOSTS || host.startsWith("169.254.") || host.startsWith("fe80:")) {
      return UrlValidationResult(false, "", "This address is blocked for security reasons.")
    }
    if (uri.port != -1 && uri.port !in 1..65535) {
      return UrlValidationResult(false, "", "Invalid port number.")
    }

    val isLocalOrPrivate = isLoopbackOrPrivateLanHost(host)
    if (scheme == "http" && !isLocalOrPrivate) {
      return UrlValidationResult(
        isValid = false,
        normalizedUrl = trimmed,
        error = "Public remote servers must use https:// (http:// is allowed for localhost, 10.0.2.2, *.local, *.ts.net, private Wi-Fi LAN IPs like 192.168.x.x, and Tailscale 100.64.x.x–100.127.x.x).",
        requiresHttpsWarning = true
      )
    }

    return UrlValidationResult(isValid = true, normalizedUrl = trimmed)
  }

  /**
   * Validates a Streamable HTTP MCP server URL and explicitly rejects legacy SSE endpoints
   * such as `/sse` or `/messages?sessionId=...`.
   */
  fun validateMcpEndpointUrl(rawUrl: String): UrlValidationResult {
    val base = validateEndpointUrl(rawUrl)
    if (!base.isValid) return base

    val uri = runCatching { URI(base.normalizedUrl) }.getOrNull()
      ?: return UrlValidationResult(false, "", "Invalid MCP server URL.")
    val path = uri.path?.lowercase().orEmpty()
    val query = uri.rawQuery?.lowercase().orEmpty()

    val isLegacySse = path == "/sse" ||
      path.endsWith("/sse") ||
      path.contains("/sse/") ||
      (path.endsWith("/messages") && query.contains("sessionid=")) ||
      (query.contains("sessionid=") && path.contains("messages"))

    if (isLegacySse) {
      return UrlValidationResult(
        isValid = false,
        normalizedUrl = base.normalizedUrl,
        error = "Legacy SSE endpoints (/sse or /messages?sessionId=...) are not supported. Use a Streamable HTTP MCP endpoint such as https://example.com/mcp."
      )
    }

    return base
  }

  fun validateHttpHeaderName(rawName: String, allowAuthorization: Boolean = false): String? {
    val trimmed = rawName.trim()
    if (trimmed.isEmpty()) return "Enter a header name."
    if (trimmed.length > MAX_HEADER_NAME_LENGTH) {
      return "Header name is too long (max $MAX_HEADER_NAME_LENGTH characters)."
    }
    if (!SAFE_HEADER_NAME_REGEX.matches(trimmed)) {
      return "Header name can only contain letters, numbers, and hyphens (-)."
    }
    val lower = trimmed.lowercase()
    if (lower in BLOCKED_CUSTOM_HEADERS) {
      return "Header \"$trimmed\" is managed automatically and cannot be overridden."
    }
    if (!allowAuthorization && lower == "authorization") {
      return "Use the Authentication dropdown above for Authorization headers."
    }
    return null
  }

  fun validateHttpHeaderValue(rawValue: String): String? {
    if (rawValue.length > MAX_HEADER_VALUE_LENGTH) {
      return "Header value is too long (max $MAX_HEADER_VALUE_LENGTH characters)."
    }
    if (rawValue.any { it.isISOControl() || it == '\r' || it == '\n' }) {
      return "Header value contains invalid control characters."
    }
    return null
  }

  private fun isLoopbackOrPrivateLanHost(host: String): Boolean {
    if (host == "localhost" || host == "127.0.0.1" || host == "10.0.2.2" || host == "::1") {
      return true
    }
    if ((host.endsWith(".local") && host.length > 6) || (host.endsWith(".ts.net") && host.length > 7)) {
      return true
    }
    val parts = host.split('.')
    if (parts.size == 4) {
      val octets = parts.map { it.toIntOrNull() }
      if (octets.all { it != null && it in 0..255 }) {
        val a = octets[0]!!
        val b = octets[1]!!
        return when {
          a == 10 -> true // 10.0.0.0/8 private LAN
          a == 127 -> true // 127.0.0.0/8 loopback
          a == 192 && b == 168 -> true // 192.168.0.0/16 private LAN
          a == 172 && b in 16..31 -> true // 172.16.0.0/12 private LAN
          a == 100 && b in 64..127 -> true // 100.64.0.0/10 CGNAT / Tailscale mesh VPN
          else -> false
        }
      }
    }
    return false
  }

  fun validateApiKey(rawKey: String): String? {
    val trimmed = rawKey.trim()
    if (trimmed.isEmpty()) return null
    if (trimmed.length > MAX_API_KEY_LENGTH) {
      return "API key is too long (max $MAX_API_KEY_LENGTH characters)."
    }
    if (trimmed.any { it.isISOControl() || it == '\r' || it == '\n' }) {
      return "API key contains invalid control characters."
    }
    return null
  }

  fun sanitizeModelId(raw: String): String {
    return raw.trim()
      .filterNot { it.isISOControl() || it.isWhitespace() }
      .take(MAX_MODEL_ID_LENGTH)
  }

  fun isValidModelId(raw: String): Boolean {
    val cleaned = raw.trim()
    return cleaned.isNotEmpty() && SAFE_MODEL_ID_REGEX.matches(cleaned)
  }

  fun sanitizeText(raw: String, maxChars: Int): String {
    if (raw.isEmpty()) return ""
    val sb = StringBuilder(minOf(raw.length, maxChars))
    for (ch in raw) {
      if (sb.length >= maxChars) break
      if (ch == '\n' || ch == '\t' || !ch.isISOControl()) {
        sb.append(ch)
      }
    }
    return sb.toString()
  }

  fun redactSecrets(message: String, secret: String): String {
    return redactSecrets(message, listOf(secret))
  }

  fun redactSecrets(message: String, secrets: Collection<String>): String {
    var safe = sanitizeText(message, 240)
    secrets.forEach { raw ->
      val key = raw.trim()
      if (key.length >= 6) {
        safe = safe.replace(key, "[REDACTED]")
      }
    }
    // Redact common bearer tokens or sk-/gsk- key patterns echoed in error responses
    safe = safe.replace(Regex("(?i)Bearer\\s+[A-Za-z0-9._\\-]{8,}"), "Bearer [REDACTED]")
    safe = safe.replace(Regex("\\b(sk|gsk|pk|xai|or)-[A-Za-z0-9._\\-]{12,}\\b"), "$1-[REDACTED]")
    return safe
  }
}

/**
 * Thread-safe sliding-window rate limiter preventing rapid taps, runaway loops,
 * or accidental flooding against local Ollama or cloud LLM APIs.
 */
class RequestRateLimiter(
  private val maxRequestsPerWindow: Int,
  private val windowMs: Long,
  private val minIntervalMs: Long,
  private val clock: () -> Long = { System.currentTimeMillis() }
) {
  private val buckets = ConcurrentHashMap<String, ArrayDeque<Long>>()

  data class Decision(val allowed: Boolean, val retryAfterMs: Long = 0L)

  fun tryAcquire(key: String = "global"): Decision {
    val now = clock()
    val deque = buckets.getOrPut(key) { ArrayDeque() }
    synchronized(deque) {
      while (deque.isNotEmpty() && now - deque.first() >= windowMs) {
        deque.removeFirst()
      }
      val last = deque.lastOrNull()
      if (last != null) {
        val elapsed = now - last
        if (elapsed < minIntervalMs) {
          return Decision(false, minIntervalMs - elapsed)
        }
      }
      if (deque.size >= maxRequestsPerWindow) {
        val retryAfter = (windowMs - (now - deque.first())).coerceAtLeast(1L)
        return Decision(false, retryAfter)
      }
      deque.addLast(now)
      return Decision(true, 0L)
    }
  }
}
