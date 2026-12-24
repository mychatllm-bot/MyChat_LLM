package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProviderDao {
  @Query("SELECT * FROM providers ORDER BY isDefault DESC, createdAt ASC")
  fun observeAll(): Flow<List<ProviderEntity>>

  @Query("SELECT * FROM providers ORDER BY isDefault DESC, createdAt ASC")
  suspend fun getAll(): List<ProviderEntity>

  @Query("SELECT * FROM providers WHERE id = :id LIMIT 1")
  suspend fun getById(id: String): ProviderEntity?

  @Query("SELECT COUNT(*) FROM providers")
  suspend fun count(): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(provider: ProviderEntity)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertAllIgnore(providers: List<ProviderEntity>)

  @Query("UPDATE providers SET isDefault = 0")
  suspend fun clearDefaults()

  @Query("UPDATE providers SET isDefault = 1 WHERE id = :id")
  suspend fun markDefault(id: String)

  @Transaction
  suspend fun setDefaultProvider(id: String) {
    clearDefaults()
    markDefault(id)
  }

  @Query("UPDATE providers SET cachedModels = :models, lastTestedAt = :testedAt WHERE id = :id")
  suspend fun updateCachedModels(id: String, models: String, testedAt: Long)

  @Query("DELETE FROM providers WHERE id = :id")
  suspend fun deleteById(id: String)
}

@Dao
interface McpServerDao {
  @Query("SELECT * FROM mcp_servers ORDER BY createdAt ASC")
  fun observeAll(): Flow<List<McpServerEntity>>

  @Query("SELECT * FROM mcp_servers WHERE id = :id LIMIT 1")
  suspend fun getById(id: String): McpServerEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(server: McpServerEntity)

  @Query("UPDATE mcp_servers SET enabled = :enabled WHERE id = :id")
  suspend fun setEnabled(id: String, enabled: Boolean)

  @Query("DELETE FROM mcp_servers WHERE id = :id")
  suspend fun deleteById(id: String)
}

@Dao
interface ConversationDao {
  @Query("SELECT * FROM conversations ORDER BY updatedAt DESC")
  fun observeAll(): Flow<List<ConversationEntity>>

  @Query("SELECT * FROM conversations ORDER BY updatedAt DESC")
  suspend fun getAllOnce(): List<ConversationEntity>

  @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
  suspend fun getById(id: String): ConversationEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(conversation: ConversationEntity)

  @Update
  suspend fun update(conversation: ConversationEntity)

  @Query("UPDATE conversations SET title = :title WHERE id = :id")
  suspend fun updateTitle(id: String, title: String)

  @Query("UPDATE conversations SET providerId = :providerId, modelId = :modelId WHERE id = :id")
  suspend fun updateModel(id: String, providerId: String, modelId: String)

  @Query("UPDATE conversations SET updatedAt = :updatedAt WHERE id = :id")
  suspend fun touch(id: String, updatedAt: Long)

  @Query("DELETE FROM conversations WHERE id = :id")
  suspend fun deleteById(id: String)

  @Query("DELETE FROM conversations")
  suspend fun deleteAll()
}

@Dao
interface MessageDao {
  @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY timestamp ASC")
  fun observeForConversation(conversationId: String): Flow<List<MessageEntity>>

  @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY timestamp ASC")
  suspend fun getForConversation(conversationId: String): List<MessageEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(message: MessageEntity)

  @Query("DELETE FROM messages WHERE id = :id")
  suspend fun deleteById(id: String)

  @Query("DELETE FROM messages WHERE conversationId = :conversationId AND timestamp >= :fromTimestamp")
  suspend fun deleteFromTimestamp(conversationId: String, fromTimestamp: Long)
}
