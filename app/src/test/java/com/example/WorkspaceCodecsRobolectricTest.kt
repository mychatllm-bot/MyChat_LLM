package com.example

import com.example.data.local.KnowledgeDocEntity
import com.example.data.remote.KnowledgeRetriever
import com.example.data.remote.MemoryCodec
import com.example.data.remote.PromptCodec
import com.example.data.remote.SkillCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WorkspaceCodecsRobolectricTest {

  @Test
  fun parsesSkillMarkdownWithYamlFrontmatter() {
    val raw = """
      ---
      name: SQL Optimizer
      slug: sql-opt
      description: Tune SQL queries for indexes
      tags: sql, perf
      always_active: true
      ---

      Analyze the SQL query, point out full table scans, and propose index changes.
    """.trimIndent()

    val parsed = SkillCodec.parse(raw, "file")
    assertEquals(1, parsed.size)
    val s = parsed.first()
    assertEquals("SQL Optimizer", s.name)
    assertEquals("sql-opt", s.slug)
    assertEquals("Tune SQL queries for indexes", s.description)
    assertTrue(s.alwaysActive)
    assertTrue(s.instructions.contains("table scans"))

    val roundTrip = SkillCodec.toMarkdown(s)
    assertTrue(roundTrip.contains("name: SQL Optimizer"))
    assertTrue(roundTrip.contains("always_active: true"))
  }

  @Test
  fun parsesSkillJsonPackAndRoundTrips() {
    val json = """
      {
        "skills": [
          {
            "name": "Kotlin Mentor",
            "instructions": "Explain Kotlin coroutines clearly.",
            "tags": ["kotlin", "android"]
          }
        ]
      }
    """.trimIndent()

    val parsed = SkillCodec.parse(json, "url")
    assertEquals(1, parsed.size)
    assertEquals("kotlin-mentor", parsed.first().slug)
    assertEquals("kotlin, android", parsed.first().tags)

    val exported = SkillCodec.toJsonArray(parsed)
    val reparsed = SkillCodec.parse(exported, "file")
    assertEquals(1, reparsed.size)
    assertEquals("Kotlin Mentor", reparsed.first().name)
  }

  @Test
  fun parsesMemoryFromJsonBulletsAndLines() {
    val json = """{"memories":[{"content":"Prefers concise Kotlin answers","category":"preference"},{"text":"Uses Ollama on Tailscale"}]}"""
    val fromJson = MemoryCodec.parse(json, "file")
    assertEquals(2, fromJson.size)
    assertEquals("preference", fromJson[0].category)

    val bullets = """
      # Exported Notes
      - Lives in Seattle
      * Building Mychat LLM
      1. Likes dark teal themes
    """.trimIndent()
    val fromBullets = MemoryCodec.parse(bullets, "clipboard")
    assertEquals(3, fromBullets.size)
    assertEquals("Lives in Seattle", fromBullets[0].content)
    assertEquals("Building Mychat LLM", fromBullets[1].content)
    assertEquals("Likes dark teal themes", fromBullets[2].content)
  }

  @Test
  fun parsesPromptTemplateJson() {
    val raw = """[{"title":"Bug Triage","category":"Coding","content":"Find the root cause:\n{{input}}"}]"""
    val list = PromptCodec.parse(raw)
    assertEquals(1, list.size)
    assertEquals("Bug Triage", list.first().title)
    assertEquals("Coding", list.first().category)
    assertTrue(list.first().content.contains("{{input}}"))
  }

  @Test
  fun knowledgeRetrieverRanksMatchingPassageFirst() {
    val docs = listOf(
      KnowledgeDocEntity(
        id = "d1",
        title = "Recipes",
        content = "Sourdough bread needs flour, water, salt, and long cold fermentation.",
        charCount = 68
      ),
      KnowledgeDocEntity(
        id = "d2",
        title = "Server Notes",
        content = "Ollama runs on Tailscale IP 100.115.179.123 port 11434 with gemma3:1b loaded.",
        charCount = 75
      )
    )
    val snippet = KnowledgeRetriever.buildContextSnippet(docs, "what port does ollama run on?", maxChars = 500)
    assertTrue(snippet.startsWith("[Server Notes]"))
    assertTrue(snippet.contains("11434"))
  }

  @Test
  fun appPreferencesPersistSelectedModelAndAttachedSkillsLocally() {
    val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    val prefs = com.example.data.local.AppPreferences(context)
    prefs.updateLastSelection("prov_ollama", "gemma3:1b")
    prefs.updateAttachedSkillIds(setOf("skill_1", "skill_2"))

    val reloaded = com.example.data.local.AppPreferences(context).settings.value
    assertEquals("prov_ollama", reloaded.lastProviderId)
    assertEquals("gemma3:1b", reloaded.lastModelId)
    assertEquals(setOf("skill_1", "skill_2"), reloaded.attachedSkillIds)
  }

  @Test
  fun fullBackupRoundTripsAllWorkspaceTypes() {
    val conv = com.example.data.local.ConversationEntity("c1", "Test Chat", "p1", "gemma3:1b")
    val msg = com.example.data.local.MessageEntity("m1", "c1", "USER", "Hello local AI")
    val skill = com.example.data.remote.SkillCodec.parse("Explain clearly.", "manual", "Mentor").first()
    val mem = com.example.data.remote.MemoryCodec.parse("- Prefers Kotlin", "manual").first()
    val prompt = com.example.data.remote.PromptCodec.parse("Summarize: {{input}}").first()
    val doc = KnowledgeDocEntity("d1", "Notes", "Local doc text", "paste", charCount = 14)
    val pipe = com.example.data.local.PipelineStepEntity("p1", "Check", "POST", "Double-check facts", true)
    val action = com.example.data.local.PageActionEntity("a1", "TLDR", "Short", "TLDR: {{text}}", true)

    val json = com.example.data.remote.WorkspaceExportBuilder.buildBackupJson(
      conversations = listOf(conv),
      messagesByConv = mapOf("c1" to listOf(msg)),
      skills = listOf(skill),
      memories = listOf(mem),
      prompts = listOf(prompt),
      docs = listOf(doc),
      pipelines = listOf(pipe),
      pageActions = listOf(action)
    )
    val restored = com.example.data.remote.WorkspaceExportBuilder.parseBackupJson(json).getOrThrow()
    assertEquals(1, restored.conversations.size)
    assertEquals("Hello local AI", restored.conversations.first().second.first().content)
    assertEquals(1, restored.skills.size)
    assertEquals(1, restored.memories.size)
    assertEquals(1, restored.prompts.size)
    assertEquals(1, restored.docs.size)
    assertEquals(1, restored.pipelines.size)
    assertEquals(1, restored.pageActions.size)
  }

  @Test
  fun mcpHeaderCodec_roundTripsAndFiltersBlankRows() {
    val encoded = com.example.data.remote.McpHeaderCodec.encode(
      listOf(
        com.example.data.remote.McpHeaderEntry("X-Tenant-Id", "acme"),
        com.example.data.remote.McpHeaderEntry("  ", "ignored"),
        com.example.data.remote.McpHeaderEntry("X-Region", "us-west")
      )
    )
    val decoded = com.example.data.remote.McpHeaderCodec.decode(encoded)
    assertEquals(2, decoded.size)
    assertEquals("X-Tenant-Id", decoded[0].name)
    assertEquals("acme", decoded[0].value)
    assertEquals("X-Region", decoded[1].name)
    assertEquals("us-west", decoded[1].value)
  }

  @Test
  fun appPreferencesPersistMcpSafetySettings() {
    val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    val prefs = com.example.data.local.AppPreferences(context)
    assertTrue(prefs.settings.value.mcpHumanInTheLoop)
    assertTrue(prefs.settings.value.mcpSystemPrompt.contains("<instruction_boundary>"))

    prefs.updateMcpHumanInTheLoop(false)
    prefs.updateMcpSystemPrompt("Custom MCP boundary instructions")

    val reloaded = com.example.data.local.AppPreferences(context).settings.value
    assertEquals(false, reloaded.mcpHumanInTheLoop)
    assertEquals("Custom MCP boundary instructions", reloaded.mcpSystemPrompt)
  }
}
