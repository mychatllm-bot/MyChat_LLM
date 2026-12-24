package com.example.ui

import android.app.Activity
import android.view.WindowManager
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.McpServerEntity
import com.example.ui.components.ModelPickerSheet
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.McpEditorSheet
import com.example.ui.screens.ProviderEditorSheet
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.settings.MemoryEditDialog
import com.example.ui.screens.settings.SkillDraftDialog
import com.example.ui.theme.KeyChatTheme

@Composable
fun KeyChatRoot(viewModel: ChatViewModel) {
  val settings by viewModel.settings.collectAsStateWithLifecycle()
  val destination by viewModel.destination.collectAsStateWithLifecycle()
  val providers by viewModel.providers.collectAsStateWithLifecycle()
  val conversations by viewModel.conversations.collectAsStateWithLifecycle()
  val activeConversationId by viewModel.activeConversationId.collectAsStateWithLifecycle()
  val messages by viewModel.messages.collectAsStateWithLifecycle()
  val isStreaming by viewModel.isStreaming.collectAsStateWithLifecycle()
  val selectedProviderId by viewModel.selectedProviderId.collectAsStateWithLifecycle()
  val selectedModelId by viewModel.selectedModelId.collectAsStateWithLifecycle()
  val composerInput by viewModel.composerInput.collectAsStateWithLifecycle()
  val editingMessage by viewModel.editingMessage.collectAsStateWithLifecycle()
  val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
  val keyStatusMap by viewModel.keyStatusMap.collectAsStateWithLifecycle()
  val maskedKeysMap by viewModel.maskedKeysMap.collectAsStateWithLifecycle()
  val showModelSheet by viewModel.showModelSheet.collectAsStateWithLifecycle()
  val editorTarget by viewModel.editorProvider.collectAsStateWithLifecycle()
  val testState by viewModel.testState.collectAsStateWithLifecycle()
  val mcpServers by viewModel.mcpServers.collectAsStateWithLifecycle()
  val maskedMcpTokens by viewModel.maskedMcpTokens.collectAsStateWithLifecycle()
  val mcpAuthModes by viewModel.mcpAuthModes.collectAsStateWithLifecycle()
  val mcpHeaderCounts by viewModel.mcpHeaderCounts.collectAsStateWithLifecycle()
  val mcpEditorTarget by viewModel.mcpEditorTarget.collectAsStateWithLifecycle()
  val mcpTestState by viewModel.mcpTestState.collectAsStateWithLifecycle()

  // Workspace flows
  val ws = viewModel.workspace
  val activeSettingsSection by ws.activeSettingsSection.collectAsStateWithLifecycle()
  val skills by ws.skills.collectAsStateWithLifecycle()
  val memories by ws.memories.collectAsStateWithLifecycle()
  val knowledgeDocs by ws.knowledgeDocs.collectAsStateWithLifecycle()
  val prompts by ws.prompts.collectAsStateWithLifecycle()
  val attachedSkills by ws.attachedSkills.collectAsStateWithLifecycle()
  val skillDraft by ws.skillDraft.collectAsStateWithLifecycle()
  val memoryDraftFromChat by ws.memoryDraftFromChat.collectAsStateWithLifecycle()
  val pendingExternalText by ws.pendingExternalText.collectAsStateWithLifecycle()

  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(Unit) {
    viewModel.snackbarEvents.collect { msg ->
      snackbarHostState.showSnackbar(msg)
    }
  }

  // Directly paste shared / selected text from other apps into the composer
  LaunchedEffect(pendingExternalText) {
    val shared = pendingExternalText
    if (!shared.isNullOrBlank()) {
      ws.dismissExternalText()
      viewModel.usePromptInChat(shared)
    }
  }

  val activeProvider = remember(providers, selectedProviderId) {
    providers.find { it.id == selectedProviderId }
      ?: providers.firstOrNull { it.isDefault }
      ?: providers.firstOrNull()
  }

  val view = LocalView.current
  LaunchedEffect(settings.screenCaptureProtection) {
    val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
    if (settings.screenCaptureProtection) {
      window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    } else {
      window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
  }

  KeyChatTheme(themeMode = settings.themeMode) {
    Scaffold(
      snackbarHost = { SnackbarHost(snackbarHostState) },
      contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
      ) {
        Crossfade(targetState = destination, label = "root_nav") { screen ->
          when (screen) {
            AppDestination.CHAT -> {
              ChatScreen(
                providers = providers,
                activeProvider = activeProvider,
                activeModelId = selectedModelId,
                keyStatusMap = keyStatusMap,
                conversations = conversations,
                activeConversationId = activeConversationId,
                messages = messages,
                isStreaming = isStreaming,
                composerInput = composerInput,
                editingMessage = editingMessage,
                searchQuery = searchQuery,
                skills = skills,
                prompts = prompts,
                attachedSkills = attachedSkills,
                onAttachSkill = ws::attachSkill,
                onDetachSkill = ws::detachSkill,
                onSaveReplyAsSkill = { content -> ws.openSkillDraftFromMessage(content) },
                onSaveReplyToMemory = { content -> ws.openMemoryDraftFromChat(content) },
                onSaveChatAsSkill = { conv -> viewModel.openConversationAsSkill(conv.id, conv.title) },
                onSearchChange = viewModel::updateSearchQuery,
                onComposerInputChange = viewModel::updateComposerInput,
                onSend = viewModel::sendMessage,
                onStop = viewModel::stopStreaming,
                onQuickPrompt = viewModel::sendQuickPrompt,
                onEditMessage = viewModel::beginEditMessage,
                onCancelEdit = viewModel::cancelEditMessage,
                onRegenerate = viewModel::regenerateLastResponse,
                onReportMessage = viewModel::reportAndRemoveMessage,
                onNewChat = viewModel::startNewChat,
                onSelectConversation = viewModel::selectConversation,
                onRenameConversation = viewModel::renameConversation,
                onDeleteConversation = viewModel::deleteConversation,
                onOpenModelSheet = viewModel::openModelSheet,
                onOpenSettings = viewModel::openSettings,
                onSetupProviderKey = { prov ->
                  if (prov != null) viewModel.openEditProviderEditor(prov)
                  else viewModel.openNewProviderEditor()
                }
              )
            }

            AppDestination.SETTINGS -> {
              SettingsScreen(
                activeSection = activeSettingsSection,
                onSelectSection = ws::openSection,
                onBackToHub = ws::backToHub,
                onBackToChat = viewModel::closeSettings,
                providers = providers,
                activeProviderId = activeProvider?.id.orEmpty(),
                activeModelId = selectedModelId,
                mcpServers = mcpServers,
                conversations = conversations,
                skills = skills,
                memories = memories,
                knowledgeDocs = knowledgeDocs,
                prompts = prompts,
                keyStatusMap = keyStatusMap,
                maskedKeysMap = maskedKeysMap,
                maskedMcpTokens = maskedMcpTokens,
                mcpAuthModes = mcpAuthModes,
                mcpHeaderCounts = mcpHeaderCounts,
                settings = settings,
                onAddProvider = viewModel::openNewProviderEditor,
                onEditProvider = viewModel::openEditProviderEditor,
                onSetDefaultProvider = viewModel::setDefaultProvider,
                onSelectModel = viewModel::selectModel,
                onAddCustomModel = viewModel::addCustomModelToProvider,
                onRemoveModel = viewModel::removeModelFromProvider,
                onRefreshProvider = viewModel::refreshProviderModels,
                onAddMcpServer = viewModel::openNewMcpEditor,
                onEditMcpServer = viewModel::openEditMcpEditor,
                onToggleMcpServer = viewModel::toggleMcpServer,
                onMcpHumanInTheLoopChange = viewModel::updateMcpHumanInTheLoop,
                onMcpSystemPromptChange = viewModel::updateMcpSystemPrompt,
                onThemeChange = viewModel::updateThemeMode,
                onSystemPromptChange = viewModel::updateSystemPrompt,
                onTemperatureChange = viewModel::updateTemperature,
                onMaxTokensChange = viewModel::updateMaxTokens,
                onStreamingChange = viewModel::updateStreamingEnabled,
                onScreenCaptureProtectionChange = viewModel::updateScreenCaptureProtection,
                onClearAllChats = viewModel::clearAllConversations,
                onOllamaKeepAliveChange = ws::updateOllamaKeepAlive,
                onOllamaNumCtxChange = ws::updateOllamaNumCtx,
                onOllamaTopPChange = ws::updateOllamaTopP,
                onOllamaRepeatPenaltyChange = ws::updateOllamaRepeatPenalty,
                onToggleSkillsAutoInject = ws::updateSkillsAutoInjectEnabled,
                onNewSkill = ws::openNewSkillDraft,
                onEditSkill = ws::openEditSkillDraft,
                onToggleSkill = ws::toggleSkill,
                onToggleSkillAlwaysActive = ws::toggleSkillAlwaysActive,
                onDeleteSkill = ws::deleteSkill,
                onAttachSkillToChat = { sk ->
                  ws.attachSkill(sk)
                  viewModel.closeSettings()
                },
                onImportSkillsText = ws::importSkillsFromText,
                onImportSkillsUrl = ws::importSkillsFromUrl,
                onExportAllSkillsJson = ws::exportAllSkillsJson,
                onToggleMemoryEnabled = ws::updateMemoryEnabled,
                onSaveMemory = ws::saveMemory,
                onToggleMemory = ws::toggleMemory,
                onDeleteMemory = ws::deleteMemory,
                onClearMemories = ws::clearMemories,
                onImportMemoriesText = ws::importMemoriesFromText,
                onImportMemoriesUrl = ws::importMemoriesFromUrl,
                onExportMemoriesJson = ws::exportMemoriesJson,
                onExportMemoriesMarkdown = ws::exportMemoriesMarkdown,
                onToggleKnowledgeEnabled = ws::updateKnowledgeEnabled,
                onAddKnowledgeText = ws::addKnowledgeText,
                onImportKnowledgeUrl = ws::importKnowledgeUrl,
                onToggleKnowledge = ws::toggleKnowledge,
                onDeleteKnowledge = ws::deleteKnowledge,
                onSavePrompt = ws::savePrompt,
                onDeletePrompt = ws::deletePrompt,
                onUsePromptInChat = viewModel::usePromptInChat,
                onImportPromptsText = ws::importPromptsFromText,
                onExportPromptsJson = ws::exportPromptsJson,
                onExportConversation = ws::exportConversation,
                onExportFullBackup = ws::exportFullBackup,
                onImportFullBackup = ws::importFullBackup
              )
            }
          }
        }
      }
    }

    if (showModelSheet) {
      ModelPickerSheet(
        providers = providers,
        activeProviderId = activeProvider?.id.orEmpty(),
        activeModelId = selectedModelId,
        keyStatusMap = keyStatusMap,
        onSelectModel = viewModel::selectModel,
        onAddProvider = viewModel::openNewProviderEditor,
        onEditProvider = viewModel::openEditProviderEditor,
        onDismiss = viewModel::closeModelSheet
      )
    }

    editorTarget?.let { target ->
      val existing = (target as? ChatViewModel.EditorTarget.Edit)?.provider
      ProviderEditorSheet(
        existing = existing,
        existingMaskedKey = existing?.let { maskedKeysMap[it.id].orEmpty() }.orEmpty(),
        testState = testState,
        onTestConnection = viewModel::testConnection,
        onClearTestState = viewModel::clearTestState,
        onSave = viewModel::saveProvider,
        onDelete = viewModel::deleteProvider,
        onDismiss = viewModel::closeProviderEditor
      )
    }

    mcpEditorTarget?.let { target ->
      val edit = target as? ChatViewModel.McpEditorTarget.Edit
      val existing = edit?.server
      McpEditorSheet(
        existing = existing,
        initialAuthMode = edit?.authMode ?: com.example.data.remote.McpAuthMode.NO_AUTH,
        initialApiKeyHeaderName = edit?.apiKeyHeaderName
          ?: com.example.data.remote.McpConnectionConfig.DEFAULT_API_KEY_HEADER,
        initialCustomHeaders = edit?.customHeaders.orEmpty(),
        existingMaskedToken = existing?.let { maskedMcpTokens[it.id].orEmpty() }.orEmpty(),
        testState = mcpTestState,
        onTestServer = viewModel::testMcpServer,
        onClearTestState = viewModel::clearMcpTestState,
        onSave = viewModel::saveMcpServer,
        onDelete = viewModel::deleteMcpServer,
        onDismiss = viewModel::closeMcpEditor
      )
    }

    skillDraft?.let { draft ->
      SkillDraftDialog(
        draft = draft,
        onSave = ws::saveSkill,
        onDismiss = ws::closeSkillDraft
      )
    }

    memoryDraftFromChat?.let { draftText ->
      MemoryEditDialog(
        initialContent = draftText,
        initialCategory = "fact",
        title = "Save to Memory",
        onSave = { content, category ->
          ws.saveMemory(null, content, category, true, "chat")
        },
        onDismiss = ws::closeMemoryDraftFromChat
      )
    }
  }
}
