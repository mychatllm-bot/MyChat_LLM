package com.example.data.remote

import android.content.Context
import android.net.Uri
import com.example.data.local.ConversationEntity
import com.example.data.local.KnowledgeDocEntity
import com.example.data.local.MemoryEntity
import com.example.data.local.MessageEntity
import com.example.data.local.PageActionEntity
import com.example.data.local.PipelineStepEntity
import com.example.data.local.PromptTemplateEntity
import com.example.data.local.SkillEntity
import com.example.data.security.SecurityGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

data class FetchTextResult(
  val ok: Boolean,
  val text: String = "",
  val error: String? = null
)

/**
 * Hardened remote text fetcher used to import Skills (e.g. SKILL.md), Memory exports,
 * Knowledge docs, Prompts, or Page Action URL content. Enforces HTTPS for public hosts,
 * disables redirects, and caps download size to 1 MiB.
 */
class RemoteTextFetcher {
  private val client = OkHttpClient.Builder()
    .connectTimeout(12, TimeUnit.SECONDS)
    .readTimeout(20, TimeUnit.SECONDS)
    .callTimeout(30, TimeUnit.SECONDS)
    .followRedirects(false)
    .followSslRedirects(false)
    .build()

  suspend fun fetch(rawUrl: String, maxBytes: Int = SecurityGuard.MAX_RESPONSE_BYTES): FetchTextResult =
    withContext(Dispatchers.IO) {
      val check = SecurityGuard.validateEndpointUrl(rawUrl)
      if (!check.isValid) {
        return@withContext FetchTextResult(false, error = check.error ?: "Invalid URL.")
      }
      val normalizedUrl = rewriteGitHubBlobToRaw(check.normalizedUrl)
      val request = Request.Builder()
        .url(normalizedUrl)
        .get()
        .header("Accept", "text/plain, text/markdown, application/json, text/html;q=0.7, */*;q=0.5")
        .header("X-Requested-With", "MychatLLM")
        .build()

      runCatching {
        client.newCall(request).execute().use { res ->
          if (res.code in 300..399) {
            return@withContext FetchTextResult(
              false,
              error = "URL redirected (HTTP ${res.code}). Use the direct raw HTTPS URL instead."
            )
          }
          if (!res.isSuccessful) {
            return@withContext FetchTextResult(false, error = "Server returned HTTP ${res.code}.")
          }
          val body = res.body ?: return@withContext FetchTextResult(false, error = "Empty response body.")
          val source = body.source()
          source.request(maxBytes.toLong() + 1L)
          val count = minOf(source.buffer.size, maxBytes.toLong()).toInt()
          val raw = source.buffer.snapshot(count).utf8()
          val contentType = res.header("Content-Type").orEmpty().lowercase()
          val cleaned = if (contentType.contains("html")) stripHtmlToText(raw) else raw
          FetchTextResult(true, text = SecurityGuard.sanitizeText(cleaned, maxBytes))
        }
      }.getOrElse { err ->
        FetchTextResult(false, error = SecurityGuard.redactSecrets(err.message ?: "Failed to fetch URL.", ""))
      }
    }

  private fun rewriteGitHubBlobToRaw(url: String): String {
    val regex = Regex("^https://github\\.com/([^/]+)/([^/]+)/blob/(.+)$")
    val match = regex.matchEntire(url) ?: return url
    return "https://raw.githubusercontent.com/${match.groupValues[1]}/${match.groupValues[2]}/${match.groupValues[3]}"
  }

  private fun stripHtmlToText(html: String): String {
    return html
      .replace(Regex("(?is)<(script|style|noscript).*?>.*?</\\1>"), " ")
      .replace(Regex("(?i)<br\\s*/?>|</p>|</div>|</li>|</h[1-6]>"), "\n")
      .replace(Regex("<[^>]+>"), " ")
      .replace("&nbsp;", " ")
      .replace("&amp;", "&")
      .replace("&lt;", "<")
      .replace("&gt;", ">")
      .replace("&quot;", "\"")
      .replace(Regex("[ \\t]+"), " ")
      .replace(Regex("\\n{3,}"), "\n\n")
      .trim()
  }
}

