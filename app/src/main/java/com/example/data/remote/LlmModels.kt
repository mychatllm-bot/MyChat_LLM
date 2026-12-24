package com.example.data.remote

import com.example.data.local.ProtocolType
import com.example.data.local.ProviderEntity
import com.example.data.security.SecurityGuard

data class ProviderPreset(
  val id: String,
  val displayName: String,
  val shortLabel: String,
  val subtitle: String,
  val protocol: ProtocolType,
  val defaultBaseUrl: String,
  val defaultModel: String,
  val suggestedModels: List<String>,
  val requiresApiKey: Boolean,
  val keyHint: String,
  val helperNote: String
)

object ProviderPresets {
  val ALL: List<ProviderPreset> = listOf(
    ProviderPreset(
      id = "ollama_local",
      displayName = "Ollama (Local / Loopback)",
      shortLabel = "Ollama Local",
      subtitle = "Localhost, Wi-Fi LAN IP, or HTTPS tunnel",
      protocol = ProtocolType.OLLAMA_NATIVE,
      defaultBaseUrl = "http://10.0.2.2:11434",
      defaultModel = "",
      suggestedModels = listOf("gemma3:1b"),
      requiresApiKey = false,
      keyHint = "Optional (only if proxied)",
      helperNote = "Supports Wi-Fi LAN (http://192.168.x.x:11434), Tailscale (http://100.x.x.x:11434), emulator (http://10.0.2.2:11434), or localhost (http://127.0.0.1:11434). Run Ollama with OLLAMA_HOST=0.0.0.0, then tap Test Connection to load your installed models."
    ),
    ProviderPreset(
      id = "ollama_cloud",
      displayName = "Ollama Cloud",
      shortLabel = "Ollama Cloud",
      subtitle = "Hosted Ollama API with your key",
      protocol = ProtocolType.OLLAMA_NATIVE,
      defaultBaseUrl = "https://ollama.com",
      defaultModel = "gpt-oss:120b",
      suggestedModels = listOf("gpt-oss:120b"),
      requiresApiKey = true,
      keyHint = "Paste your Ollama API key",
      helperNote = "Native Ollama Cloud endpoint over HTTPS (supports https://ollama.com or https://ollama.com/v1 for OpenAI-compatible mode)."
    ),
    ProviderPreset(
      id = "groq_llama",
      displayName = "Meta Llama (Groq)",
      shortLabel = "Groq",
      subtitle = "Ultra-fast hosted Llama inference",
      protocol = ProtocolType.OPENAI_COMPATIBLE,
      defaultBaseUrl = "https://api.groq.com/openai/v1",
      defaultModel = "llama-3.3-70b-versatile",
      suggestedModels = listOf("llama-3.3-70b-versatile"),
      requiresApiKey = true,
      keyHint = "gsk_...",
      helperNote = "Use your Groq Console API key for high-speed Meta Llama 3.3 and 3.1 inference over HTTPS."
    ),
    ProviderPreset(
      id = "together_llama",
      displayName = "Together AI (Llama)",
      shortLabel = "Together AI",
      subtitle = "Llama, DeepSeek & Qwen models",
      protocol = ProtocolType.OPENAI_COMPATIBLE,
      defaultBaseUrl = "https://api.together.xyz/v1",
      defaultModel = "meta-llama/Llama-3.3-70B-Instruct-Turbo",
      suggestedModels = listOf("meta-llama/Llama-3.3-70B-Instruct-Turbo"),
      requiresApiKey = true,
      keyHint = "Paste your Together AI API key",
      helperNote = "Connect your Together AI key for Meta Llama 3.3, DeepSeek V4.1, Qwen, and Mixtral."
    ),
    ProviderPreset(
      id = "fireworks",
      displayName = "Fireworks AI",
      shortLabel = "Fireworks AI",
      subtitle = "Fast open-weights serverless API",
      protocol = ProtocolType.OPENAI_COMPATIBLE,
      defaultBaseUrl = "https://api.fireworks.ai/inference/v1",
      defaultModel = "accounts/fireworks/models/llama-v3-3-70b-instruct",
      suggestedModels = listOf("accounts/fireworks/models/llama-v3-3-70b-instruct"),
      requiresApiKey = true,
      keyHint = "fw_...",
      helperNote = "Serverless Fireworks AI inference endpoint with fast Meta Llama and DeepSeek models."
    ),
    ProviderPreset(
      id = "openrouter",
      displayName = "OpenRouter",
      shortLabel = "OpenRouter",
      subtitle = "Llama, Claude, GPT & DeepSeek hub",
      protocol = ProtocolType.OPENAI_COMPATIBLE,
      defaultBaseUrl = "https://openrouter.ai/api/v1",
      defaultModel = "meta-llama/llama-3.3-70b-instruct",
      suggestedModels = listOf("meta-llama/llama-3.3-70b-instruct"),
      requiresApiKey = true,
      keyHint = "sk-or-...",
      helperNote = "One API key to switch across Meta Llama, Claude, GPT-4o, DeepSeek, and Mistral."
    ),
    ProviderPreset(
      id = "deepseek",
      displayName = "DeepSeek",
      shortLabel = "DeepSeek",
      subtitle = "DeepSeek Flash & V4 Pro API",
      protocol = ProtocolType.OPENAI_COMPATIBLE,
      defaultBaseUrl = "https://api.deepseek.com",
      defaultModel = "deepseek-flash",
      suggestedModels = listOf("deepseek-flash"),
      requiresApiKey = true,
      keyHint = "sk-...",
      helperNote = "Official OpenAI-compatible DeepSeek API endpoint over HTTPS."
    ),
    ProviderPreset(
      id = "mistral",
      displayName = "Mistral AI",
      shortLabel = "Mistral",
      subtitle = "Mistral Large, Small & Codestral",
      protocol = ProtocolType.OPENAI_COMPATIBLE,
      defaultBaseUrl = "https://api.mistral.ai/v1",
      defaultModel = "mistral-small-latest",
      suggestedModels = listOf("mistral-small-latest"),
      requiresApiKey = true,
      keyHint = "Paste your Mistral API key",
      helperNote = "Official Mistral AI platform endpoint for chat and coding models."
    ),
    ProviderPreset(
      id = "openai",
      displayName = "OpenAI",
      shortLabel = "OpenAI",
      subtitle = "GPT-4o, o3-mini & o1",
      protocol = ProtocolType.OPENAI_COMPATIBLE,
      defaultBaseUrl = "https://api.openai.com/v1",
      defaultModel = "gpt-4o-mini",
      suggestedModels = listOf("gpt-4o-mini"),
      requiresApiKey = true,
      keyHint = "sk-...",
      helperNote = "Official OpenAI Platform API key. Billed directly to your OpenAI account."
    ),
    ProviderPreset(
      id = "nvidia_nim",
      displayName = "NVIDIA NIM",
      shortLabel = "NVIDIA",
      subtitle = "Nemotron, Llama & VL models",
      protocol = ProtocolType.OPENAI_COMPATIBLE,
      defaultBaseUrl = "https://integrate.api.nvidia.com/v1",
      defaultModel = "nvidia/nemotron-3.5-super-vl-120b-a12b",
      suggestedModels = listOf("nvidia/nemotron-3.5-super-vl-120b-a12b"),
      requiresApiKey = true,
      keyHint = "nvapi-...",
      helperNote = "Connect your NVIDIA Build / NIM API key over HTTPS. Reasoning tokens (reasoning_content) stream automatically."
    ),
    ProviderPreset(
      id = "apinex",
      displayName = "APInex (apinex.bond)",
      shortLabel = "APInex",
      subtitle = "Multi-model OpenAI-compatible API",
      protocol = ProtocolType.OPENAI_COMPATIBLE,
      defaultBaseUrl = "https://api.apinex.bond/v1",
      defaultModel = "",
      suggestedModels = emptyList(),
      requiresApiKey = true,
      keyHint = "sk-apx...",
      helperNote = "Enter your APInex key from apinex.bond and tap Test Connection & Fetch Models to load available models."
    ),
    ProviderPreset(
      id = "gemini_openai",
      displayName = "Gemini (OpenAI-Compat)",
      shortLabel = "Gemini",
      subtitle = "Google AI Studio OpenAI endpoint",
      protocol = ProtocolType.OPENAI_COMPATIBLE,
      defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
      defaultModel = "gemini-2.5-flash",
      suggestedModels = listOf("gemini-2.5-flash"),
      requiresApiKey = true,
      keyHint = "AIza...",
      helperNote = "Use a Google AI Studio key with the OpenAI-compatible endpoint over HTTPS."
    ),
    ProviderPreset(
      id = "xai",
      displayName = "xAI (Grok)",
      shortLabel = "xAI",
      subtitle = "Grok models over HTTPS",
      protocol = ProtocolType.OPENAI_COMPATIBLE,
      defaultBaseUrl = "https://api.x.ai/v1",
      defaultModel = "grok-3-mini",
      suggestedModels = listOf("grok-3-mini"),
      requiresApiKey = true,
      keyHint = "xai-...",
      helperNote = "Official xAI OpenAI-compatible endpoint. Tap Test Connection to fetch models available to your key."
    ),
    ProviderPreset(
      id = "huggingface",
      displayName = "Hugging Face Router",
      shortLabel = "HF Router",
      subtitle = "Open-weights inference router",
      protocol = ProtocolType.OPENAI_COMPATIBLE,
      defaultBaseUrl = "https://router.huggingface.co/v1",
      defaultModel = "",
      suggestedModels = emptyList(),
      requiresApiKey = true,
      keyHint = "hf_...",
      helperNote = "Use your Hugging Face access token with inference permissions over HTTPS."
    ),
    ProviderPreset(
      id = "lm_studio",
      displayName = "LM Studio / llama.cpp",
      shortLabel = "LM Studio",
      subtitle = "Localhost or Wi-Fi LAN OpenAI-compatible server",
      protocol = ProtocolType.OPENAI_COMPATIBLE,
      defaultBaseUrl = "http://10.0.2.2:1234/v1",
      defaultModel = "",
      suggestedModels = emptyList(),
      requiresApiKey = false,
      keyHint = "Optional",
      helperNote = "Supports Wi-Fi LAN (http://192.168.x.x:1234/v1), Tailscale (http://100.x.x.x:1234/v1), emulator (http://10.0.2.2:1234/v1), or localhost (http://127.0.0.1:1234/v1)."
    ),
    ProviderPreset(
      id = "custom",
      displayName = "Custom Endpoint",
      shortLabel = "Custom",
      subtitle = "Any HTTPS Ollama or OpenAI server",
      protocol = ProtocolType.OPENAI_COMPATIBLE,
      defaultBaseUrl = "https://",
      defaultModel = "",
      suggestedModels = emptyList(),
      requiresApiKey = false,
      keyHint = "Optional Bearer API key",
      helperNote = "Works with vLLM, Jan, or any self-hosted HTTPS gateway compatible with Ollama or OpenAI APIs."
    )
  )

