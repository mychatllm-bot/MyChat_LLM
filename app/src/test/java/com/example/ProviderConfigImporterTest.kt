package com.example

import com.example.data.local.ProtocolType
import com.example.data.remote.ProviderConfigImporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProviderConfigImporterTest {

  @Test
  fun parse_minifiedNvidiaPythonOpenAiSnippet_extractsAllFieldsSafely() {
    val snippet =
      """import osfrom openai import OpenAIclient = OpenAI(  base_url = "https://integrate.api.nvidia.com/v1",  api_key = os.environ["NVIDIA_API_KEY"])completion = client.chat.completions.create(  model="nvidia/nemotron-3.5-super-vl-120b-a12b",  messages=[{"role": "user", "content": [{"type": "text", "text": "Read the traffic sign"}]}],  temperature=1,  top_p=0.95,  max_tokens=16384,  parallel_tool_calls=True,  seed=42,  extra_body={"chat_template_kwargs": {"enable_thinking": True}},  stream=True)"""

    val parsed = ProviderConfigImporter.parse(snippet).getOrThrow()
    assertEquals("Python / JS Snippet", parsed.sourceFormat)
    assertEquals("nvidia_nim", parsed.presetId)
    assertEquals("NVIDIA NIM", parsed.displayName)
    assertEquals(ProtocolType.OPENAI_COMPATIBLE, parsed.protocol)
    assertEquals("https://integrate.api.nvidia.com/v1", parsed.baseUrl)
    assertEquals("nvidia/nemotron-3.5-super-vl-120b-a12b", parsed.modelId)
    assertEquals("", parsed.literalApiKey)
    assertEquals("NVIDIA_API_KEY", parsed.apiKeyEnvVar)
    assertEquals(1.0f, parsed.temperature!!, 0.001f)
    assertEquals(0.95f, parsed.topP!!, 0.001f)
    assertEquals(16384, parsed.maxTokens)
    assertEquals(true, parsed.enableThinking)
  }

  @Test
  fun parse_apinexJsonConfig_matchesApinexPresetAndLiteralKey() {
    val json =
      """{"base_url": "https://api.apinex.bond/v1/chat/completions", "api_key": "sk-apx-test-123456", "model": "apinex-openai/gpt-6.1-sol", "temperature": 0.4, "max_tokens": 2048}"""

    val parsed = ProviderConfigImporter.parse(json).getOrThrow()
    assertEquals("JSON", parsed.sourceFormat)
    assertEquals("apinex", parsed.presetId)
    assertEquals("https://api.apinex.bond/v1", parsed.baseUrl)
    assertEquals("sk-apx-test-123456", parsed.literalApiKey)
    assertNull(parsed.apiKeyEnvVar)
    assertEquals("apinex-openai/gpt-6.1-sol", parsed.modelId)
    assertEquals(0.4f, parsed.temperature!!, 0.001f)
    assertEquals(2048, parsed.maxTokens)
  }

  @Test
  fun parse_curlSnippet_extractsBaseUrlBearerAndModel() {
    val curl = """curl https://api.x.ai/v1/chat/completions -H "Authorization: Bearer xai-secret-999" -d '{"model":"grok-3-mini","temperature":0.6}'"""
    val parsed = ProviderConfigImporter.parse(curl).getOrThrow()
    assertEquals("cURL", parsed.sourceFormat)
    assertEquals("xai", parsed.presetId)
    assertEquals("https://api.x.ai/v1", parsed.baseUrl)
    assertEquals("xai-secret-999", parsed.literalApiKey)
    assertEquals("grok-3-mini", parsed.modelId)
  }

  @Test
  fun parse_insecureRemoteHttp_failsValidation() {
    val bad = """{"base_url": "http://example.com/v1", "model": "test"}"""
    assertTrue(ProviderConfigImporter.parse(bad).isFailure)
  }
}