object UriTextReader {
  fun read(context: Context, uri: Uri, maxChars: Int = 512_000): Result<String> = runCatching {
    context.contentResolver.openInputStream(uri)?.use { stream ->
      val buf = ByteArray(minOf(maxChars, 1_048_576))
      val sb = StringBuilder()
      var total = 0
      while (total < maxChars) {
        val read = stream.read(buf, 0, minOf(buf.size, maxChars - total))
        if (read <= 0) break
        sb.append(String(buf, 0, read, Charsets.UTF_8))
        total += read
      }
      SecurityGuard.sanitizeText(sb.toString(), maxChars)
    } ?: error("Unable to open the selected file.")
  }
}

object SlugHelper {
  fun toSlug(raw: String): String {
    return raw.lowercase()
      .replace(Regex("[^a-z0-9\\s-]"), "")
      .trim()
      .replace(Regex("\\s+"), "-")
      .replace(Regex("-+"), "-")
      .take(36)
      .ifEmpty { "skill" }
  }
}

object SkillCodec {
  /**
   * Parses imported skill content from:
   * - JSON object or array (or wrapper `{ "skills": [...] }`)
   * - SKILL.md with YAML frontmatter (`--- ... ---`)
   * - Plain Markdown / text instructions
   */
  fun parse(raw: String, source: String, fallbackName: String = "Imported Skill"): List<SkillEntity> {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return emptyList()
    val now = System.currentTimeMillis()

    // 1. Try JSON array / object
    if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
      val parsedJson = runCatching {
        val items = mutableListOf<JSONObject>()
        if (trimmed.startsWith("[")) {
          val arr = JSONArray(trimmed)
          for (i in 0 until arr.length()) arr.optJSONObject(i)?.let(items::add)
        } else {
          val obj = JSONObject(trimmed)
          val nested = obj.optJSONArray("skills")
          if (nested != null) {
            for (i in 0 until nested.length()) nested.optJSONObject(i)?.let(items::add)
          } else {
            items.add(obj)
          }
        }
        items.mapNotNull { obj ->
          val instr = obj.optString("instructions", "")
            .ifBlank { obj.optString("prompt", "") }
            .ifBlank { obj.optString("content", "") }
            .ifBlank { obj.optString("systemPrompt", "") }
            .trim()
          if (instr.isEmpty()) return@mapNotNull null
          val name = obj.optString("name", "")
            .ifBlank { obj.optString("title", fallbackName) }
            .trim()
            .take(60)
          val slug = obj.optString("slug", "").trim().ifEmpty { SlugHelper.toSlug(name) }
          val tagsVal = when (val t = obj.opt("tags")) {
            is JSONArray -> (0 until t.length()).mapNotNull { t.optString(it).takeIf(String::isNotBlank) }.joinToString(", ")
            is String -> t
            else -> ""
          }
          SkillEntity(
            id = "skill_${UUID.randomUUID().toString().take(8)}",
            name = name,
            slug = SlugHelper.toSlug(slug),
            description = obj.optString("description", "").trim().take(240),
            instructions = SecurityGuard.sanitizeText(instr, 16_000),
            examplePrompt = obj.optString("examplePrompt", "").trim().take(1_000),
            tags = tagsVal.take(120),
            alwaysActive = obj.optBoolean("alwaysActive", false),
            enabled = obj.optBoolean("enabled", true),
            source = source,
            createdAt = now,
            updatedAt = now
          )
        }
      }.getOrNull()
      if (!parsedJson.isNullOrEmpty()) return parsedJson
    }

    // 2. Try SKILL.md YAML frontmatter
    val fmRegex = Regex("^---\\s*\\n([\\s\\S]*?)\\n---\\s*\\n([\\s\\S]*)$")
    val fmMatch = fmRegex.matchEntire(trimmed)
    if (fmMatch != null) {
      val meta = fmMatch.groupValues[1]
      val body = fmMatch.groupValues[2].trim()
      val kv = mutableMapOf<String, String>()
      meta.lines().forEach { line ->
        val idx = line.indexOf(':')
        if (idx > 0) {
          val k = line.substring(0, idx).trim().lowercase()
          val v = line.substring(idx + 1).trim().trim('"', '\'')
          kv[k] = v
        }
      }
      val name = kv["name"] ?: kv["title"] ?: fallbackName
      val desc = kv["description"].orEmpty()
      val slug = SlugHelper.toSlug(kv["slug"] ?: name)
      val tags = kv["tags"].orEmpty().trim('[', ']')
      if (body.isNotEmpty()) {
        return listOf(
          SkillEntity(
            id = "skill_${UUID.randomUUID().toString().take(8)}",
            name = name.take(60),
            slug = slug,
            description = desc.take(240),
            instructions = SecurityGuard.sanitizeText(body, 16_000),
            tags = tags.take(120),
            alwaysActive = kv["always_active"].equals("true", true) || kv["alwaysactive"].equals("true", true),
            enabled = true,
            source = source,
            createdAt = now,
            updatedAt = now
          )
        )
      }
    }

