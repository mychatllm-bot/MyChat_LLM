package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class ProtocolType {
  OLLAMA_NATIVE,
  OPENAI_COMPATIBLE
}

enum class MessageRole {
  USER,
  ASSISTANT,
  SYSTEM
}

enum class ThemeMode {
  SYSTEM,
  LIGHT,
  DARK
}

@Entity(tableName = "providers")
data class ProviderEntity(
  @PrimaryKey val id: String,
  val name: String,
  val presetId: String,
  val protocol: String, // ProtocolType.name
  val baseUrl: String,
  val defaultModel: String,
  val requiresApiKey: Boolean,
  val isDefault: Boolean = false,
  val cachedModels: String = "", // newline-separated last discovered model ids
  val lastTestedAt: Long = 0L,
  val createdAt: Long = System.currentTimeMillis()
) {
  val protocolType: ProtocolType
    get() = runCatching { ProtocolType.valueOf(protocol) }.getOrDefault(ProtocolType.OPENAI_COMPATIBLE)

  val modelList: List<String>
    get() = cachedModels.split("\n").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
}

@Entity(tableName = "mcp_servers")
data class McpServerEntity(
  @PrimaryKey val id: String,
  val name: String,
  val serverUrl: String,
  val enabled: Boolean = true,
  val cachedToolsJson: String = "[]", // JSON array of {name, description}
  val serverInfo: String = "",
  val lastCheckedAt: Long = 0L,
  val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "conversations")
data class ConversationEntity(
  @PrimaryKey val id: String,
  val title: String,
  val providerId: String,
  val modelId: String,
  val systemPrompt: String = "",
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
  tableName = "messages",
  foreignKeys = [
    ForeignKey(
      entity = ConversationEntity::class,
      parentColumns = ["id"],
      childColumns = ["conversationId"],
      onDelete = ForeignKey.CASCADE
    )
  ],
  indices = [Index("conversationId")]
)
data class MessageEntity(
  @PrimaryKey val id: String,
  val conversationId: String,
  val role: String, // MessageRole.name
  val content: String,
  val thinking: String = "",
  val modelId: String = "",
  val providerName: String = "",
  val durationMs: Long = 0L,
  val tokenCount: Int = 0,
  val isError: Boolean = false,
  val timestamp: Long = System.currentTimeMillis()
) {
  val roleType: MessageRole
    get() = runCatching { MessageRole.valueOf(role) }.getOrDefault(MessageRole.USER)
}
