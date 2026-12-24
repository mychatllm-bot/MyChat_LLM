package com.example.data.repository

import com.example.data.local.AppPreferences
import com.example.data.local.ConversationDao
import com.example.data.local.KnowledgeDocDao
import com.example.data.local.KnowledgeDocEntity
import com.example.data.local.MemoryDao
import com.example.data.local.MemoryEntity
import com.example.data.local.MessageDao
import com.example.data.local.PageActionDao
import com.example.data.local.PageActionEntity
import com.example.data.local.PipelineStepDao
import com.example.data.local.PipelineStepEntity
import com.example.data.local.PromptTemplateDao
import com.example.data.local.PromptTemplateEntity
import com.example.data.local.SkillDao
import com.example.data.local.SkillEntity
import com.example.data.local.WebMcpServerDao
import com.example.data.local.WebMcpServerEntity
import com.example.data.remote.FetchTextResult
import com.example.data.remote.KnowledgeRetriever
import com.example.data.remote.McpClient
import com.example.data.remote.McpTestResult
import com.example.data.remote.McpToolCodec
import com.example.data.remote.McpToolInfo
import com.example.data.remote.MemoryCodec
import com.example.data.remote.PromptCodec
import com.example.data.remote.RemoteTextFetcher
import com.example.data.remote.SkillCodec
import com.example.data.remote.SlugHelper
import com.example.data.remote.WorkspaceExportBuilder
import com.example.data.security.ApiKeyVault
import com.example.data.security.SecurityGuard
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class WorkspaceRepository(
  private val skillDao: SkillDao,
  private val memoryDao: MemoryDao,
  private val knowledgeDocDao: KnowledgeDocDao,
  private val promptTemplateDao: PromptTemplateDao,
  private val pipelineStepDao: PipelineStepDao,
  private val pageActionDao: PageActionDao,
  private val webMcpServerDao: WebMcpServerDao,
  private val conversationDao: ConversationDao,
  private val messageDao: MessageDao,
  private val apiKeyVault: ApiKeyVault,
  private val preferences: AppPreferences,
  private val remoteFetcher: RemoteTextFetcher,
  private val mcpClient: McpClient
) {
  val skills: Flow<List<SkillEntity>> = skillDao.observeAll()
  val memories: Flow<List<MemoryEntity>> = memoryDao.observeAll()
  val knowledgeDocs: Flow<List<KnowledgeDocEntity>> = knowledgeDocDao.observeAll()
  val prompts: Flow<List<PromptTemplateEntity>> = promptTemplateDao.observeAll()
  val pipelineSteps: Flow<List<PipelineStepEntity>> = pipelineStepDao.observeAll()
  val pageActions: Flow<List<PageActionEntity>> = pageActionDao.observeAll()
  val webMcpServers: Flow<List<WebMcpServerEntity>> = webMcpServerDao.observeAll()

  suspend fun ensureSeedDefaults() {
    val now = System.currentTimeMillis()
    if (skillDao.count() == 0) {
      skillDao.upsertAll(
        listOf(
          SkillEntity(
            id = "skill_concise_mentor",
            name = "Concise Explainer",
            slug = "explain",
            description = "Explain complex topics clearly with a simple analogy and 3 bullet takeaways.",
            instructions = "Explain the user's topic in plain language. Start with a one-sentence TL;DR, give a relatable analogy, then finish with 3 short bullet takeaways.",
            examplePrompt = "How does quantization shrink an LLM?",
            tags = "learning, clarity",
            alwaysActive = false,
            enabled = true,
            source = "manual",
            createdAt = now,
            updatedAt = now
          ),
          SkillEntity(
            id = "skill_kotlin_reviewer",
            name = "Code Reviewer",
            slug = "review",
            description = "Spot bugs, edge cases, and readability improvements with concise fixes.",
            instructions = "Review the provided code carefully. Organize feedback into: 1) Critical bugs or security risks, 2) Edge cases, 3) Cleaner refactored snippet.",
            examplePrompt = "Review this Kotlin coroutine snippet.",
            tags = "coding, review",
            alwaysActive = false,
            enabled = true,
            source = "manual",
            createdAt = now + 1,
            updatedAt = now + 1
          )
        )
      )
    }

    if (promptTemplateDao.count() == 0) {
      promptTemplateDao.upsertAll(
        listOf(
          PromptTemplateEntity(
            id = "prm_summarize",
            title = "Executive Summary",
            category = "Writing",
            description = "Condense long notes into key points and next steps.",
            content = "Summarize the following text into a 2-sentence overview, 5 bullet key points, and clear action items:\n\n{{input}}",
            createdAt = now,
            updatedAt = now
          ),
          PromptTemplateEntity(
            id = "prm_rewrite",
            title = "Polish & Tighten",
            category = "Writing",
            description = "Make drafts clearer, shorter, and more confident.",
            content = "Rewrite the following text to be clearer, sharper, and concise while preserving its meaning:\n\n{{input}}",
            createdAt = now + 1,
            updatedAt = now + 1
          ),
          PromptTemplateEntity(
            id = "prm_debug",
            title = "Debug Step-by-Step",
            category = "Coding",
            description = "Diagnose an error message and suggest the safest fix.",
            content = "Help me diagnose this issue. Explain the likely root cause, how to verify it, and give the minimal fix:\n\n{{input}}",
            createdAt = now + 2,
            updatedAt = now + 2
          )
        )
      )
    }

    if (pipelineStepDao.count() == 0) {
      pipelineStepDao.upsert(
        PipelineStepEntity(
          id = "pipe_structure",
          name = "Structured Reasoning",
          phase = "PRE",
          instruction = "Before answering, silently break down constraints and edge cases so the answer is accurate, concise, and well-structured.",
          enabled = true,
          sortOrder = 0,
          createdAt = now
        )
      )
      pipelineStepDao.upsert(
        PipelineStepEntity(
          id = "pipe_actionable_end",
          name = "Next-Step Wrap-up",
          phase = "POST",
          instruction = "End your answer with a short 'Next step' suggestion when helpful.",
          enabled = false,
          sortOrder = 1,
          createdAt = now + 1
        )
      )
    }

    if (pageActionDao.count() == 0) {
      listOf(
        PageActionEntity("act_sum", "Summarize", "Quick bullets from selected text or webpage", "Summarize this concisely with key bullet points:\n\n{{text}}", true, 0, now),
        PageActionEntity("act_explain", "Explain Simply", "Break down jargon or technical text", "Explain this in plain, simple language:\n\n{{text}}", true, 1, now + 1),
        PageActionEntity("act_proofread", "Proofread", "Fix grammar, clarity, and tone", "Proofread and polish this text while keeping my voice:\n\n{{text}}", true, 2, now + 2),
        PageActionEntity("act_translate", "Translate to English", "Clear natural English translation", "Translate this into clear, natural English:\n\n{{text}}", true, 3, now + 3)
      ).forEach { pageActionDao.upsert(it) }
    }
  }

  // ---- Context Augmentation (Memory + Skills + Knowledge + Pipelines) ----

  suspend fun buildExtraSystemContext(userQuery: String, attachedSkills: List<SkillEntity>): String {
    val s = preferences.settings.value
    val sections = mutableListOf<String>()

    if (s.memoryEnabled) {
      val mems = memoryDao.getEnabled()
      if (mems.isNotEmpty()) {
        val memBlock = buildString {
          appendLine("User Memory (facts & preferences saved by the user):")
          mems.take(40).forEach { appendLine("- ${it.content}") }
        }.trim()
        sections.add(memBlock)
      }
    }

    val activeSkills = buildList {
      if (s.skillsAutoInjectEnabled) addAll(skillDao.getAlwaysActive())
      attachedSkills.filter { it.enabled }.forEach { sk ->
        if (none { it.id == sk.id }) add(sk)
      }
    }
    if (activeSkills.isNotEmpty()) {
      val skillBlock = activeSkills.joinToString("\n\n") { sk ->
        "Active Skill: ${sk.name} (/${sk.slug})\n${sk.instructions.trim()}"
      }
      sections.add(skillBlock)
    }

    if (s.knowledgeEnabled) {
      val docs = knowledgeDocDao.getEnabled()
      val snippet = KnowledgeRetriever.buildContextSnippet(docs, userQuery, maxChars = 4_000)
      if (snippet.isNotBlank()) {
        sections.add("Relevant Knowledge Base Context:\n$snippet")
      }
    }

    if (s.pipelinesEnabled) {
      val steps = pipelineStepDao.getEnabled()
      if (steps.isNotEmpty()) {
        val pre = steps.filter { it.phase == "PRE" }
        val post = steps.filter { it.phase == "POST" }
        val pipeBlock = buildString {
          appendLine("Active Response Pipeline:")
          pre.forEach { appendLine("- [Pre: ${it.name}] ${it.instruction}") }
          post.forEach { appendLine("- [Post: ${it.name}] ${it.instruction}") }
        }.trim()
        sections.add(pipeBlock)
      }
    }

    return sections.joinToString("\n\n")
  }

  // ---- Skills ----

  suspend fun saveSkill(
    existingId: String?,
    name: String,
    slug: String,
    description: String,
    instructions: String,
    examplePrompt: String,
    tags: String,
    alwaysActive: Boolean,
    enabled: Boolean,
    source: String
  ): SkillEntity {
    val now = System.currentTimeMillis()
    val safeName = SecurityGuard.sanitizeText(name.trim().ifEmpty { "Custom Skill" }, 60)
    val safeSlug = SlugHelper.toSlug(slug.trim().ifEmpty { safeName })
    val entity = SkillEntity(
      id = existingId ?: "skill_${UUID.randomUUID().toString().take(8)}",
      name = safeName,
      slug = safeSlug,
      description = SecurityGuard.sanitizeText(description.trim(), 240),
      instructions = SecurityGuard.sanitizeText(instructions.trim(), 16_000),
      examplePrompt = SecurityGuard.sanitizeText(examplePrompt.trim(), 1_000),
      tags = SecurityGuard.sanitizeText(tags.trim(), 120),
      alwaysActive = alwaysActive,
      enabled = enabled,
      source = source,
      createdAt = now,
      updatedAt = now
    )
    skillDao.upsert(entity)
    return entity
  }

  suspend fun importSkillsFromText(raw: String, source: String, fallbackName: String = "Imported Skill"): List<SkillEntity> {
    val parsed = SkillCodec.parse(raw, source, fallbackName)
    if (parsed.isNotEmpty()) skillDao.upsertAll(parsed)
    return parsed
  }

  suspend fun importSkillsFromUrl(url: String): Pair<List<SkillEntity>, String?> {
    val fetched = remoteFetcher.fetch(url)
    if (!fetched.ok) return emptyList<SkillEntity>() to (fetched.error ?: "Failed to fetch URL.")
    val fallback = url.substringAfterLast('/').substringBefore('?').removeSuffix(".md").removeSuffix(".json").ifBlank { "Imported Skill" }
    val parsed = SkillCodec.parse(fetched.text, "url", fallback)
    if (parsed.isEmpty()) return emptyList<SkillEntity>() to "No valid skill content found at that URL."
    skillDao.upsertAll(parsed)
    return parsed to null
  }

  suspend fun setSkillEnabled(id: String, enabled: Boolean) = skillDao.setEnabled(id, enabled)
  suspend fun deleteSkill(id: String) = skillDao.deleteById(id)

  // ---- Memory ----

  suspend fun saveMemory(existingId: String?, content: String, category: String, enabled: Boolean, source: String): MemoryEntity {
    val now = System.currentTimeMillis()
    val entity = MemoryEntity(
      id = existingId ?: "mem_${UUID.randomUUID().toString().take(8)}",
      content = SecurityGuard.sanitizeText(content.trim(), 1_000),
      category = SecurityGuard.sanitizeText(category.trim().ifEmpty { "fact" }, 24),
      enabled = enabled,
      source = source,
      createdAt = now,
      updatedAt = now
    )
    memoryDao.upsert(entity)
    return entity
  }

  suspend fun importMemoriesFromText(raw: String, source: String): List<MemoryEntity> {
    val parsed = MemoryCodec.parse(raw, source)
    if (parsed.isNotEmpty()) memoryDao.upsertAll(parsed)
    return parsed
  }

  suspend fun importMemoriesFromUrl(url: String): Pair<List<MemoryEntity>, String?> {
    val fetched = remoteFetcher.fetch(url)
    if (!fetched.ok) return emptyList<MemoryEntity>() to (fetched.error ?: "Failed to fetch URL.")
    val parsed = MemoryCodec.parse(fetched.text, "url")
    if (parsed.isEmpty()) return emptyList<MemoryEntity>() to "No memory items found at that URL."
    memoryDao.upsertAll(parsed)
    return parsed to null
  }

  suspend fun setMemoryEnabled(id: String, enabled: Boolean) = memoryDao.setEnabled(id, enabled)
  suspend fun deleteMemory(id: String) = memoryDao.deleteById(id)
  suspend fun clearMemories() = memoryDao.deleteAll()

  // ---- Knowledge ----

  suspend fun addKnowledgeDoc(title: String, content: String, source: String, sourceRef: String = ""): KnowledgeDocEntity {
    val safeContent = SecurityGuard.sanitizeText(content.trim(), 120_000)
    val doc = KnowledgeDocEntity(
      id = "doc_${UUID.randomUUID().toString().take(8)}",
      title = SecurityGuard.sanitizeText(title.trim().ifEmpty { "Untitled Document" }, 80),
      content = safeContent,
      source = source,
      sourceRef = SecurityGuard.sanitizeText(sourceRef, 200),
      enabled = true,
      charCount = safeContent.length,
      createdAt = System.currentTimeMillis()
    )
    knowledgeDocDao.upsert(doc)
    return doc
  }

  suspend fun importKnowledgeFromUrl(url: String): Pair<KnowledgeDocEntity?, String?> {
    val fetched = remoteFetcher.fetch(url)
    if (!fetched.ok) return null to (fetched.error ?: "Failed to fetch URL.")
    val title = url.substringAfterLast('/').substringBefore('?').ifBlank { url.removePrefix("https://").removePrefix("http://").take(40) }
    val doc = addKnowledgeDoc(title, fetched.text, "url", url)
    return doc to null
  }

  suspend fun setKnowledgeEnabled(id: String, enabled: Boolean) = knowledgeDocDao.setEnabled(id, enabled)
  suspend fun deleteKnowledge(id: String) = knowledgeDocDao.deleteById(id)

  // ---- Prompts ----

  suspend fun savePrompt(existingId: String?, title: String, category: String, description: String, content: String): PromptTemplateEntity {
    val now = System.currentTimeMillis()
    val entity = PromptTemplateEntity(
      id = existingId ?: "prm_${UUID.randomUUID().toString().take(8)}",
      title = SecurityGuard.sanitizeText(title.trim().ifEmpty { "Prompt Template" }, 60),
      category = SecurityGuard.sanitizeText(category.trim().ifEmpty { "General" }, 30),
      description = SecurityGuard.sanitizeText(description.trim(), 200),
      content = SecurityGuard.sanitizeText(content.trim(), 8_000),
      createdAt = now,
      updatedAt = now
    )
    promptTemplateDao.upsert(entity)
    return entity
  }

  suspend fun importPromptsFromText(raw: String): List<PromptTemplateEntity> {
    val parsed = PromptCodec.parse(raw)
    if (parsed.isNotEmpty()) promptTemplateDao.upsertAll(parsed)
    return parsed
  }

  suspend fun deletePrompt(id: String) = promptTemplateDao.deleteById(id)

  // ---- Pipelines ----

  suspend fun savePipelineStep(existingId: String?, name: String, phase: String, instruction: String, enabled: Boolean) {
    val entity = PipelineStepEntity(
      id = existingId ?: "pipe_${UUID.randomUUID().toString().take(8)}",
      name = SecurityGuard.sanitizeText(name.trim().ifEmpty { "Pipeline Step" }, 60),
      phase = if (phase.equals("POST", true)) "POST" else "PRE",
      instruction = SecurityGuard.sanitizeText(instruction.trim(), 2_000),
      enabled = enabled,
      sortOrder = 0,
      createdAt = System.currentTimeMillis()
    )
    pipelineStepDao.upsert(entity)
  }

  suspend fun setPipelineStepEnabled(id: String, enabled: Boolean) = pipelineStepDao.setEnabled(id, enabled)
  suspend fun deletePipelineStep(id: String) = pipelineStepDao.deleteById(id)

  // ---- Page Actions ----

  suspend fun savePageAction(existingId: String?, title: String, description: String, promptTemplate: String, enabled: Boolean) {
    val entity = PageActionEntity(
      id = existingId ?: "act_${UUID.randomUUID().toString().take(8)}",
      title = SecurityGuard.sanitizeText(title.trim().ifEmpty { "Quick Action" }, 40),
      description = SecurityGuard.sanitizeText(description.trim(), 120),
      promptTemplate = SecurityGuard.sanitizeText(promptTemplate.trim().ifEmpty { "{{text}}" }, 2_000),
      enabled = enabled,
      sortOrder = 0,
      createdAt = System.currentTimeMillis()
    )
    pageActionDao.upsert(entity)
  }

  suspend fun setPageActionEnabled(id: String, enabled: Boolean) = pageActionDao.setEnabled(id, enabled)
  suspend fun deletePageAction(id: String) = pageActionDao.deleteById(id)
  suspend fun fetchPageText(url: String): FetchTextResult = remoteFetcher.fetch(url, maxBytes = 120_000)

  // ---- WebMCP ----

  fun getMaskedWebMcpToken(serverId: String): String = apiKeyVault.maskedPreview("webmcp_$serverId")

  suspend fun testWebMcpServer(serverId: String?, url: String, tokenInput: String): McpTestResult {
    val token = tokenInput.trim().ifEmpty { if (serverId != null) apiKeyVault.getApiKey("webmcp_$serverId") else "" }
    return mcpClient.testAndDiscoverTools(url, token)
  }

  suspend fun saveWebMcpServer(
    existingId: String?,
    name: String,
    serverUrl: String,
    tokenInput: String?,
    enabled: Boolean,
    tools: List<McpToolInfo>,
    serverInfo: String
  ): WebMcpServerEntity {
    val urlCheck = SecurityGuard.validateEndpointUrl(serverUrl)
    require(urlCheck.isValid) { urlCheck.error ?: "Invalid WebMCP URL." }
    if (tokenInput != null) {
      val err = SecurityGuard.validateApiKey(tokenInput)
      require(err == null) { err.orEmpty() }
    }
    val id = existingId ?: "wmcp_${UUID.randomUUID().toString().take(8)}"
    val current = existingId?.let { webMcpServerDao.getById(it) }
    val entity = WebMcpServerEntity(
      id = id,
      name = SecurityGuard.sanitizeText(name.trim().ifEmpty { "WebMCP Endpoint" }, 60),
      serverUrl = urlCheck.normalizedUrl,
      enabled = enabled,
      cachedToolsJson = if (tools.isNotEmpty()) McpToolCodec.encode(tools) else (current?.cachedToolsJson ?: "[]"),
      serverInfo = SecurityGuard.sanitizeText(serverInfo, 60),
      lastCheckedAt = if (tools.isNotEmpty()) System.currentTimeMillis() else (current?.lastCheckedAt ?: 0L),
      createdAt = current?.createdAt ?: System.currentTimeMillis()
    )
    webMcpServerDao.upsert(entity)
    if (tokenInput != null) {
      if (tokenInput.isBlank()) apiKeyVault.deleteApiKey("webmcp_$id")
      else apiKeyVault.saveApiKey("webmcp_$id", tokenInput)
    }
    return entity
  }

  suspend fun setWebMcpEnabled(id: String, enabled: Boolean) = webMcpServerDao.setEnabled(id, enabled)
  suspend fun deleteWebMcpServer(id: String) {
    apiKeyVault.deleteApiKey("webmcp_$id")
    webMcpServerDao.deleteById(id)
  }

  // ---- Share / Export ----

  suspend fun exportConversationText(conversationId: String, format: String): String {
    val conv = conversationDao.getById(conversationId) ?: return ""
    val msgs = messageDao.getForConversation(conversationId)
    return when (format) {
      "md" -> WorkspaceExportBuilder.conversationToMarkdown(conv, msgs)
      "txt" -> WorkspaceExportBuilder.conversationToPlainText(conv, msgs)
      else -> WorkspaceExportBuilder.buildBackupJson(
        conversations = listOf(conv),
        messagesByConv = mapOf(conv.id to msgs),
        skills = emptyList(),
        memories = emptyList(),
        prompts = emptyList(),
        docs = emptyList(),
        pipelines = emptyList(),
        pageActions = emptyList()
      )
    }
  }

  suspend fun exportFullBackupJson(): String {
    val allConvs = mutableListOf<com.example.data.local.ConversationEntity>()
    val map = mutableMapOf<String, List<com.example.data.local.MessageEntity>>()
    conversationDao.getAllOnce().forEach { c ->
      allConvs.add(c)
      map[c.id] = messageDao.getForConversation(c.id)
    }
    return WorkspaceExportBuilder.buildBackupJson(
      conversations = allConvs,
      messagesByConv = map,
      skills = skillDao.getAll(),
      memories = memoryDao.getAll(),
      prompts = promptTemplateDao.getAll(),
      docs = knowledgeDocDao.getAll(),
      pipelines = pipelineStepDao.getAll(),
      pageActions = pageActionDao.getAll()
    )
  }

  suspend fun importFullBackupJson(raw: String): Result<String> {
    val parsed = WorkspaceExportBuilder.parseBackupJson(raw).getOrElse { err ->
      return Result.failure(IllegalArgumentException(err.message ?: "Invalid backup JSON."))
    }
    if (parsed.skills.isNotEmpty()) skillDao.upsertAll(parsed.skills)
    if (parsed.memories.isNotEmpty()) memoryDao.upsertAll(parsed.memories)
    if (parsed.prompts.isNotEmpty()) promptTemplateDao.upsertAll(parsed.prompts)
    parsed.docs.forEach { knowledgeDocDao.upsert(it) }
    parsed.pipelines.forEach { pipelineStepDao.upsert(it) }
    parsed.pageActions.forEach { pageActionDao.upsert(it) }
    parsed.conversations.forEach { (conv, msgs) ->
      conversationDao.upsert(conv)
      msgs.forEach { messageDao.upsert(it) }
    }
    val summary = buildList {
      if (parsed.conversations.isNotEmpty()) add("${parsed.conversations.size} chats")
      if (parsed.skills.isNotEmpty()) add("${parsed.skills.size} skills")
      if (parsed.memories.isNotEmpty()) add("${parsed.memories.size} memories")
      if (parsed.prompts.isNotEmpty()) add("${parsed.prompts.size} prompts")
      if (parsed.docs.isNotEmpty()) add("${parsed.docs.size} docs")
      if (parsed.pipelines.isNotEmpty()) add("${parsed.pipelines.size} pipeline steps")
      if (parsed.pageActions.isNotEmpty()) add("${parsed.pageActions.size} page actions")
    }
    return if (summary.isEmpty()) {
      Result.failure(IllegalArgumentException("Backup JSON contained no restorable items."))
    } else {
      Result.success("Restored ${summary.joinToString(", ")} locally.")
    }
  }

  // ---- Preferences passthrough ----
  fun updateOllamaKeepAlive(value: String) = preferences.updateOllamaKeepAlive(value)
  fun updateOllamaNumCtx(numCtx: Int) = preferences.updateOllamaNumCtx(numCtx)
  fun updateOllamaTopP(topP: Float) = preferences.updateOllamaTopP(topP)
  fun updateOllamaRepeatPenalty(penalty: Float) = preferences.updateOllamaRepeatPenalty(penalty)
  fun updateChromeAi(enabled: Boolean, bridgeUrl: String) = preferences.updateChromeAi(enabled, bridgeUrl)
  fun updateMemoryEnabled(enabled: Boolean) = preferences.updateMemoryEnabled(enabled)
  fun updateKnowledgeEnabled(enabled: Boolean) = preferences.updateKnowledgeEnabled(enabled)
  fun updatePipelinesEnabled(enabled: Boolean) = preferences.updatePipelinesEnabled(enabled)
  fun updateSkillsAutoInjectEnabled(enabled: Boolean) = preferences.updateSkillsAutoInjectEnabled(enabled)
  fun getAttachedSkillIds(): Set<String> = preferences.settings.value.attachedSkillIds
  fun updateAttachedSkillIds(ids: Set<String>) = preferences.updateAttachedSkillIds(ids)
}