    // 3. Fallback: plain Markdown heading + body
    val firstLine = trimmed.lines().firstOrNull { it.isNotBlank() }.orEmpty()
    val inferredName = if (firstLine.startsWith("#")) {
      firstLine.trimStart('#', ' ').take(60).ifEmpty { fallbackName }
    } else {
      fallbackName
    }
    return listOf(
      SkillEntity(
        id = "skill_${UUID.randomUUID().toString().take(8)}",
        name = inferredName,
        slug = SlugHelper.toSlug(inferredName),
        description = "Imported from $source",
        instructions = SecurityGuard.sanitizeText(trimmed, 16_000),
        enabled = true,
        source = source,
        createdAt = now,
        updatedAt = now
      )
    )
  }

  fun toMarkdown(skill: SkillEntity): String = buildString {
    appendLine("---")
    appendLine("name: ${skill.name}")
    appendLine("slug: ${skill.slug}")
    if (skill.description.isNotBlank()) appendLine("description: ${skill.description}")
    if (skill.tags.isNotBlank()) appendLine("tags: ${skill.tags}")
    appendLine("always_active: ${skill.alwaysActive}")
    appendLine("---")
    appendLine()
    append(skill.instructions.trim())
  }

  fun toJsonArray(skills: List<SkillEntity>): String {
    val arr = JSONArray()
    skills.forEach { s ->
      arr.put(
        JSONObject()
          .put("name", s.name)
          .put("slug", s.slug)
          .put("description", s.description)
          .put("instructions", s.instructions)
          .put("examplePrompt", s.examplePrompt)
          .put("tags", s.tags)
          .put("alwaysActive", s.alwaysActive)
          .put("enabled", s.enabled)
      )
    }
    return arr.toString(2)
  }
}

object MemoryCodec {
  fun parse(raw: String, source: String): List<MemoryEntity> {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return emptyList()
    val now = System.currentTimeMillis()

    if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
      val jsonItems = runCatching {
        val out = mutableListOf<MemoryEntity>()
        fun addAny(item: Any?) {
          when (item) {
            is String -> {
              val clean = item.trim()
              if (clean.isNotEmpty()) {
                out.add(MemoryEntity("mem_${UUID.randomUUID().toString().take(8)}", clean.take(1_000), "imported", true, source, now, now))
              }
            }
            is JSONObject -> {
              val text = item.optString("content", "")
                .ifBlank { item.optString("text", "") }
                .ifBlank { item.optString("memory", "") }
                .ifBlank { item.optString("fact", "") }
                .ifBlank { item.optString("value", "") }
                .trim()
              if (text.isNotEmpty()) {
                val cat = item.optString("category", "imported").ifBlank { "imported" }.take(24)
                out.add(MemoryEntity("mem_${UUID.randomUUID().toString().take(8)}", text.take(1_000), cat, item.optBoolean("enabled", true), source, now, now))
              }
            }
          }
        }
        if (trimmed.startsWith("[")) {
          val arr = JSONArray(trimmed)
          for (i in 0 until arr.length()) addAny(arr.opt(i))
        } else {
          val obj = JSONObject(trimmed)
          val nested = obj.optJSONArray("memories") ?: obj.optJSONArray("items") ?: obj.optJSONArray("facts")
          if (nested != null) {
            for (i in 0 until nested.length()) addAny(nested.opt(i))
          } else {
            addAny(obj)
          }
        }
        out
      }.getOrNull()
      if (!jsonItems.isNullOrEmpty()) return jsonItems
    }

