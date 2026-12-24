package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "skills")
data class SkillEntity(
  @PrimaryKey val id: String,
  val name: String,
  val slug: String,
  val description: String = "",
  val instructions: String,
  val examplePrompt: String = "",
  val tags: String = "",
  val alwaysActive: Boolean = false,
  val enabled: Boolean = true,
  val source: String = "manual", // manual | chat | file | url | clipboard
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "memories")
data class MemoryEntity(
  @PrimaryKey val id: String,
  val content: String,
  val category: String = "fact", // preference | profile | project | fact | imported
  val enabled: Boolean = true,
  val source: String = "manual", // manual | chat | file | url | clipboard
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "knowledge_docs")
data class KnowledgeDocEntity(
  @PrimaryKey val id: String,
  val title: String,
  val content: String,
  val source: String = "paste", // paste | file | url
  val sourceRef: String = "",
  val enabled: Boolean = true,
  val charCount: Int = 0,
  val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "prompt_templates")
data class PromptTemplateEntity(
  @PrimaryKey val id: String,
  val title: String,
  val category: String = "General",
  val description: String = "",
  val content: String,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "pipeline_steps")
data class PipelineStepEntity(
  @PrimaryKey val id: String,
  val name: String,
  val phase: String = "PRE", // PRE | POST
  val instruction: String,
  val enabled: Boolean = true,
  val sortOrder: Int = 0,
  val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "page_actions")
data class PageActionEntity(
  @PrimaryKey val id: String,
  val title: String,
  val description: String = "",
  val promptTemplate: String, // uses {{text}} placeholder
  val enabled: Boolean = true,
  val sortOrder: Int = 0,
  val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "web_mcp_servers")
data class WebMcpServerEntity(
  @PrimaryKey val id: String,
  val name: String,
  val serverUrl: String,
  val enabled: Boolean = true,
  val cachedToolsJson: String = "[]",
  val serverInfo: String = "",
  val lastCheckedAt: Long = 0L,
  val createdAt: Long = System.currentTimeMillis()
)
