package com.example.ui

import com.example.data.local.KnowledgeDocEntity
import com.example.data.local.MemoryEntity
import com.example.data.local.PageActionEntity
import com.example.data.local.PipelineStepEntity
import com.example.data.local.PromptTemplateEntity
import com.example.data.local.SkillEntity
import com.example.data.local.WebMcpServerEntity
import com.example.data.remote.McpToolInfo
import com.example.data.remote.MemoryCodec
import com.example.data.remote.PromptCodec
import com.example.data.remote.SkillCodec
import com.example.data.remote.SlugHelper
import com.example.data.repository.WorkspaceRepository
import com.example.ui.screens.McpTestState
import com.example.ui.screens.settings.BridgeTestState
import com.example.ui.screens.settings.SettingsSection
import com.example.ui.screens.settings.SkillDraft
import com.example.ui.screens.settings.WebMcpEditorTarget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Manages Skills, Memory, Knowledge, Prompts, Pipelines, Page Actions, WebMCP,
 * Ollama tuning, Chrome AI bridge testing, and Share/Export actions for ChatViewModel.
 */
class WorkspaceController(
  private val repo: WorkspaceRepository,
  private val scope: CoroutineScope,
  private val snackbarEvents: MutableSharedFlow<String>,
  private val onPrefillAndSendChat: (String, Boolean) -> Unit
) {
  val skills: StateFlow<List<SkillEntity>> = repo.skills
    .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

  val memories: StateFlow<List<MemoryEntity>> = repo.memories
    .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

  val knowledgeDocs: StateFlow<List<KnowledgeDocEntity>> = repo.knowledgeDocs
    .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

  val prompts: StateFlow<List<PromptTemplateEntity>> = repo.prompts
    .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

  val pipelineSteps: StateFlow<List<PipelineStepEntity>> = repo.pipelineSteps
    .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

  val pageActions: StateFlow<List<PageActionEntity>> = repo.pageActions
    .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

  val webMcpServers: StateFlow<List<WebMcpServerEntity>> = repo.webMcpServers
    .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

  private val _maskedWebMcpTokens = MutableStateFlow<Map<String, String>>(emptyMap())
  val maskedWebMcpTokens: StateFlow<Map<String, String>> = _maskedWebMcpTokens.asStateFlow()

  private val _attachedSkillIds = MutableStateFlow(repo.getAttachedSkillIds())
  val attachedSkills: StateFlow<List<SkillEntity>> = combine(skills, _attachedSkillIds) { list, ids ->
    list.filter { it.id in ids && it.enabled }
  }.stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

  private val _activeSettingsSection = MutableStateFlow(SettingsSection.HUB)
  val activeSettingsSection: StateFlow<SettingsSection> = _activeSettingsSection.asStateFlow()

  private val _skillDraft = MutableStateFlow<SkillDraft?>(null)
  val skillDraft: StateFlow<SkillDraft?> = _skillDraft.asStateFlow()

  private val _memoryDraftFromChat = MutableStateFlow<String?>(null)
  val memoryDraftFromChat: StateFlow<String?> = _memoryDraftFromChat.asStateFlow()

  private val _pendingExternalText = MutableStateFlow<String?>(null)
  val pendingExternalText: StateFlow<String?> = _pendingExternalText.asStateFlow()

  private val _webMcpEditorTarget = MutableStateFlow<WebMcpEditorTarget?>(null)
  val webMcpEditorTarget: StateFlow<WebMcpEditorTarget?> = _webMcpEditorTarget.asStateFlow()

  private val _webMcpTestState = MutableStateFlow(McpTestState())
  val webMcpTestState: StateFlow<McpTestState> = _webMcpTestState.asStateFlow()

  private val _chromeAiTestState = MutableStateFlow(BridgeTestState())
  val chromeAiTestState: StateFlow<BridgeTestState> = _chromeAiTestState.asStateFlow()

  init {
    scope.launch {
      withContext(Dispatchers.IO) {
        runCatching { repo.ensureSeedDefaults() }
      }
    }
    scope.launch {
      runCatching {
        repo.webMcpServers.collect { list ->
          val tokens = withContext(Dispatchers.IO) {
            list.associate { it.id to runCatching { repo.getMaskedWebMcpToken(it.id) }.getOrDefault("") }
          }
          _maskedWebMcpTokens.value = tokens
        }
      }
    }
  }

  suspend fun buildExtraSystemContext(userQuery: String): String {
    val ids = _attachedSkillIds.value
    val activeAttached = if (ids.isEmpty()) emptyList() else attachedSkills.value.ifEmpty {
      skills.value.filter { it.id in ids && it.enabled }
    }
    return repo.buildExtraSystemContext(userQuery, activeAttached)
  }

  // ---- Navigation inside Settings ----
  fun openSection(section: SettingsSection) {
    _activeSettingsSection.value = section
  }

  fun backToHub() {
    _activeSettingsSection.value = SettingsSection.HUB
  }

  // ---- Skill attachment in chat (persisted locally on device) ----
  fun attachSkill(skill: SkillEntity) {
    val current = _attachedSkillIds.value
    if (skill.id !in current) {
      val updated = current + skill.id
      _attachedSkillIds.value = updated
      repo.updateAttachedSkillIds(updated)
      snackbarEvents.tryEmit("Skill \"${skill.name}\" attached to chat.")
    }
  }

  fun detachSkill(skillId: String) {
    val updated = _attachedSkillIds.value - skillId
    _attachedSkillIds.value = updated
    repo.updateAttachedSkillIds(updated)
  }

  fun clearAttachedSkills() {
    _attachedSkillIds.value = emptySet()
    repo.updateAttachedSkillIds(emptySet())
  }

  // ---- Skill editor & create-from-chat ----
  fun openNewSkillDraft() {
    _skillDraft.value = SkillDraft(source = "manual")
  }

  fun openEditSkillDraft(skill: SkillEntity) {
    _skillDraft.value = SkillDraft(
      existingId = skill.id,
      name = skill.name,
      slug = skill.slug,
      description = skill.description,
      instructions = skill.instructions,
      examplePrompt = skill.examplePrompt,
      tags = skill.tags,
      alwaysActive = skill.alwaysActive,
      enabled = skill.enabled,
      source = skill.source
    )
  }

  fun openSkillDraftFromMessage(messageContent: String, suggestedTitle: String = "") {
    val cleaned = messageContent.trim()
    val firstHeading = cleaned.lines()
      .firstOrNull { it.trim().isNotEmpty() }
      ?.trimStart('#', '*', '-', ' ')
      ?.take(42)
      .orEmpty()
    val name = suggestedTitle.ifBlank { firstHeading.ifBlank { "Chat Skill" } }
    _skillDraft.value = SkillDraft(
      name = name,
      slug = SlugHelper.toSlug(name),
      description = "Created from a chat reply",
      instructions = cleaned.take(16_000),
      source = "chat"
    )
  }

  fun openSkillDraftFromConversation(conversationId: String, title: String, loader: suspend (String) -> String) {
    scope.launch {
      val content = loader(conversationId)
      if (content.isBlank()) {
        snackbarEvents.tryEmit("This chat has no messages to turn into a skill yet.")
        return@launch
      }
      _skillDraft.value = SkillDraft(
        name = title.take(48).ifBlank { "Workflow Skill" },
        slug = SlugHelper.toSlug(title),
        description = "Reusable workflow captured from chat \"$title\"",
        instructions = "Follow this approach demonstrated in our previous conversation:\n\n$content".take(16_000),
        source = "chat"
      )
    }
  }

  fun closeSkillDraft() {
    _skillDraft.value = null
  }

  fun saveSkill(draft: SkillDraft) {
    scope.launch {
      val saved = repo.saveSkill(
        existingId = draft.existingId,
        name = draft.name,
        slug = draft.slug,
        description = draft.description,
        instructions = draft.instructions,
        examplePrompt = draft.examplePrompt,
        tags = draft.tags,
        alwaysActive = draft.alwaysActive,
        enabled = draft.enabled,
        source = draft.source
      )
      _skillDraft.value = null
      snackbarEvents.tryEmit("Skill \"${saved.name}\" saved.")
    }
  }

  fun toggleSkill(id: String, enabled: Boolean) {
    scope.launch { repo.setSkillEnabled(id, enabled) }
  }

  fun toggleSkillAlwaysActive(skill: SkillEntity, alwaysActive: Boolean) {
    scope.launch {
      repo.saveSkill(
        existingId = skill.id,
        name = skill.name,
        slug = skill.slug,
        description = skill.description,
        instructions = skill.instructions,
        examplePrompt = skill.examplePrompt,
        tags = skill.tags,
        alwaysActive = alwaysActive,
        enabled = skill.enabled,
        source = skill.source
      )
    }
  }

  fun deleteSkill(id: String) {
    scope.launch {
      repo.deleteSkill(id)
      val updated = _attachedSkillIds.value - id
      _attachedSkillIds.value = updated
      repo.updateAttachedSkillIds(updated)
      snackbarEvents.tryEmit("Skill deleted.")
    }
  }

  fun importSkillsFromText(raw: String, source: String, fallbackName: String) {
    scope.launch {
      val imported = repo.importSkillsFromText(raw, source, fallbackName.ifBlank { "Imported Skill" })
      if (imported.isEmpty()) snackbarEvents.tryEmit("No valid skill content found.")
      else snackbarEvents.tryEmit("Imported ${imported.size} skill${if (imported.size == 1) "" else "s"}.")
    }
  }

  fun importSkillsFromUrl(url: String, onDone: (String?) -> Unit) {
    scope.launch {
      val (list, err) = repo.importSkillsFromUrl(url)
      if (err == null) {
        snackbarEvents.tryEmit("Imported ${list.size} skill${if (list.size == 1) "" else "s"} from URL.")
      }
      onDone(err)
    }
  }

  fun exportSkillMarkdown(skill: SkillEntity): String = SkillCodec.toMarkdown(skill)
  fun exportAllSkillsJson(): String = SkillCodec.toJsonArray(skills.value)

  // ---- Memory ----
  fun openMemoryDraftFromChat(content: String) {
    _memoryDraftFromChat.value = content.trim().take(1_000)
  }

  fun closeMemoryDraftFromChat() {
    _memoryDraftFromChat.value = null
  }

  fun saveMemory(existingId: String?, content: String, category: String, enabled: Boolean, source: String = "manual") {
    if (content.isBlank()) return
    scope.launch {
      repo.saveMemory(existingId, content, category, enabled, source)
      _memoryDraftFromChat.value = null
      snackbarEvents.tryEmit("Memory saved.")
    }
  }

  fun toggleMemory(id: String, enabled: Boolean) {
    scope.launch { repo.setMemoryEnabled(id, enabled) }
  }

  fun deleteMemory(id: String) {
    scope.launch { repo.deleteMemory(id) }
  }

  fun clearMemories() {
    scope.launch {
      repo.clearMemories()
      snackbarEvents.tryEmit("All memories cleared.")
    }
  }

  fun importMemoriesFromText(raw: String, source: String) {
    scope.launch {
      val list = repo.importMemoriesFromText(raw, source)
      if (list.isEmpty()) snackbarEvents.tryEmit("No memory items found.")
      else snackbarEvents.tryEmit("Imported ${list.size} memor${if (list.size == 1) "y" else "ies"}.")
    }
  }

  fun importMemoriesFromUrl(url: String, onDone: (String?) -> Unit) {
    scope.launch {
      val (list, err) = repo.importMemoriesFromUrl(url)
      if (err == null) {
        snackbarEvents.tryEmit("Imported ${list.size} memor${if (list.size == 1) "y" else "ies"} from URL.")
      }
      onDone(err)
    }
  }

  fun exportMemoriesJson(): String = MemoryCodec.toJsonArray(memories.value)
  fun exportMemoriesMarkdown(): String = MemoryCodec.toMarkdown(memories.value)

  // ---- Knowledge ----
  fun addKnowledgeText(title: String, content: String, source: String) {
    if (content.isBlank()) return
    scope.launch {
      repo.addKnowledgeDoc(title.ifBlank { "Knowledge Note" }, content, source)
      snackbarEvents.tryEmit("Added to Knowledge Base.")
    }
  }

  fun importKnowledgeUrl(url: String, onDone: (String?) -> Unit) {
    scope.launch {
      val (doc, err) = repo.importKnowledgeFromUrl(url)
      if (doc != null) snackbarEvents.tryEmit("Added \"${doc.title}\" to Knowledge Base.")
      onDone(err)
    }
  }

  fun toggleKnowledge(id: String, enabled: Boolean) {
    scope.launch { repo.setKnowledgeEnabled(id, enabled) }
  }

  fun deleteKnowledge(id: String) {
    scope.launch { repo.deleteKnowledge(id) }
  }

  // ---- Prompts ----
  fun savePrompt(existingId: String?, title: String, category: String, description: String, content: String) {
    if (content.isBlank()) return
    scope.launch {
      repo.savePrompt(existingId, title, category, description, content)
      snackbarEvents.tryEmit("Prompt template saved.")
    }
  }

  fun deletePrompt(id: String) {
    scope.launch { repo.deletePrompt(id) }
  }

  fun importPromptsFromText(raw: String) {
    scope.launch {
      val list = repo.importPromptsFromText(raw)
      if (list.isEmpty()) snackbarEvents.tryEmit("No prompt templates found.")
      else snackbarEvents.tryEmit("Imported ${list.size} prompt${if (list.size == 1) "" else "s"}.")
    }
  }

  fun exportPromptsJson(): String = PromptCodec.toJsonArray(prompts.value)

  // ---- Pipelines ----
  fun savePipelineStep(existingId: String?, name: String, phase: String, instruction: String, enabled: Boolean) {
    if (instruction.isBlank()) return
    scope.launch {
      repo.savePipelineStep(existingId, name, phase, instruction, enabled)
      snackbarEvents.tryEmit("Pipeline step saved.")
    }
  }

  fun togglePipelineStep(id: String, enabled: Boolean) {
    scope.launch { repo.setPipelineStepEnabled(id, enabled) }
  }

  fun deletePipelineStep(id: String) {
    scope.launch { repo.deletePipelineStep(id) }
  }

  // ---- Page Actions ----
  fun receiveExternalText(text: String) {
    val clean = text.trim().take(24_000)
    if (clean.isNotEmpty()) _pendingExternalText.value = clean
  }

  fun dismissExternalText() {
    _pendingExternalText.value = null
  }

  fun runPageAction(action: PageActionEntity, rawText: String) {
    val rendered = if (action.promptTemplate.contains("{{text}}")) {
      action.promptTemplate.replace("{{text}}", rawText.trim())
    } else {
      "${action.promptTemplate.trim()}\n\n${rawText.trim()}"
    }
    _pendingExternalText.value = null
    onPrefillAndSendChat(rendered, true)
  }

  fun runPageActionOnUrl(action: PageActionEntity, url: String, onDone: (String?) -> Unit) {
    scope.launch {
      val res = repo.fetchPageText(url)
      if (!res.ok) {
        onDone(res.error ?: "Could not fetch page text.")
        return@launch
      }
      val rendered = if (action.promptTemplate.contains("{{text}}")) {
        action.promptTemplate.replace("{{text}}", res.text)
      } else {
        "${action.promptTemplate.trim()}\n\n${res.text}"
      }
      onDone(null)
      onPrefillAndSendChat(rendered, true)
    }
  }

  fun savePageAction(existingId: String?, title: String, description: String, template: String, enabled: Boolean) {
    scope.launch {
      repo.savePageAction(existingId, title, description, template, enabled)
      snackbarEvents.tryEmit("Page Action saved.")
    }
  }

  fun togglePageAction(id: String, enabled: Boolean) {
    scope.launch { repo.setPageActionEnabled(id, enabled) }
  }

  fun deletePageAction(id: String) {
    scope.launch { repo.deletePageAction(id) }
  }

  // ---- WebMCP ----
  fun openNewWebMcpEditor() {
    _webMcpTestState.value = McpTestState()
    _webMcpEditorTarget.value = WebMcpEditorTarget.New
  }

  fun openEditWebMcpEditor(server: WebMcpServerEntity) {
    _webMcpTestState.value = McpTestState()
    _webMcpEditorTarget.value = WebMcpEditorTarget.Edit(server)
  }

  fun closeWebMcpEditor() {
    _webMcpEditorTarget.value = null
    _webMcpTestState.value = McpTestState()
  }

  fun clearWebMcpTestState() {
    _webMcpTestState.value = McpTestState()
  }

  fun testWebMcpServer(serverId: String?, url: String, tokenInput: String) {
    _webMcpTestState.value = McpTestState(testing = true)
    scope.launch {
      val result = repo.testWebMcpServer(serverId, url, tokenInput)
      _webMcpTestState.value = McpTestState(testing = false, result = result)
    }
  }

  fun saveWebMcpServer(
    existingId: String?,
    name: String,
    url: String,
    tokenInput: String?,
    enabled: Boolean,
    tools: List<McpToolInfo>,
    serverInfo: String
  ) {
    scope.launch {
      runCatching {
        repo.saveWebMcpServer(existingId, name, url, tokenInput, enabled, tools, serverInfo)
      }.onSuccess {
        closeWebMcpEditor()
        snackbarEvents.tryEmit("${it.name} saved.")
      }.onFailure { err ->
        snackbarEvents.tryEmit(err.message ?: "Failed to save WebMCP endpoint.")
      }
    }
  }

  fun toggleWebMcpServer(id: String, enabled: Boolean) {
    scope.launch { repo.setWebMcpEnabled(id, enabled) }
  }

  fun deleteWebMcpServer(id: String) {
    scope.launch {
      repo.deleteWebMcpServer(id)
      closeWebMcpEditor()
      snackbarEvents.tryEmit("WebMCP endpoint removed.")
    }
  }

  // ---- Chrome AI Bridge (Beta) ----
  fun testChromeAiBridge(url: String) {
    if (url.isBlank()) {
      _chromeAiTestState.value = BridgeTestState(ok = false, message = "Enter a bridge HTTPS or local URL first.")
      return
    }
    _chromeAiTestState.value = BridgeTestState(testing = true)
    scope.launch {
      val res = repo.fetchPageText(url)
      _chromeAiTestState.value = if (res.ok) {
        BridgeTestState(ok = true, message = "Bridge reachable (${res.text.length} chars received).")
      } else {
        BridgeTestState(ok = false, message = res.error ?: "Bridge unreachable.")
      }
    }
  }

  fun clearChromeAiTestState() {
    _chromeAiTestState.value = BridgeTestState()
  }

  // ---- Share / Export ----
  fun exportConversation(conversationId: String, format: String, onReady: (String) -> Unit) {
    scope.launch {
      val content = repo.exportConversationText(conversationId, format)
      if (content.isBlank()) snackbarEvents.tryEmit("No messages to export in this chat.")
      else onReady(content)
    }
  }

  fun exportFullBackup(onReady: (String) -> Unit) {
    scope.launch {
      val json = repo.exportFullBackupJson()
      onReady(json)
    }
  }

  fun importFullBackup(raw: String) {
    scope.launch {
      repo.importFullBackupJson(raw)
        .onSuccess { msg -> snackbarEvents.tryEmit(msg) }
        .onFailure { err -> snackbarEvents.tryEmit(err.message ?: "Could not restore backup.") }
    }
  }

  // ---- Preferences ----
  fun updateOllamaKeepAlive(value: String) = repo.updateOllamaKeepAlive(value)
  fun updateOllamaNumCtx(numCtx: Int) = repo.updateOllamaNumCtx(numCtx)
  fun updateOllamaTopP(topP: Float) = repo.updateOllamaTopP(topP)
  fun updateOllamaRepeatPenalty(penalty: Float) = repo.updateOllamaRepeatPenalty(penalty)
  fun updateChromeAi(enabled: Boolean, bridgeUrl: String) = repo.updateChromeAi(enabled, bridgeUrl)
  fun updateMemoryEnabled(enabled: Boolean) = repo.updateMemoryEnabled(enabled)
  fun updateKnowledgeEnabled(enabled: Boolean) = repo.updateKnowledgeEnabled(enabled)
  fun updatePipelinesEnabled(enabled: Boolean) = repo.updatePipelinesEnabled(enabled)
  fun updateSkillsAutoInjectEnabled(enabled: Boolean) = repo.updateSkillsAutoInjectEnabled(enabled)
}