    // Markdown bullets or plain lines
    return trimmed.lines()
      .map { it.trim() }
      .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("---") }
      .map { line -> line.replace(Regex("^([-*•]|\\d+[.)])\\s+"), "").trim() }
      .filter { it.length >= 2 }
      .distinct()
      .take(200)
      .map { text ->
        MemoryEntity(
          id = "mem_${UUID.randomUUID().toString().take(8)}",
          content = SecurityGuard.sanitizeText(text, 1_000),
          category = "imported",
          enabled = true,
          source = source,
          createdAt = now,
          updatedAt = now
        )
      }
  }

  fun toJsonArray(memories: List<MemoryEntity>): String {
    val arr = JSONArray()
    memories.forEach { m ->
      arr.put(
        JSONObject()
          .put("content", m.content)
          .put("category", m.category)
          .put("enabled", m.enabled)
      )
    }
    return arr.toString(2)
  }

  fun toMarkdown(memories: List<MemoryEntity>): String = buildString {
    appendLine("# Mychat LLM Memory")
    appendLine()
    memories.forEach { m ->
      appendLine("- [${m.category}] ${m.content}")
    }
  }
}

object PromptCodec {
  fun parse(raw: String): List<PromptTemplateEntity> {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return emptyList()
    val now = System.currentTimeMillis()
    if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
      val parsed = runCatching {
        val out = mutableListOf<PromptTemplateEntity>()
        val items = mutableListOf<JSONObject>()
        if (trimmed.startsWith("[")) {
          val arr = JSONArray(trimmed)
          for (i in 0 until arr.length()) arr.optJSONObject(i)?.let(items::add)
        } else {
          val obj = JSONObject(trimmed)
          val nested = obj.optJSONArray("prompts")
          if (nested != null) {
            for (i in 0 until nested.length()) nested.optJSONObject(i)?.let(items::add)
          } else {
            items.add(obj)
          }
        }
        items.forEach { obj ->
          val content = obj.optString("content", "").ifBlank { obj.optString("prompt", "") }.trim()
          if (content.isNotEmpty()) {
            val title = obj.optString("title", "").ifBlank { obj.optString("name", "Imported Prompt") }.trim().take(60)
            out.add(
              PromptTemplateEntity(
                id = "prm_${UUID.randomUUID().toString().take(8)}",
                title = title,
                category = obj.optString("category", "General").ifBlank { "General" }.take(30),
                description = obj.optString("description", "").take(200),
                content = SecurityGuard.sanitizeText(content, 8_000),
                createdAt = now,
                updatedAt = now
              )
            )
          }
        }
        out
      }.getOrNull()
      if (!parsed.isNullOrEmpty()) return parsed
    }
    val title = trimmed.lines().firstOrNull { it.isNotBlank() }?.trimStart('#', ' ')?.take(50) ?: "Imported Prompt"
    return listOf(
      PromptTemplateEntity(
        id = "prm_${UUID.randomUUID().toString().take(8)}",
        title = title,
        category = "General",
        content = SecurityGuard.sanitizeText(trimmed, 8_000),
        createdAt = now,
        updatedAt = now
      )
    )
  }

  fun toJsonArray(prompts: List<PromptTemplateEntity>): String {
    val arr = JSONArray()
    prompts.forEach { p ->
      arr.put(
        JSONObject()
          .put("title", p.title)
          .put("category", p.category)
          .put("description", p.description)
          .put("content", p.content)
      )
    }
    return arr.toString(2)
  }
}

/**
 * Lightweight local RAG-lite retriever: splits enabled knowledge docs into chunks and
 * selects the highest keyword-overlap passages fitting within a strict character budget.
 */
object KnowledgeRetriever {
  private val stopWords = setOf(
    "the", "and", "for", "with", "that", "this", "from", "are", "was", "were",
    "have", "has", "had", "not", "but", "you", "your", "can", "will", "what",
    "when", "where", "how", "why", "into", "about", "there", "their", "then"
  )

  fun buildContextSnippet(docs: List<KnowledgeDocEntity>, query: String, maxChars: Int = 4_000): String {
    if (docs.isEmpty()) return ""
    val queryTokens = tokenize(query)
    data class ScoredChunk(val docTitle: String, val text: String, val score: Int)
    val chunks = mutableListOf<ScoredChunk>()
    docs.forEach { doc ->
      doc.content.split(Regex("\\n{2,}"))
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .flatMap { para -> if (para.length <= 700) listOf(para) else para.chunked(650) }
        .forEach { chunk ->
          val tokens = tokenize(chunk)
          val score = if (queryTokens.isEmpty()) 1 else tokens.count { it in queryTokens }
          chunks.add(ScoredChunk(doc.title, chunk, score))
        }
    }
    val ranked = chunks.sortedByDescending { it.score }
    val sb = StringBuilder()
    ranked.forEach { item ->
      if (item.score <= 0 && sb.isNotEmpty()) return@forEach
      val block = "[${item.docTitle}]\n${item.text}\n\n"
      if (sb.length + block.length <= maxChars) {
        sb.append(block)
      }
    }
    return sb.toString().trim()
  }