  private val LEGACY_SEEDED_MODELS: Map<String, Set<String>> = mapOf(
    "preset_ollama_local" to setOf(
      "gemma3:1b", "gemma3:4b", "gemma3:12b", "gemma3:27b", "gemma2:2b", "gemma2:9b",
      "gemma4:e2b", "gemma4:12b", "llama3.2:1b", "llama3.2:3b", "llama3.1:8b", "llama3.1:70b",
      "llama3.3:70b", "llama4:maverick", "qwen3:0.6b", "qwen3:1.7b", "qwen3:4b", "qwen3:8b",
      "qwen3:14b", "qwen3:32b", "qwen3-coder:30b", "qwen2.5:0.5b", "qwen2.5:1.5b", "qwen2.5:3b",
      "qwen2.5:7b", "qwen2.5:14b", "qwen2.5:32b", "qwen2.5-coder:7b", "deepseek-r1:1.5b",
      "deepseek-r1:7b", "deepseek-r1:8b", "deepseek-r1:14b", "deepseek-r1:32b", "phi4-mini",
      "phi4:14b", "mistral:7b", "mistral-small3.2:24b", "smollm2:1.7b", "tinyllama:1.1b"
    ),
    "preset_ollama_cloud" to setOf(
      "gpt-oss:120b", "gpt-oss:20b", "gemma3:1b", "gemma3:4b", "gemma3:12b", "gemma3:27b",
      "gemma4:31b", "llama4:maverick", "llama3.3:70b", "deepseek-v4.1-flash", "deepseek-v4-pro",
      "deepseek-r1:8b", "qwen3-coder", "qwen3:8b", "kimi-k3", "kimi-k3.1-pro", "glm-5.3-flash",
      "minimax-m3"
    ),
    "preset_groq_llama" to setOf(
      "llama-3.3-70b-versatile", "llama-3.1-8b-instant",
      "meta-llama/llama-prompt-guard-2-86m", "meta-llama/llama-prompt-guard-2-22m"
    ),
    "preset_openrouter" to setOf(
      "meta-llama/llama-3.3-70b-instruct", "deepseek/deepseek-v4.1-flash",
      "anthropic/claude-3.5-sonnet", "openai/gpt-4o", "mistralai/mistral-large-latest"
    )
  )

