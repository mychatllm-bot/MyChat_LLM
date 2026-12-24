package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.ConversationEntity
import com.example.data.local.MessageEntity
import com.example.data.local.MessageRole
import com.example.data.local.ProtocolType
import com.example.data.local.ProviderEntity
import com.example.data.local.ThemeMode
import com.example.data.local.UserSettings
import com.example.data.remote.ConnectionTestResult
import com.example.data.remote.ProviderPresets
import com.example.data.remote.StreamEvent
import com.example.data.repository.ChatRepository
import com.example.data.repository.WorkspaceRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class AppDestination {
  CHAT,
  SETTINGS
}

data class StreamingOverlay(
  val conversationId: String,
  val messageId: String,
  val content: String,
  val thinking: String,
  val modelId: String,
  val providerName: String,
  val startedAt: Long
)

data class TestConnectionState(
  val testing: Boolean = false,
  val result: ConnectionTestResult? = null
)

class ChatViewModel(
  private val repository: ChatRepository,
  workspaceRepository: WorkspaceRepository
) : ViewModel() {

  private val _destination = MutableStateFlow(AppDestination.CHAT)
  val destination: StateFlow<AppDestination> = _destination.asStateFlow()

  private val _activeConversationId = MutableStateFlow<String?>(null)
  val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

  private val _selectedProviderId = MutableStateFlow("")
  val selectedProviderId: StateFlow<String> = _selectedProviderId.asStateFlow()

  private val _selectedModelId = MutableStateFlow("")
  val selectedModelId: StateFlow<String> = _selectedModelId.asStateFlow()

  private val _composerInput = MutableStateFlow("")
  val composerInput: StateFlow<String> = _composerInput.asStateFlow()

  private val _editingMessage = MutableStateFlow<MessageEntity?>(null)
  val editingMessage: StateFlow<MessageEntity?> = _editingMessage.asStateFlow()

  private val _searchQuery = MutableStateFlow("")
  val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

  private val _keyStatusMap = MutableStateFlow<Map<String, Boolean>>(emptyMap())
  val keyStatusMap: StateFlow<Map<String, Boolean>> = _keyStatusMap.asStateFlow()

  private val _maskedKeysMap = MutableStateFlow<Map<String, String>>(emptyMap())
  val maskedKeysMap: StateFlow<Map<String, String>> = _maskedKeysMap.asStateFlow()

  private val _streamingOverlay = MutableStateFlow<StreamingOverlay?>(null)
  val streamingOverlay: StateFlow<StreamingOverlay?> = _streamingOverlay.asStateFlow()

  private val _testState = MutableStateFlow(TestConnectionState())
  val testState: StateFlow<TestConnectionState> = _testState.asStateFlow()

  private val _showModelSheet = MutableStateFlow(false)
  val showModelSheet: StateFlow<Boolean> = _showModelSheet.asStateFlow()

  private val _editorProvider = MutableStateFlow<EditorTarget?>(null)
  val editorProvider: StateFlow<EditorTarget?> = _editorProvider.asStateFlow()

  private val _mcpEditorTarget = MutableStateFlow<McpEditorTarget?>(null)
  val mcpEditorTarget: StateFlow<McpEditorTarget?> = _mcpEditorTarget.asStateFlow()

  private val _mcpTestState = MutableStateFlow(com.example.ui.screens.McpTestState())
  val mcpTestState: StateFlow<com.example.ui.screens.McpTestState> = _mcpTestState.asStateFlow()

  private val _maskedMcpTokens = MutableStateFlow<Map<String, String>>(emptyMap())
  val maskedMcpTokens: StateFlow<Map<String, String>> = _maskedMcpTokens.asStateFlow()

  private val _mcpAuthModes = MutableStateFlow<Map<String, com.example.data.remote.McpAuthMode>>(emptyMap())
  val mcpAuthModes: StateFlow<Map<String, com.example.data.remote.McpAuthMode>> = _mcpAuthModes.asStateFlow()

  private val _mcpHeaderCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
  val mcpHeaderCounts: StateFlow<Map<String, Int>> = _mcpHeaderCounts.asStateFlow()

  private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
  val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

  val workspace = WorkspaceController(
    repo = workspaceRepository,
    scope = viewModelScope,
    snackbarEvents = _snackbarEvents,
    onPrefillAndSendChat = { prompt, sendNow ->
      _destination.value = AppDestination.CHAT
      _composerInput.value = prompt
      if (sendNow) sendMessage()
    }
  )

  val settings: StateFlow<UserSettings> = repository.settings

  val providers: StateFlow<List<ProviderEntity>> = repository.providers
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val mcpServers: StateFlow<List<com.example.data.local.McpServerEntity>> = repository.mcpServers
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val conversations: StateFlow<List<ConversationEntity>> = repository.conversations
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  private val persistedMessages = _activeConversationId.flatMapLatest { convId ->
    if (convId == null) flowOf(emptyList()) else repository.observeMessages(convId)
  }

  val messages: StateFlow<List<MessageEntity>> = combine(
    persistedMessages,
    _streamingOverlay,
    _activeConversationId
  ) { saved, overlay, convId ->
    if (overlay != null && overlay.conversationId == convId) {
      val filtered = saved.filterNot { it.id == overlay.messageId }
      filtered + MessageEntity(
        id = overlay.messageId,
        conversationId = overlay.conversationId,
        role = MessageRole.ASSISTANT.name,
        content = overlay.content,
        thinking = overlay.thinking,
        modelId = overlay.modelId,
        providerName = overlay.providerName,
        timestamp = overlay.startedAt
      )
    } else {
      saved
    }
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val isStreaming: StateFlow<Boolean> = combine(_streamingOverlay, _activeConversationId) { overlay, _ ->
    overlay != null
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

  private var streamJob: Job? = null

  sealed interface EditorTarget {
    data object New : EditorTarget
    data class Edit(val provider: ProviderEntity) : EditorTarget
  }

  sealed interface McpEditorTarget {
    data object New : McpEditorTarget
    data class Edit(
      val server: com.example.data.local.McpServerEntity,
      val authMode: com.example.data.remote.McpAuthMode,
      val apiKeyHeaderName: String,
      val customHeaders: List<com.example.data.remote.McpHeaderEntry>
    ) : McpEditorTarget
  }

  init {
    viewModelScope.launch {
      val initialProviders = withContext(Dispatchers.IO) {
        runCatching { repository.ensureSeedProviders() }
        runCatching { repository.getProviders() }.getOrDefault(emptyList())
      }
      refreshKeyMapsAsync(initialProviders)
      val savedSettings = repository.settings.value
      val restoredProvider = initialProviders.find { it.id == savedSettings.lastProviderId }
        ?: initialProviders.firstOrNull { it.isDefault }
        ?: initialProviders.firstOrNull()
      if (restoredProvider != null) {
        _selectedProviderId.value = restoredProvider.id
        _selectedModelId.value = savedSettings.lastModelId
          .takeIf { it.isNotBlank() && restoredProvider.id == savedSettings.lastProviderId }
          ?: restoredProvider.defaultModel
      }
    }

    viewModelScope.launch {
      runCatching {
        repository.providers.collect { list ->
          refreshKeyMapsAsync(list)
          if (list.isNotEmpty() && list.none { it.id == _selectedProviderId.value }) {
            val def = list.firstOrNull { it.isDefault } ?: list.first()
            _selectedProviderId.value = def.id
            _selectedModelId.value = def.defaultModel
            repository.updateLastSelection(def.id, def.defaultModel)
          }
        }
      }
    }

    viewModelScope.launch {
      runCatching {
        repository.mcpServers.collect { list ->
          refreshMcpMetaMapsAsync(list)
        }
      }
    }
  }

  private suspend fun refreshMcpMetaMapsAsync(list: List<com.example.data.local.McpServerEntity>) {
    val (tokens, authModes, headerCounts) = withContext(Dispatchers.IO) {
      Triple(
        list.associate { it.id to runCatching { repository.getMaskedMcpToken(it.id) }.getOrDefault("") },
        list.associate { it.id to runCatching { repository.getMcpAuthMode(it.id) }.getOrDefault(com.example.data.remote.McpAuthMode.NO_AUTH) },
        list.associate { it.id to runCatching { repository.getMcpCustomHeaders(it.id).size }.getOrDefault(0) }
      )
    }
    _maskedMcpTokens.value = tokens
    _mcpAuthModes.value = authModes
    _mcpHeaderCounts.value = headerCounts
  }

  private suspend fun refreshKeyMapsAsync(list: List<ProviderEntity>) {
    val (status, masked) = withContext(Dispatchers.IO) {
      Pair(
        list.associate { it.id to runCatching { repository.hasApiKey(it.id) }.getOrDefault(false) },
        list.associate { it.id to runCatching { repository.getMaskedKey(it.id) }.getOrDefault("") }
      )
    }
    _keyStatusMap.value = status
    _maskedKeysMap.value = masked
  }

  fun openSettings() {
    _destination.value = AppDestination.SETTINGS
  }

  fun closeSettings() {
    _destination.value = AppDestination.CHAT
  }

  fun openModelSheet() {
    _showModelSheet.value = true
  }

  fun closeModelSheet() {
    _showModelSheet.value = false
  }

  fun openNewProviderEditor() {
    _showModelSheet.value = false
    _testState.value = TestConnectionState()
    _editorProvider.value = EditorTarget.New
  }

  fun openEditProviderEditor(provider: ProviderEntity) {
    _showModelSheet.value = false
    _testState.value = TestConnectionState()
    _editorProvider.value = EditorTarget.Edit(provider)
  }

  fun closeProviderEditor() {
    _editorProvider.value = null
    _testState.value = TestConnectionState()
  }

  fun updateSearchQuery(q: String) {
    _searchQuery.value = q
  }

  fun updateComposerInput(text: String) {
    _composerInput.value = text
  }

  fun startNewChat() {
    stopStreaming()
    _activeConversationId.value = null
    _composerInput.value = ""
    _editingMessage.value = null
    _destination.value = AppDestination.CHAT
  }

  fun selectConversation(conversation: ConversationEntity) {
    stopStreaming()
    _activeConversationId.value = conversation.id
    _editingMessage.value = null
    val matchingProv = providers.value.find { it.id == conversation.providerId }
    if (matchingProv != null) {
      _selectedProviderId.value = matchingProv.id
      _selectedModelId.value = conversation.modelId.ifBlank { matchingProv.defaultModel }
    }
    _destination.value = AppDestination.CHAT
  }

  fun selectModel(provider: ProviderEntity, modelId: String) {
    _selectedProviderId.value = provider.id
    _selectedModelId.value = modelId
    repository.updateLastSelection(provider.id, modelId)
    val convId = _activeConversationId.value
    viewModelScope.launch {
      repository.setDefaultProvider(provider.id)
      if (convId != null) {
        repository.updateConversationModel(convId, provider.id, modelId)
      }
    }
  }

  fun sendQuickPrompt(prompt: String) {
    _composerInput.value = prompt
    sendMessage()
  }

  fun beginEditMessage(message: MessageEntity) {
    if (isStreaming.value) return
    _editingMessage.value = message
    _composerInput.value = message.content
  }

  fun cancelEditMessage() {
    _editingMessage.value = null
    _composerInput.value = ""
  }

  fun sendMessage() {
    val text = _composerInput.value.trim()
    if (text.isEmpty() || _streamingOverlay.value != null) return

    val currentProviders = providers.value
    val provider = currentProviders.find { it.id == _selectedProviderId.value }
      ?: currentProviders.firstOrNull { it.isDefault }
      ?: currentProviders.firstOrNull()

    if (provider == null) {
      _snackbarEvents.tryEmit("Add a provider first to start chatting.")
      openNewProviderEditor()
      return
    }

    if (provider.requiresApiKey && !repository.hasApiKey(provider.id)) {
      _snackbarEvents.tryEmit("Add your API key for ${provider.name} to start chatting.")
      openEditProviderEditor(provider)
      return
    }

    val modelId = _selectedModelId.value
      .ifBlank { provider.defaultModel }
      .ifBlank { provider.modelList.firstOrNull().orEmpty() }
    if (modelId.isBlank()) {
      _snackbarEvents.tryEmit("Select or enter a model ID for ${provider.name}.")
      openEditProviderEditor(provider)
      return
    }

    val editTarget = _editingMessage.value
    _composerInput.value = ""
    _editingMessage.value = null

    viewModelScope.launch {
      var convId = _activeConversationId.value
      val conversation = if (convId == null) {
        val created = repository.createConversation(
          title = deriveTitle(text),
          providerId = provider.id,
          modelId = modelId
        )
        convId = created.id
        _activeConversationId.value = convId
        created
      } else {
        repository.updateConversationModel(convId, provider.id, modelId)
        conversations.value.find { it.id == convId }
          ?: repository.createConversation(deriveTitle(text), provider.id, modelId).also {
            convId = it.id
            _activeConversationId.value = convId
          }
      }

      if (editTarget != null) {
        repository.deleteMessagesFrom(conversation.id, editTarget.timestamp)
      }

      val userMsg = MessageEntity(
        id = "msg_${UUID.randomUUID()}",
        conversationId = conversation.id,
        role = MessageRole.USER.name,
        content = text,
        timestamp = System.currentTimeMillis()
      )
      repository.saveMessage(userMsg)

      // Rename default-titled chats automatically from first user message
      if (conversation.title == "New chat") {
        repository.renameConversation(conversation.id, deriveTitle(text))
      }

      val history = repository.getMessages(conversation.id)
      startStreamingResponse(conversation.id, provider, modelId, history, conversation.systemPrompt)
    }
  }

  fun regenerateLastResponse() {
    val convId = _activeConversationId.value ?: return
    if (_streamingOverlay.value != null) return

    viewModelScope.launch {
      val currentProviders = providers.value
      val provider = currentProviders.find { it.id == _selectedProviderId.value }
        ?: currentProviders.firstOrNull { it.isDefault }
        ?: return@launch

      if (provider.requiresApiKey && !repository.hasApiKey(provider.id)) {
        _snackbarEvents.tryEmit("Add your API key for ${provider.name} first.")
        openEditProviderEditor(provider)
        return@launch
      }

      val modelId = _selectedModelId.value.ifBlank { provider.defaultModel }
      val history = repository.getMessages(convId)
      val lastAssistant = history.lastOrNull { it.roleType == MessageRole.ASSISTANT }
      if (lastAssistant != null) {
        repository.deleteMessage(lastAssistant.id)
      }
      val trimmedHistory = repository.getMessages(convId)
      if (trimmedHistory.isEmpty()) return@launch
      val sysPrompt = conversations.value.find { it.id == convId }?.systemPrompt.orEmpty()
      startStreamingResponse(convId, provider, modelId, trimmedHistory, sysPrompt)
    }
  }

  private fun startStreamingResponse(
    conversationId: String,
    provider: ProviderEntity,
    modelId: String,
    history: List<MessageEntity>,
    conversationSystemPrompt: String
  ) {
    streamJob?.cancel()
    val messageId = "msg_${UUID.randomUUID()}"
    val startedAt = System.currentTimeMillis()
    val contentBuf = StringBuilder()
    val thinkingBuf = StringBuilder()

    _streamingOverlay.value = StreamingOverlay(
      conversationId = conversationId,
      messageId = messageId,
      content = "",
      thinking = "",
      modelId = modelId,
      providerName = provider.name,
      startedAt = startedAt
    )

    streamJob = viewModelScope.launch {
      var errorText: String? = null
      var finalTokens = 0
      var finalDuration = 0L
      val lastUserQuery = history.lastOrNull { it.roleType == MessageRole.USER }?.content.orEmpty()
      val extraContext = workspace.buildExtraSystemContext(lastUserQuery)

      repository.streamCompletion(
        provider = provider,
        modelId = modelId,
        history = history,
        conversationSystemPrompt = conversationSystemPrompt,
        extraSystemContext = extraContext
      ).collect { event ->
        when (event) {
          is StreamEvent.Delta -> {
            contentBuf.append(event.text)
            _streamingOverlay.value = _streamingOverlay.value?.copy(content = contentBuf.toString())
          }

          is StreamEvent.ThinkingDelta -> {
            thinkingBuf.append(event.text)
            _streamingOverlay.value = _streamingOverlay.value?.copy(thinking = thinkingBuf.toString())
          }

          is StreamEvent.Completed -> {
            finalTokens = event.tokenCount
            finalDuration = event.durationMs
          }

          is StreamEvent.Failed -> {
            errorText = event.message
          }
        }
      }

      val duration = if (finalDuration > 0L) finalDuration else (System.currentTimeMillis() - startedAt)
      val finalContent = contentBuf.toString().trim()
      val finalThinking = thinkingBuf.toString().trim()

      val persisted = if (errorText != null && finalContent.isEmpty()) {
        MessageEntity(
          id = messageId,
          conversationId = conversationId,
          role = MessageRole.ASSISTANT.name,
          content = errorText ?: "Request failed.",
          modelId = modelId,
          providerName = provider.name,
          durationMs = duration,
          isError = true,
          timestamp = startedAt
        )
      } else {
        MessageEntity(
          id = messageId,
          conversationId = conversationId,
          role = MessageRole.ASSISTANT.name,
          content = finalContent.ifEmpty { "Stopped before generating text." },
          thinking = finalThinking,
          modelId = modelId,
          providerName = provider.name,
          durationMs = duration,
          tokenCount = finalTokens,
          isError = false,
          timestamp = startedAt
        )
      }

      repository.saveMessage(persisted)
      _streamingOverlay.value = null
      if (errorText != null && finalContent.isNotEmpty()) {
        _snackbarEvents.tryEmit(errorText ?: "Connection interrupted.")
      }
    }
  }

  fun stopStreaming() {
    val active = _streamingOverlay.value ?: return
    streamJob?.cancel()
    streamJob = null
    _streamingOverlay.value = null
    if (active.content.isNotBlank() || active.thinking.isNotBlank()) {
      viewModelScope.launch {
        repository.saveMessage(
          MessageEntity(
            id = active.messageId,
            conversationId = active.conversationId,
            role = MessageRole.ASSISTANT.name,
            content = active.content.trim(),
            thinking = active.thinking.trim(),
            modelId = active.modelId,
            providerName = active.providerName,
            durationMs = (System.currentTimeMillis() - active.startedAt).coerceAtLeast(1L),
            timestamp = active.startedAt
          )
        )
      }
    }
  }

  fun deleteConversation(id: String) {
    viewModelScope.launch {
      if (_activeConversationId.value == id) {
        stopStreaming()
        _activeConversationId.value = null
      }
      repository.deleteConversation(id)
    }
  }

  fun renameConversation(id: String, newTitle: String) {
    viewModelScope.launch {
      repository.renameConversation(id, newTitle)
    }
  }

  fun reportAndRemoveMessage(messageId: String, reason: String) {
    viewModelScope.launch {
      repository.deleteMessage(messageId)
      _snackbarEvents.tryEmit("Response flagged ($reason) and removed from this chat.")
    }
  }

  fun clearAllConversations() {
    viewModelScope.launch {
      stopStreaming()
      _activeConversationId.value = null
      repository.deleteAllConversations()
      _snackbarEvents.tryEmit("All conversations deleted.")
    }
  }

  fun saveProvider(
    existingId: String?,
    name: String,
    presetId: String,
    protocol: ProtocolType,
    baseUrl: String,
    defaultModel: String,
    requiresApiKey: Boolean,
    apiKeyInput: String?,
    cachedModels: List<String>,
    setAsDefault: Boolean
  ) {
    viewModelScope.launch {
      val saved = runCatching {
        repository.saveProvider(
          existingId = existingId,
          name = name,
          presetId = presetId,
          protocol = protocol,
          baseUrl = baseUrl,
          defaultModel = defaultModel,
          requiresApiKey = requiresApiKey,
          apiKeyInput = apiKeyInput,
          cachedModels = cachedModels,
          setAsDefault = setAsDefault
        )
      }.onFailure { err ->
        _snackbarEvents.tryEmit(err.message ?: "Failed to save provider.")
      }.getOrNull() ?: return@launch

      refreshKeyMapsAsync(repository.getProviders())
      if (setAsDefault || _selectedProviderId.value == saved.id || _selectedProviderId.value.isBlank()) {
        _selectedProviderId.value = saved.id
        _selectedModelId.value = saved.defaultModel
        repository.updateLastSelection(saved.id, saved.defaultModel)
      }
      closeProviderEditor()
      _snackbarEvents.tryEmit("${saved.name} saved.")
    }
  }

  fun setDefaultProvider(provider: ProviderEntity) {
    viewModelScope.launch {
      repository.setDefaultProvider(provider.id)
      _selectedProviderId.value = provider.id
      _selectedModelId.value = provider.defaultModel
      repository.updateLastSelection(provider.id, provider.defaultModel)
      _snackbarEvents.tryEmit("Switched to ${provider.name}.")
    }
  }

  fun deleteProvider(providerId: String) {
    viewModelScope.launch {
      repository.deleteProvider(providerId)
      closeProviderEditor()
      _snackbarEvents.tryEmit("Provider removed.")
    }
  }

  fun testConnection(
    providerId: String?,
    baseUrl: String,
    protocol: ProtocolType,
    apiKeyInput: String
  ) {
    _testState.value = TestConnectionState(testing = true, result = null)
    viewModelScope.launch {
      val res = repository.testProviderConnection(providerId, baseUrl, protocol, apiKeyInput)
      _testState.value = TestConnectionState(testing = false, result = res)
    }
  }

  fun clearTestState() {
    _testState.value = TestConnectionState()
  }

  fun updateThemeMode(mode: ThemeMode) = repository.updateThemeMode(mode)
  fun updateSystemPrompt(prompt: String) = repository.updateSystemPrompt(prompt)
  fun updateTemperature(temp: Float) = repository.updateTemperature(temp)
  fun updateMaxTokens(tokens: Int) = repository.updateMaxTokens(tokens)
  fun updateStreamingEnabled(enabled: Boolean) = repository.updateStreamingEnabled(enabled)
  fun updateScreenCaptureProtection(enabled: Boolean) = repository.updateScreenCaptureProtection(enabled)
  fun updateMcpHumanInTheLoop(enabled: Boolean) = repository.updateMcpHumanInTheLoop(enabled)
  fun updateMcpSystemPrompt(prompt: String) {
    repository.updateMcpSystemPrompt(prompt)
    _snackbarEvents.tryEmit("MCP safety prompt saved.")
  }

  fun openNewMcpEditor() {
    _mcpTestState.value = com.example.ui.screens.McpTestState()
    _mcpEditorTarget.value = McpEditorTarget.New
  }

  fun openEditMcpEditor(server: com.example.data.local.McpServerEntity) {
    _mcpTestState.value = com.example.ui.screens.McpTestState()
    _mcpEditorTarget.value = McpEditorTarget.Edit(
      server = server,
      authMode = repository.getMcpAuthMode(server.id),
      apiKeyHeaderName = repository.getMcpApiKeyHeaderName(server.id),
      customHeaders = repository.getMcpCustomHeaders(server.id)
    )
  }

  fun closeMcpEditor() {
    _mcpEditorTarget.value = null
    _mcpTestState.value = com.example.ui.screens.McpTestState()
  }

  fun clearMcpTestState() {
    _mcpTestState.value = com.example.ui.screens.McpTestState()
  }

  fun testMcpServer(
    serverId: String?,
    serverUrl: String,
    authMode: com.example.data.remote.McpAuthMode,
    authSecretInput: String,
    apiKeyHeaderName: String,
    customHeaders: List<com.example.data.remote.McpHeaderEntry>,
    clearExistingSecret: Boolean
  ) {
    _mcpTestState.value = com.example.ui.screens.McpTestState(testing = true)
    viewModelScope.launch {
      val result = repository.testMcpServer(
        serverId = serverId,
        serverUrl = serverUrl,
        authMode = authMode,
        authSecretInput = authSecretInput,
        apiKeyHeaderName = apiKeyHeaderName,
        customHeaders = customHeaders,
        clearExistingSecret = clearExistingSecret
      )
      _mcpTestState.value = com.example.ui.screens.McpTestState(testing = false, result = result)
    }
  }

  fun saveMcpServer(
    existingId: String?,
    name: String,
    serverUrl: String,
    authMode: com.example.data.remote.McpAuthMode,
    authSecretInput: String?,
    apiKeyHeaderName: String,
    customHeaders: List<com.example.data.remote.McpHeaderEntry>,
    enabled: Boolean,
    discoveredTools: List<com.example.data.remote.McpToolInfo>,
    serverInfo: String,
    validateBeforeSave: Boolean = false
  ) {
    viewModelScope.launch {
      var toolsToSave = discoveredTools
      var infoToSave = serverInfo
      var forceReplaceTools = discoveredTools.isNotEmpty()

      if (validateBeforeSave) {
        _mcpTestState.value = com.example.ui.screens.McpTestState(testing = true)
        val probe = repository.testMcpServer(
          serverId = existingId,
          serverUrl = serverUrl,
          authMode = authMode,
          authSecretInput = authSecretInput.orEmpty(),
          apiKeyHeaderName = apiKeyHeaderName,
          customHeaders = customHeaders,
          clearExistingSecret = authSecretInput == ""
        )
        _mcpTestState.value = com.example.ui.screens.McpTestState(testing = false, result = probe)
        if (!probe.ok) {
          return@launch
        }
        toolsToSave = probe.tools
        infoToSave = probe.serverName.ifBlank { serverInfo }
        forceReplaceTools = true
      }

      val saved = runCatching {
        repository.saveMcpServer(
          existingId = existingId,
          name = name,
          serverUrl = serverUrl,
          authMode = authMode,
          authSecretInput = authSecretInput,
          apiKeyHeaderName = apiKeyHeaderName,
          customHeaders = customHeaders,
          enabled = enabled,
          discoveredTools = toolsToSave,
          serverInfo = infoToSave,
          forceReplaceTools = forceReplaceTools
        )
      }.onFailure { err ->
        _snackbarEvents.tryEmit(err.message ?: "Failed to save MCP server.")
      }.getOrNull() ?: return@launch

      refreshMcpMetaMapsAsync(mcpServers.value + listOfNotNull(saved.takeIf { s -> mcpServers.value.none { it.id == s.id } }))
      closeMcpEditor()
      _snackbarEvents.tryEmit("${saved.name} saved.")
    }
  }

  fun toggleMcpServer(serverId: String, enabled: Boolean) {
    viewModelScope.launch {
      repository.setMcpServerEnabled(serverId, enabled)
    }
  }

  fun deleteMcpServer(serverId: String) {
    viewModelScope.launch {
      repository.deleteMcpServer(serverId)
      closeMcpEditor()
      _snackbarEvents.tryEmit("MCP server removed.")
    }
  }

  fun activeProvider(): ProviderEntity? {
    val list = providers.value
    return list.find { it.id == _selectedProviderId.value }
      ?: list.firstOrNull { it.isDefault }
      ?: list.firstOrNull()
  }

  fun activeProviderPresetName(provider: ProviderEntity): String {
    return ProviderPresets.findById(provider.presetId).shortLabel
  }

  fun receiveExternalText(text: String) {
    workspace.receiveExternalText(text)
  }

  fun usePromptInChat(promptContent: String) {
    _destination.value = AppDestination.CHAT
    _composerInput.value = promptContent
  }

  fun openConversationAsSkill(conversationId: String, title: String) {
    workspace.openSkillDraftFromConversation(conversationId, title) { id ->
      val msgs = repository.getMessages(id)
      msgs.filter { !it.isError && it.content.isNotBlank() }
        .takeLast(12)
        .joinToString("\n\n") { m ->
          val who = if (m.roleType == MessageRole.USER) "User" else "Assistant"
          "$who: ${m.content.take(1500)}"
        }
    }
  }

  fun addCustomModelToProvider(provider: ProviderEntity, rawModelId: String) {
    val clean = rawModelId.trim()
    if (clean.isEmpty()) return
    val updated = (provider.modelList + clean).distinct()
    viewModelScope.launch {
      repository.saveProvider(
        existingId = provider.id,
        name = provider.name,
        presetId = provider.presetId,
        protocol = provider.protocolType,
        baseUrl = provider.baseUrl,
        defaultModel = provider.defaultModel.ifBlank { clean },
        requiresApiKey = provider.requiresApiKey,
        apiKeyInput = null,
        cachedModels = updated,
        setAsDefault = provider.isDefault
      )
      _snackbarEvents.tryEmit("Added model \"$clean\" to ${provider.name}.")
    }
  }

  fun removeModelFromProvider(provider: ProviderEntity, modelId: String) {
    val remaining = provider.modelList.filterNot { it == modelId }
    val nextDefault = if (provider.defaultModel == modelId) remaining.firstOrNull().orEmpty() else provider.defaultModel
    viewModelScope.launch {
      repository.saveProvider(
        existingId = provider.id,
        name = provider.name,
        presetId = provider.presetId,
        protocol = provider.protocolType,
        baseUrl = provider.baseUrl,
        defaultModel = nextDefault,
        requiresApiKey = provider.requiresApiKey,
        apiKeyInput = null,
        cachedModels = remaining,
        setAsDefault = provider.isDefault
      )
      if (_selectedProviderId.value == provider.id && _selectedModelId.value == modelId) {
        _selectedModelId.value = nextDefault
      }
      _snackbarEvents.tryEmit("Removed \"$modelId\".")
    }
  }

  fun refreshProviderModels(provider: ProviderEntity) {
    viewModelScope.launch {
      val res = repository.testProviderConnection(provider.id, provider.baseUrl, provider.protocolType, "")
      if (res.ok) _snackbarEvents.tryEmit("Synced ${res.models.size} models from ${provider.name}.")
      else _snackbarEvents.tryEmit(res.message)
    }
  }

  private fun deriveTitle(text: String): String {
    val singleLine = text.replace("\n", " ").trim()
    return if (singleLine.length <= 42) singleLine else singleLine.take(40).trimEnd() + "…"
  }

  class Factory(
    private val repository: ChatRepository,
    private val workspaceRepository: WorkspaceRepository
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return ChatViewModel(repository, workspaceRepository) as T
    }
  }
}