  private fun tokenize(text: String): Set<String> =
    text.lowercase()
      .split(Regex("[^a-z0-9]+"))
      .filter { it.length >= 3 && it !in stopWords }
      .toSet()
}

object WorkspaceExportBuilder {
  fun conversationToMarkdown(conversation: ConversationEntity, messages: List<MessageEntity>): String = buildString {
    appendLine("# ${conversation.title}")
    appendLine("_Model: ${conversation.modelId.ifBlank { "default" }}_")
    appendLine()
    messages.forEach { m ->
      val heading = if (m.role.equals("USER", true)) "## You" else "## Assistant (${m.modelId.ifBlank { m.providerName }})"
      appendLine(heading)
      appendLine()
      appendLine(m.content)
      appendLine()
    }
  }

  fun conversationToPlainText(conversation: ConversationEntity, messages: List<MessageEntity>): String = buildString {
    appendLine(conversation.title)
    appendLine("=".repeat(minOf(conversation.title.length, 40)))
    appendLine()
    messages.forEach { m ->
      appendLine(if (m.role.equals("USER", true)) "You:" else "Assistant:")
      appendLine(m.content)
      appendLine()
    }
  }

  fun buildBackupJson(
    conversations: List<ConversationEntity>,
    messagesByConv: Map<String, List<MessageEntity>>,
    skills: List<SkillEntity>,
    memories: List<MemoryEntity>,
    prompts: List<PromptTemplateEntity>,
    docs: List<KnowledgeDocEntity>,
    pipelines: List<PipelineStepEntity>,
    pageActions: List<PageActionEntity>
  ): String {
    val root = JSONObject()
      .put("app", "Mychat LLM")
      .put("version", 4)
      .put("exportedAt", System.currentTimeMillis())
      .put("note", "API keys and MCP bearer tokens are intentionally excluded for security.")

    root.put("skills", JSONArray(SkillCodec.toJsonArray(skills)))
    root.put("memories", JSONArray(MemoryCodec.toJsonArray(memories)))
    root.put("prompts", JSONArray(PromptCodec.toJsonArray(prompts)))

    val docsArr = JSONArray()
    docs.forEach { d ->
      docsArr.put(JSONObject().put("title", d.title).put("content", d.content).put("source", d.source).put("enabled", d.enabled))
    }
    root.put("knowledge", docsArr)

    val pipeArr = JSONArray()
    pipelines.forEach { p ->
      pipeArr.put(JSONObject().put("name", p.name).put("phase", p.phase).put("instruction", p.instruction).put("enabled", p.enabled))
    }
    root.put("pipelines", pipeArr)

    val actionArr = JSONArray()
    pageActions.forEach { a ->
      actionArr.put(JSONObject().put("title", a.title).put("description", a.description).put("promptTemplate", a.promptTemplate).put("enabled", a.enabled))
    }
    root.put("pageActions", actionArr)

    val convArr = JSONArray()
    conversations.forEach { c ->
      val msgsArr = JSONArray()
      messagesByConv[c.id].orEmpty().forEach { m ->
        msgsArr.put(
          JSONObject()
            .put("role", m.role)
            .put("content", m.content)
            .put("modelId", m.modelId)
            .put("providerName", m.providerName)
            .put("timestamp", m.timestamp)
        )
      }
      convArr.put(
        JSONObject()
          .put("title", c.title)
          .put("modelId", c.modelId)
          .put("messages", msgsArr)
      )
    }
    root.put("conversations", convArr)
    return root.toString(2)
  }

  data class ParsedWorkspaceBackup(
    val skills: List<SkillEntity>,
    val memories: List<MemoryEntity>,
    val prompts: List<PromptTemplateEntity>,
    val docs: List<KnowledgeDocEntity>,
    val pipelines: List<PipelineStepEntity>,
    val pageActions: List<PageActionEntity>,
    val conversations: List<Pair<ConversationEntity, List<MessageEntity>>>
  )

