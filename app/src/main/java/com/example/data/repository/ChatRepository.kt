package com.example.data.repository

import com.example.data.local.AppPreferences
import com.example.data.local.ConversationDao
import com.example.data.local.ConversationEntity
import com.example.data.local.McpServerDao
import com.example.data.local.McpServerEntity
import com.example.data.local.MessageDao
import com.example.data.local.MessageEntity
import com.example.data.local.MessageRole
import com.example.data.local.ProtocolType
import com.example.data.local.ProviderDao
import com.example.data.local.ProviderEntity
import com.example.data.local.ThemeMode
import com.example.data.local.UserSettings
import com.example.data.remote.ChatPayloadMessage
import com.example.data.remote.ChatRequestConfig
import com.example.data.remote.ConnectionTestResult
import com.example.data.remote.LlmApiClient
import com.example.data.remote.McpClient
import com.example.data.remote.McpTestResult
import com.example.data.remote.McpToolCodec
import com.example.data.remote.McpToolInfo
import com.example.data.remote.ProviderPresets
import com.example.data.remote.StreamEvent
import com.example.data.security.ApiKeyVault
import com.example.data.security.SecurityGuard
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID

class ChatRepository(
  private val providerDao: ProviderDao,
  private val mcpServerDao: McpServerDao,
  private val conversationDao: ConversationDao,
  private val messageDao: MessageDao,
  private val apiKeyVault: ApiKeyVault,
  private val preferences: AppPreferences,
  private val apiClient: LlmApiClient,
  private val mcpClient: McpClient
) {
  val providers: Flow<List<ProviderEntity>> = providerDao.observeAll()
  val mcpServers: Flow<List<McpServerEntity>> = mcpServerDao.observeAll()
  val conversations: Flow<List<ConversationEntity>> = conversationDao.observeAll()
  val settings: StateFlow<UserSettings> = preferences.settings

  fun observeMessages(conversationId: String): Flow<List<MessageEntity>> =
    messageDao.observeForConversation(conversationId)

  suspend fun ensureSeedProviders() {
    if (providerDao.count() == 0) {
      providerDao.insertAllIgnore(ProviderPresets.initialSeedEntities())
      return
    }
    providerDao.getAll().forEach { provider ->
      if (provider.lastTestedAt == 0L && ProviderPresets.isExactLegacySeedList(provider.id, provider.modelList)) {
        providerDao.updateCachedModels(id = provider.id, models = "", testedAt = 0L)
      }
    }
  }

  suspend fun getProviders(): List<ProviderEntity> = providerDao.getAll()

  suspend fun getProvider(id: String): ProviderEntity? = providerDao.getById(id)

  fun hasApiKey(providerId: String): Boolean = apiKeyVault.hasApiKey(providerId)

  fun getApiKey(providerId: String): String = apiKeyVault.getApiKey(providerId)

  fun getMaskedKey(providerId: String): String = apiKeyVault.maskedPreview(providerId)

  suspend fun saveProvider(
    existingId: String?,
    name: String,
    presetId: String,
    protocol: ProtocolType,
    baseUrl: String,
    defaultModel: String,
    requiresApiKey: Boolean,
    apiKeyInput: String?, // null = leave unchanged, "" = clear, non-empty = update
    cachedModels: List<String>,
    setAsDefault: Boolean
  ): ProviderEntity {
    val id = existingId ?: "prov_${UUID.randomUUID().toString().take(8)}"
    val current = existingId?.let { providerDao.getById(it) }
    val urlCheck = com.example.data.security.SecurityGuard.validateEndpointUrl(baseUrl)
    require(urlCheck.isValid) { urlCheck.error ?: "Invalid server URL." }
    if (apiKeyInput != null) {
      val keyErr = com.example.data.security.SecurityGuard.validateApiKey(apiKeyInput)
      require(keyErr == null) { keyErr.orEmpty() }
    }
    val safeName = com.example.data.security.SecurityGuard.sanitizeText(
      name.trim().ifEmpty { ProviderPresets.findById(presetId).displayName },
      com.example.data.security.SecurityGuard.MAX_PROVIDER_NAME_LENGTH
    )
    val safeModel = com.example.data.security.SecurityGuard.sanitizeModelId(defaultModel)
    val entity = ProviderEntity(
      id = id,
      name = safeName,
      presetId = presetId,
      protocol = protocol.name,
      baseUrl = urlCheck.normalizedUrl,
      defaultModel = safeModel,
      requiresApiKey = requiresApiKey,
      isDefault = setAsDefault || (current?.isDefault == true) || providerDao.count() == 0,
      cachedModels = if (cachedModels.isNotEmpty()) {
        cachedModels
          .map { com.example.data.security.SecurityGuard.sanitizeModelId(it) }
          .filter { com.example.data.security.SecurityGuard.isValidModelId(it) }
          .distinct()
          .take(com.example.data.security.SecurityGuard.MAX_MODELS_RETURNED)
          .joinToString("\n")
      } else {
        current?.cachedModels.orEmpty()
      },
      lastTestedAt = current?.lastTestedAt ?: 0L,
      createdAt = current?.createdAt ?: System.currentTimeMillis()
    )
    providerDao.upsert(entity)
    if (setAsDefault) {
      providerDao.setDefaultProvider(id)
    }
    if (apiKeyInput != null) {
      if (apiKeyInput.isBlank()) apiKeyVault.deleteApiKey(id)
      else apiKeyVault.saveApiKey(id, apiKeyInput)
    }
    return entity
  }

  suspend fun setDefaultProvider(providerId: String) {
    providerDao.setDefaultProvider(providerId)
  }

  suspend fun deleteProvider(providerId: String) {
    apiKeyVault.deleteApiKey(providerId)
    val wasDefault = providerDao.getById(providerId)?.isDefault == true
    providerDao.deleteById(providerId)
    if (wasDefault) {
      providerDao.getAll().firstOrNull()?.let { providerDao.setDefaultProvider(it.id) }
    }
  }

  suspend fun testProviderConnection(
    providerId: String?,
    baseUrl: String,
    protocol: ProtocolType,
    apiKeyInput: String
  ): ConnectionTestResult {
    val resolvedKey = apiKeyInput.trim().ifEmpty {
      if (providerId != null) apiKeyVault.getApiKey(providerId) else ""
    }
    val result = apiClient.testAndFetchModels(baseUrl, protocol, resolvedKey)
    if (result.ok && providerId != null && result.models.isNotEmpty()) {
      providerDao.updateCachedModels(
        id = providerId,
        models = result.models.joinToString("\n"),
        testedAt = System.currentTimeMillis()
      )
    }
    return result
  }

  suspend fun createConversation(
    title: String,
    providerId: String,
    modelId: String
  ): ConversationEntity {
    val now = System.currentTimeMillis()
    val safeTitle = com.example.data.security.SecurityGuard.sanitizeText(
      title.trim().ifEmpty { "New chat" },
      com.example.data.security.SecurityGuard.MAX_TITLE_LENGTH
    )
    val conv = ConversationEntity(
      id = "chat_${UUID.randomUUID()}",
      title = safeTitle,
      providerId = providerId,
      modelId = com.example.data.security.SecurityGuard.sanitizeModelId(modelId),
      createdAt = now,
      updatedAt = now
    )
    conversationDao.upsert(conv)
    return conv
  }

  suspend fun renameConversation(id: String, title: String) {
    val cleaned = com.example.data.security.SecurityGuard.sanitizeText(
      title.trim(),
      com.example.data.security.SecurityGuard.MAX_TITLE_LENGTH
    )
    if (cleaned.isNotEmpty()) {
      conversationDao.updateTitle(id, cleaned)
    }
  }

  suspend fun updateConversationModel(id: String, providerId: String, modelId: String) {
    conversationDao.updateModel(id, providerId, com.example.data.security.SecurityGuard.sanitizeModelId(modelId))
  }

  suspend fun deleteConversation(id: String) {
    conversationDao.deleteById(id)
  }

  suspend fun deleteAllConversations() {
    conversationDao.deleteAll()
  }

  suspend fun getMessages(conversationId: String): List<MessageEntity> =
    messageDao.getForConversation(conversationId)

  suspend fun saveMessage(message: MessageEntity) {
    val sanitized = message.copy(
      content = com.example.data.security.SecurityGuard.sanitizeText(
        message.content,
        com.example.data.security.SecurityGuard.MAX_PROMPT_LENGTH
      )
    )
    messageDao.upsert(sanitized)
    conversationDao.touch(sanitized.conversationId, System.currentTimeMillis())
  }

  suspend fun deleteMessagesFrom(conversationId: String, timestamp: Long) {
    messageDao.deleteFromTimestamp(conversationId, timestamp)
  }

  suspend fun deleteMessage(id: String) {
    messageDao.deleteById(id)
  }

  fun streamCompletion(
    provider: ProviderEntity,
    modelId: String,
    history: List<MessageEntity>,
    conversationSystemPrompt: String,
    extraSystemContext: String = ""
  ): Flow<StreamEvent> {
    val apiKey = apiKeyVault.getApiKey(provider.id)
    val currentSettings = preferences.settings.value
    val basePrompt = conversationSystemPrompt.ifBlank { currentSettings.systemPrompt }.trim()
    val mergedPrompt = listOf(basePrompt, extraSystemContext.trim())
      .filter { it.isNotEmpty() }
      .joinToString("\n\n")
    val sysPrompt = com.example.data.security.SecurityGuard.sanitizeText(
      mergedPrompt,
      com.example.data.security.SecurityGuard.MAX_SYSTEM_PROMPT_LENGTH * 2
    )

    val payload = buildList {
      if (sysPrompt.isNotEmpty()) {
        add(ChatPayloadMessage(role = "system", content = sysPrompt))
      }
      history
        .filter { !it.isError && it.content.isNotBlank() }
        .takeLast(com.example.data.security.SecurityGuard.MAX_CONTEXT_MESSAGES)
        .forEach { msg ->
          val roleStr = when (msg.roleType) {
            MessageRole.USER -> "user"
            MessageRole.ASSISTANT -> "assistant"
            MessageRole.SYSTEM -> "system"
          }
          add(ChatPayloadMessage(role = roleStr, content = msg.content))
        }
    }

    return apiClient.streamChat(
      ChatRequestConfig(
        provider = provider,
        apiKey = apiKey,
        modelId = modelId,
        messages = payload,
        temperature = currentSettings.temperature,
        maxTokens = currentSettings.maxTokens,
        stream = currentSettings.streamingEnabled,
        ollamaKeepAlive = currentSettings.ollamaKeepAlive,
        ollamaNumCtx = currentSettings.ollamaNumCtx,
        ollamaTopP = currentSettings.ollamaTopP,
        ollamaRepeatPenalty = currentSettings.ollamaRepeatPenalty
      )
    )
  }

  fun updateThemeMode(mode: ThemeMode) = preferences.updateThemeMode(mode)
  fun updateSystemPrompt(prompt: String) = preferences.updateSystemPrompt(prompt)
  fun updateTemperature(temp: Float) = preferences.updateTemperature(temp)
  fun updateMaxTokens(tokens: Int) = preferences.updateMaxTokens(tokens)
  fun updateStreamingEnabled(enabled: Boolean) = preferences.updateStreamingEnabled(enabled)
  fun updateScreenCaptureProtection(enabled: Boolean) = preferences.updateScreenCaptureProtection(enabled)
  fun updateMcpHumanInTheLoop(enabled: Boolean) = preferences.updateMcpHumanInTheLoop(enabled)
  fun updateMcpSystemPrompt(prompt: String) = preferences.updateMcpSystemPrompt(prompt)
  fun updateLastSelection(providerId: String, modelId: String) = preferences.updateLastSelection(providerId, modelId)

  fun hasMcpToken(serverId: String): Boolean = apiKeyVault.hasApiKey("mcp_$serverId")
  fun getMaskedMcpToken(serverId: String): String = apiKeyVault.maskedPreview("mcp_$serverId")

  fun getMcpAuthMode(serverId: String): com.example.data.remote.McpAuthMode {
    val stored = apiKeyVault.getApiKey("mcp_${serverId}_auth_mode")
    if (stored.isNotBlank()) return com.example.data.remote.McpAuthMode.fromName(stored)
    return if (hasMcpToken(serverId)) com.example.data.remote.McpAuthMode.BEARER
    else com.example.data.remote.McpAuthMode.NO_AUTH
  }

  fun getMcpApiKeyHeaderName(serverId: String): String {
    return apiKeyVault.getApiKey("mcp_${serverId}_key_header")
      .ifBlank { com.example.data.remote.McpConnectionConfig.DEFAULT_API_KEY_HEADER }
  }

  fun getMcpCustomHeaders(serverId: String): List<com.example.data.remote.McpHeaderEntry> {
    val raw = apiKeyVault.getApiKey("mcp_${serverId}_headers")
    return com.example.data.remote.McpHeaderCodec.decode(raw)
  }

  fun getMcpConnectionConfig(serverId: String): com.example.data.remote.McpConnectionConfig {
    return com.example.data.remote.McpConnectionConfig(
      authMode = getMcpAuthMode(serverId),
      authSecret = apiKeyVault.getApiKey("mcp_$serverId"),
      apiKeyHeaderName = getMcpApiKeyHeaderName(serverId),
      customHeaders = getMcpCustomHeaders(serverId)
    )
  }

  suspend fun testMcpServer(
    serverId: String?,
    serverUrl: String,
    authMode: com.example.data.remote.McpAuthMode,
    authSecretInput: String,
    apiKeyHeaderName: String,
    customHeaders: List<com.example.data.remote.McpHeaderEntry>,
    clearExistingSecret: Boolean = false
  ): McpTestResult {
    val resolvedSecret = when {
      authMode == com.example.data.remote.McpAuthMode.NO_AUTH -> ""
      authSecretInput.isNotBlank() -> authSecretInput.trim()
      clearExistingSecret -> ""
      serverId != null -> apiKeyVault.getApiKey("mcp_$serverId")
      else -> ""
    }
    return mcpClient.testAndDiscoverTools(
      serverUrl = serverUrl,
      config = com.example.data.remote.McpConnectionConfig(
        authMode = authMode,
        authSecret = resolvedSecret,
        apiKeyHeaderName = apiKeyHeaderName.ifBlank { com.example.data.remote.McpConnectionConfig.DEFAULT_API_KEY_HEADER },
        customHeaders = customHeaders
      )
    )
  }

  suspend fun saveMcpServer(
    existingId: String?,
    name: String,
    serverUrl: String,
    authMode: com.example.data.remote.McpAuthMode,
    authSecretInput: String?, // null = leave unchanged, "" = clear, non-empty = update
    apiKeyHeaderName: String,
    customHeaders: List<com.example.data.remote.McpHeaderEntry>,
    enabled: Boolean,
    discoveredTools: List<McpToolInfo>,
    serverInfo: String,
    forceReplaceTools: Boolean = false
  ): McpServerEntity {
    val urlCheck = SecurityGuard.validateMcpEndpointUrl(serverUrl)
    require(urlCheck.isValid) { urlCheck.error ?: "Invalid MCP server URL." }
    if (authSecretInput != null) {
      val err = SecurityGuard.validateApiKey(authSecretInput)
      require(err == null) { err.orEmpty() }
    }
    val safeKeyHeader = apiKeyHeaderName.trim()
      .ifBlank { com.example.data.remote.McpConnectionConfig.DEFAULT_API_KEY_HEADER }
    if (authMode == com.example.data.remote.McpAuthMode.API_KEY_HEADER) {
      val err = SecurityGuard.validateHttpHeaderName(safeKeyHeader, allowAuthorization = true)
      require(err == null) { err.orEmpty() }
    }
    val cleanHeaders = mutableListOf<com.example.data.remote.McpHeaderEntry>()
    for (entry in customHeaders.take(SecurityGuard.MAX_CUSTOM_HEADERS)) {
      if (entry.name.isBlank() && entry.value.isBlank()) continue
      val nameErr = SecurityGuard.validateHttpHeaderName(entry.name)
      require(nameErr == null) { nameErr.orEmpty() }
      val valErr = SecurityGuard.validateHttpHeaderValue(entry.value)
      require(valErr == null) { valErr.orEmpty() }
      cleanHeaders.add(com.example.data.remote.McpHeaderEntry(entry.name.trim(), entry.value.trim()))
    }

    val id = existingId ?: "srv_${UUID.randomUUID().toString().take(8)}"
    val current = existingId?.let { mcpServerDao.getById(it) }
    val safeName = SecurityGuard.sanitizeText(name.trim().ifEmpty { "MCP Server" }, SecurityGuard.MAX_PROVIDER_NAME_LENGTH)
    val shouldUpdateTools = discoveredTools.isNotEmpty() || forceReplaceTools
    val entity = McpServerEntity(
      id = id,
      name = safeName,
      serverUrl = urlCheck.normalizedUrl,
      enabled = enabled,
      cachedToolsJson = if (shouldUpdateTools) {
        McpToolCodec.encode(discoveredTools)
      } else {
        current?.cachedToolsJson ?: "[]"
      },
      serverInfo = SecurityGuard.sanitizeText(serverInfo, 60),
      lastCheckedAt = if (shouldUpdateTools) System.currentTimeMillis() else (current?.lastCheckedAt ?: 0L),
      createdAt = current?.createdAt ?: System.currentTimeMillis()
    )
    mcpServerDao.upsert(entity)

    apiKeyVault.saveApiKey("mcp_${id}_auth_mode", authMode.name)
    if (authMode == com.example.data.remote.McpAuthMode.API_KEY_HEADER) {
      apiKeyVault.saveApiKey("mcp_${id}_key_header", safeKeyHeader)
    } else {
      apiKeyVault.deleteApiKey("mcp_${id}_key_header")
    }
    if (authMode == com.example.data.remote.McpAuthMode.NO_AUTH) {
      apiKeyVault.deleteApiKey("mcp_$id")
    } else if (authSecretInput != null) {
      if (authSecretInput.isBlank()) apiKeyVault.deleteApiKey("mcp_$id")
      else apiKeyVault.saveApiKey("mcp_$id", authSecretInput)
    }
    if (cleanHeaders.isEmpty()) {
      apiKeyVault.deleteApiKey("mcp_${id}_headers")
    } else {
      apiKeyVault.saveApiKey("mcp_${id}_headers", com.example.data.remote.McpHeaderCodec.encode(cleanHeaders))
    }
    return entity
  }

  suspend fun setMcpServerEnabled(serverId: String, enabled: Boolean) {
    mcpServerDao.setEnabled(serverId, enabled)
  }

  suspend fun deleteMcpServer(serverId: String) {
    apiKeyVault.deleteApiKey("mcp_$serverId")
    apiKeyVault.deleteApiKey("mcp_${serverId}_auth_mode")
    apiKeyVault.deleteApiKey("mcp_${serverId}_key_header")
    apiKeyVault.deleteApiKey("mcp_${serverId}_headers")
    mcpServerDao.deleteById(serverId)
  }
}