  fun findById(id: String): ProviderPreset = ALL.find { it.id == id } ?: ALL.last()

  fun matchPresetIdForUrl(url: String): String {
    val lower = url.lowercase()
    return when {
      "integrate.api.nvidia.com" in lower || "nvidia.com" in lower -> "nvidia_nim"
      "apinex.bond" in lower -> "apinex"
      "generativelanguage.googleapis.com" in lower -> "gemini_openai"
      "api.x.ai" in lower -> "xai"
      "router.huggingface.co" in lower || "huggingface.co" in lower -> "huggingface"
      "api.groq.com" in lower -> "groq_llama"
      "api.together.xyz" in lower -> "together_llama"
      "api.fireworks.ai" in lower -> "fireworks"
      "openrouter.ai" in lower -> "openrouter"
      "api.deepseek.com" in lower -> "deepseek"
      "api.mistral.ai" in lower -> "mistral"
      "api.openai.com" in lower -> "openai"
      "ollama.com" in lower -> "ollama_cloud"
      ":11434" in lower -> "ollama_local"
      ":1234" in lower -> "lm_studio"
      else -> "custom"
    }
  }

  fun isExactLegacySeedList(providerId: String, modelList: List<String>): Boolean {
    val legacy = LEGACY_SEEDED_MODELS[providerId] ?: return false
    return modelList.isNotEmpty() && modelList.toSet() == legacy
  }