  fun parseBackupJson(raw: String): Result<ParsedWorkspaceBackup> = runCatching {
    val root = JSONObject(raw.trim())
    val now = System.currentTimeMillis()

    val skills = root.optJSONArray("skills")?.let { SkillCodec.parse(it.toString(), "file") }.orEmpty()
    val memories = root.optJSONArray("memories")?.let { MemoryCodec.parse(it.toString(), "file") }.orEmpty()
    val prompts = root.optJSONArray("prompts")?.let { PromptCodec.parse(it.toString()) }.orEmpty()

    val docs = mutableListOf<KnowledgeDocEntity>()
    root.optJSONArray("knowledge")?.let { arr ->
      for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        val content = SecurityGuard.sanitizeText(o.optString("content", "").trim(), 120_000)
        if (content.isNotEmpty()) {
          docs.add(
            KnowledgeDocEntity(
              id = "doc_${UUID.randomUUID().toString().take(8)}",
              title = SecurityGuard.sanitizeText(o.optString("title", "Restored Doc").ifBlank { "Restored Doc" }, 80),
              content = content,
              source = o.optString("source", "file").ifBlank { "file" }.take(16),
              enabled = o.optBoolean("enabled", true),
              charCount = content.length,
              createdAt = now
            )
          )
        }
      }
    }

    val pipelines = mutableListOf<PipelineStepEntity>()
    root.optJSONArray("pipelines")?.let { arr ->
      for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        val instruction = SecurityGuard.sanitizeText(o.optString("instruction", "").trim(), 2_000)
        if (instruction.isNotEmpty()) {
          pipelines.add(
            PipelineStepEntity(
              id = "pipe_${UUID.randomUUID().toString().take(8)}",
              name = SecurityGuard.sanitizeText(o.optString("name", "Pipeline Step").ifBlank { "Pipeline Step" }, 60),
              phase = if (o.optString("phase", "PRE").equals("POST", true)) "POST" else "PRE",
              instruction = instruction,
              enabled = o.optBoolean("enabled", true),
              sortOrder = i,
              createdAt = now
            )
          )
        }
      }
    }

    val actions = mutableListOf<PageActionEntity>()
    root.optJSONArray("pageActions")?.let { arr ->
      for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        val template = SecurityGuard.sanitizeText(o.optString("promptTemplate", "").trim(), 2_000)
        if (template.isNotEmpty()) {
          actions.add(
            PageActionEntity(
              id = "act_${UUID.randomUUID().toString().take(8)}",
              title = SecurityGuard.sanitizeText(o.optString("title", "Quick Action").ifBlank { "Quick Action" }, 40),
              description = SecurityGuard.sanitizeText(o.optString("description", ""), 120),
              promptTemplate = template,
              enabled = o.optBoolean("enabled", true),
              sortOrder = i,
              createdAt = now
            )
          )
        }
      }
    }

    val conversations = mutableListOf<Pair<ConversationEntity, List<MessageEntity>>>()
    root.optJSONArray("conversations")?.let { arr ->
      for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        val convId = "chat_${UUID.randomUUID()}"
        val conv = ConversationEntity(
          id = convId,
          title = SecurityGuard.sanitizeText(o.optString("title", "Restored chat").ifBlank { "Restored chat" }, SecurityGuard.MAX_TITLE_LENGTH),
          providerId = "",
          modelId = SecurityGuard.sanitizeModelId(o.optString("modelId", "")),
          createdAt = now,
          updatedAt = now
        )
        val msgs = mutableListOf<MessageEntity>()
        o.optJSONArray("messages")?.let { mArr ->
          for (j in 0 until mArr.length()) {
            val m = mArr.optJSONObject(j) ?: continue
            val content = SecurityGuard.sanitizeText(m.optString("content", ""), SecurityGuard.MAX_PROMPT_LENGTH)
            if (content.isNotBlank()) {
              val role = when (m.optString("role", "USER").uppercase()) {
                "ASSISTANT" -> "ASSISTANT"
                "SYSTEM" -> "SYSTEM"
                else -> "USER"
              }
              msgs.add(
                MessageEntity(
                  id = "msg_${UUID.randomUUID()}",
                  conversationId = convId,
                  role = role,
                  content = content,
                  modelId = SecurityGuard.sanitizeModelId(m.optString("modelId", "")),
                  providerName = SecurityGuard.sanitizeText(m.optString("providerName", ""), 48),
                  timestamp = m.optLong("timestamp", now + j)
                )
              )
            }
          }
        }
        if (msgs.isNotEmpty()) {
          conversations.add(conv to msgs)
        }
      }
    }

    ParsedWorkspaceBackup(skills, memories, prompts, docs, pipelines, actions, conversations)
  }
}
