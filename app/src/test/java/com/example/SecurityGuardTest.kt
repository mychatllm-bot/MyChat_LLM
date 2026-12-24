package com.example

import com.example.data.remote.ThinkTagParser
import com.example.data.security.RequestRateLimiter
import com.example.data.security.SecurityGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityGuardTest {

  @Test
  fun validateEndpointUrl_allowsHttpsAndLoopbackHttp() {
    assertTrue(SecurityGuard.validateEndpointUrl("https://ollama.com").isValid)
    assertTrue(SecurityGuard.validateEndpointUrl("https://api.groq.com/openai/v1").isValid)
    assertTrue(SecurityGuard.validateEndpointUrl("http://localhost:11434").isValid)
    assertTrue(SecurityGuard.validateEndpointUrl("http://127.0.0.1:11434").isValid)
    assertTrue(SecurityGuard.validateEndpointUrl("http://10.0.2.2:11434").isValid)
    assertTrue(SecurityGuard.validateEndpointUrl("http://192.168.1.50:11434").isValid)
    assertTrue(SecurityGuard.validateEndpointUrl("http://10.0.0.12:11434").isValid)
    assertTrue(SecurityGuard.validateEndpointUrl("http://172.16.0.5:1234/v1").isValid)
    assertTrue(SecurityGuard.validateEndpointUrl("http://my-pc.local:11434").isValid)
    assertTrue(SecurityGuard.validateEndpointUrl("http://100.115.179.123").isValid)
    assertTrue(SecurityGuard.validateEndpointUrl("http://100.115.179.123:11434").isValid)
    assertTrue(SecurityGuard.validateEndpointUrl("http://my-host.ts.net:11434").isValid)
  }

  @Test
  fun validateEndpointUrl_blocksUnsafeSchemesMetadataCredentialsAndRemoteHttp() {
    assertFalse(SecurityGuard.validateEndpointUrl("file:///etc/passwd").isValid)
    assertFalse(SecurityGuard.validateEndpointUrl("javascript:alert(1)").isValid)
    assertFalse(SecurityGuard.validateEndpointUrl("content://com.example/db").isValid)
    assertFalse(SecurityGuard.validateEndpointUrl("http://169.254.169.254/latest/meta-data").isValid)
    assertFalse(SecurityGuard.validateEndpointUrl("https://169.254.169.254").isValid)
    assertFalse(SecurityGuard.validateEndpointUrl("https://metadata.google.internal").isValid)
    assertFalse(SecurityGuard.validateEndpointUrl("https://user:pass@api.openai.com/v1").isValid)
    assertFalse(SecurityGuard.validateEndpointUrl("http://api.openai.com/v1").isValid)
    assertFalse(SecurityGuard.validateEndpointUrl("http://100.128.0.1:11434").isValid)
    assertFalse(SecurityGuard.validateEndpointUrl("https://api.openai.com/v1#frag").isValid)
  }

  @Test
  fun validateApiKey_blocksCrlfInjectionAndOversizedKeys() {
    assertNull(SecurityGuard.validateApiKey("sk-valid-key-123456"))
    assertNotNull(SecurityGuard.validateApiKey("sk-bad\r\nX-Evil: true"))
    assertNotNull(SecurityGuard.validateApiKey("sk-bad\nnewline"))
    assertNotNull(SecurityGuard.validateApiKey("a".repeat(SecurityGuard.MAX_API_KEY_LENGTH + 1)))
  }

  @Test
  fun sanitizeModelId_rejectsInjectionCharacters() {
    assertEquals("llama-3.3-70b-versatile", SecurityGuard.sanitizeModelId("llama-3.3-70b-versatile"))
    assertTrue(SecurityGuard.isValidModelId("gpt-oss:120b"))
    assertTrue(SecurityGuard.isValidModelId("meta-llama/Llama-3.3-70B-Instruct-Turbo"))
    assertFalse(SecurityGuard.isValidModelId("bad; DROP TABLE providers;--"))
    assertFalse(SecurityGuard.isValidModelId("../secret"))
  }

  @Test
  fun redactSecrets_removesExactKeyAndBearerTokens() {
    val leaked = "Auth failed for gsk_supersecret123456 and Bearer abcdefghijkl"
    val redacted = SecurityGuard.redactSecrets(leaked, "gsk_supersecret123456")
    assertFalse(redacted.contains("gsk_supersecret123456"))
    assertFalse(redacted.contains("abcdefghijkl"))
    assertTrue(redacted.contains("[REDACTED]"))
  }

  @Test
  fun rateLimiter_enforcesCooldownAndWindowLimit() {
    var now = 10_000L
    val limiter = RequestRateLimiter(
      maxRequestsPerWindow = 2,
      windowMs = 10_000L,
      minIntervalMs = 500L,
      clock = { now }
    )
    assertTrue(limiter.tryAcquire("p1").allowed)
    // Immediate retry blocked by cooldown
    assertFalse(limiter.tryAcquire("p1").allowed)
    now += 600L
    assertTrue(limiter.tryAcquire("p1").allowed)
    // Third request in same window blocked
    now += 1_000L
    assertFalse(limiter.tryAcquire("p1").allowed)
    // After window expires, allowed again
    now += 10_000L
    assertTrue(limiter.tryAcquire("p1").allowed)
  }

  @Test
  fun thinkTag_parsesCleanly() {
    val parsed = ThinkTagParser.split("<think>Step 1</think>Final answer")
    assertEquals("Step 1", parsed.thinking)
    assertEquals("Final answer", parsed.answer)
  }

  @Test
  fun validateMcpEndpointUrl_rejectsLegacySseAndAllowsStreamableHttp() {
    assertTrue(SecurityGuard.validateMcpEndpointUrl("https://example.com/mcp").isValid)
    assertTrue(SecurityGuard.validateMcpEndpointUrl("http://localhost:3000/mcp").isValid)
    assertTrue(SecurityGuard.validateMcpEndpointUrl("http://192.168.1.25:8080/api/mcp").isValid)

    val sseEnd = SecurityGuard.validateMcpEndpointUrl("https://example.com/sse")
    assertFalse(sseEnd.isValid)
    assertTrue(sseEnd.error.orEmpty().contains("SSE", ignoreCase = true))

    assertFalse(SecurityGuard.validateMcpEndpointUrl("https://example.com/v1/sse/stream").isValid)
    assertFalse(SecurityGuard.validateMcpEndpointUrl("https://example.com/messages?sessionId=abc123").isValid)
  }

  @Test
  fun validateHttpHeaders_blocksCrlfInvalidNamesAndReservedHeaders() {
    assertNull(SecurityGuard.validateHttpHeaderName("X-Tenant-Id"))
    assertNull(SecurityGuard.validateHttpHeaderName("X-API-Key"))
    assertNull(SecurityGuard.validateHttpHeaderName("Authorization", allowAuthorization = true))
    assertNotNull(SecurityGuard.validateHttpHeaderName("Authorization", allowAuthorization = false))
    assertNotNull(SecurityGuard.validateHttpHeaderName("Host"))
    assertNotNull(SecurityGuard.validateHttpHeaderName("Content-Length"))
    assertNotNull(SecurityGuard.validateHttpHeaderName("Cookie"))
    assertNotNull(SecurityGuard.validateHttpHeaderName("Bad Header: Name"))
    assertNotNull(SecurityGuard.validateHttpHeaderName("X-Bad\r\nHeader"))

    assertNull(SecurityGuard.validateHttpHeaderValue("tenant-42"))
    assertNotNull(SecurityGuard.validateHttpHeaderValue("val\r\nX-Injected: 1"))
    assertNotNull(SecurityGuard.validateHttpHeaderValue("a".repeat(SecurityGuard.MAX_HEADER_VALUE_LENGTH + 1)))
  }

  @Test
  fun redactSecrets_handlesMultipleSecrets() {
    val redacted = SecurityGuard.redactSecrets(
      "Failed with secret_one_12345 and secret_two_67890",
      listOf("secret_one_12345", "secret_two_67890")
    )
    assertFalse(redacted.contains("secret_one_12345"))
    assertFalse(redacted.contains("secret_two_67890"))
    assertTrue(redacted.contains("[REDACTED]"))
  }
}