  fun initialSeedEntities(): List<ProviderEntity> {
    val now = System.currentTimeMillis()
    return listOf("ollama_local", "ollama_cloud", "groq_llama", "openrouter").mapIndexed { idx, id ->
      val preset = findById(id)
      ProviderEntity(
        id = "preset_${preset.id}",
        name = preset.displayName,
        presetId = preset.id,
        protocol = preset.protocol.name,
        baseUrl = preset.defaultBaseUrl,
        defaultModel = preset.defaultModel,
        requiresApiKey = preset.requiresApiKey,
        isDefault = idx == 0,
        cachedModels = "",
        createdAt = now + idx
      )
    }
  }
}

data class ChatPayloadMessage(
  val role: String, // "system" | "user" | "assistant"
  val content: String
)

data class ChatRequestConfig(
  val provider: ProviderEntity,
  val apiKey: String,
  val modelId: String,
  val messages: List<ChatPayloadMessage>,
  val temperature: Float,
  val maxTokens: Int,
  val stream: Boolean,
  val ollamaKeepAlive: String = "5m",
  val ollamaNumCtx: Int = 0,
  val ollamaTopP: Float = 0.9f,
  val ollamaRepeatPenalty: Float = 1.1f
)

sealed interface StreamEvent {
  data class Delta(val text: String) : StreamEvent
  data class ThinkingDelta(val text: String) : StreamEvent
  data class Completed(val tokenCount: Int, val durationMs: Long) : StreamEvent
  data class Failed(val message: String) : StreamEvent
}

data class ConnectionTestResult(
  val ok: Boolean,
  val latencyMs: Long,
  val models: List<String> = emptyList(),
  val message: String
)

object UrlValidator {
  fun validate(rawUrl: String): SecurityGuard.UrlValidationResult =
    SecurityGuard.validateEndpointUrl(rawUrl)
}

/**
 * Splits inline `<think>...</think>` segments emitted by reasoning models (e.g., DeepSeek R1 / Qwen3)
 * into separate thinking and answer strings while streaming cleanly.
 */
object ThinkTagParser {
  data class Parsed(val thinking: String, val answer: String)

  fun split(raw: String): Parsed {
    val thinkStart = raw.indexOf("<think>")
    if (thinkStart == -1) return Parsed("", raw)
    val before = raw.substring(0, thinkStart)
    val afterOpen = raw.substring(thinkStart + "<think>".length)
    val thinkEnd = afterOpen.indexOf("</think>")
    return if (thinkEnd == -1) {
      Parsed(thinking = afterOpen.trimStart(), answer = before)
    } else {
      val thought = afterOpen.substring(0, thinkEnd).trim()
      val rest = afterOpen.substring(thinkEnd + "</think>".length).trimStart()
      Parsed(thinking = thought, answer = (before + rest).trimStart())
    }
  }
}
