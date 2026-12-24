package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SkillDao {
  @Query("SELECT * FROM skills ORDER BY alwaysActive DESC, updatedAt DESC")
  fun observeAll(): Flow<List<SkillEntity>>

  @Query("SELECT * FROM skills ORDER BY alwaysActive DESC, updatedAt DESC")
  suspend fun getAll(): List<SkillEntity>

  @Query("SELECT * FROM skills WHERE enabled = 1 AND alwaysActive = 1")
  suspend fun getAlwaysActive(): List<SkillEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(skill: SkillEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(skills: List<SkillEntity>)

  @Query("UPDATE skills SET enabled = :enabled, updatedAt = :now WHERE id = :id")
  suspend fun setEnabled(id: String, enabled: Boolean, now: Long = System.currentTimeMillis())

  @Query("DELETE FROM skills WHERE id = :id")
  suspend fun deleteById(id: String)

  @Query("SELECT COUNT(*) FROM skills")
  suspend fun count(): Int
}

@Dao
interface MemoryDao {
  @Query("SELECT * FROM memories ORDER BY updatedAt DESC")
  fun observeAll(): Flow<List<MemoryEntity>>

  @Query("SELECT * FROM memories ORDER BY updatedAt DESC")
  suspend fun getAll(): List<MemoryEntity>

  @Query("SELECT * FROM memories WHERE enabled = 1 ORDER BY updatedAt DESC")
  suspend fun getEnabled(): List<MemoryEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(memory: MemoryEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(memories: List<MemoryEntity>)

  @Query("UPDATE memories SET enabled = :enabled, updatedAt = :now WHERE id = :id")
  suspend fun setEnabled(id: String, enabled: Boolean, now: Long = System.currentTimeMillis())

  @Query("DELETE FROM memories WHERE id = :id")
  suspend fun deleteById(id: String)

  @Query("DELETE FROM memories")
  suspend fun deleteAll()
}

@Dao
interface KnowledgeDocDao {
  @Query("SELECT * FROM knowledge_docs ORDER BY createdAt DESC")
  fun observeAll(): Flow<List<KnowledgeDocEntity>>

  @Query("SELECT * FROM knowledge_docs ORDER BY createdAt DESC")
  suspend fun getAll(): List<KnowledgeDocEntity>

  @Query("SELECT * FROM knowledge_docs WHERE enabled = 1 ORDER BY createdAt DESC")
  suspend fun getEnabled(): List<KnowledgeDocEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(doc: KnowledgeDocEntity)

  @Query("UPDATE knowledge_docs SET enabled = :enabled WHERE id = :id")
  suspend fun setEnabled(id: String, enabled: Boolean)

  @Query("DELETE FROM knowledge_docs WHERE id = :id")
  suspend fun deleteById(id: String)
}

@Dao
interface PromptTemplateDao {
  @Query("SELECT * FROM prompt_templates ORDER BY updatedAt DESC")
  fun observeAll(): Flow<List<PromptTemplateEntity>>

  @Query("SELECT * FROM prompt_templates ORDER BY updatedAt DESC")
  suspend fun getAll(): List<PromptTemplateEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(prompt: PromptTemplateEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(prompts: List<PromptTemplateEntity>)

  @Query("DELETE FROM prompt_templates WHERE id = :id")
  suspend fun deleteById(id: String)

  @Query("SELECT COUNT(*) FROM prompt_templates")
  suspend fun count(): Int
}

@Dao
interface PipelineStepDao {
  @Query("SELECT * FROM pipeline_steps ORDER BY phase ASC, sortOrder ASC, createdAt ASC")
  fun observeAll(): Flow<List<PipelineStepEntity>>

  @Query("SELECT * FROM pipeline_steps ORDER BY phase ASC, sortOrder ASC, createdAt ASC")
  suspend fun getAll(): List<PipelineStepEntity>

  @Query("SELECT * FROM pipeline_steps WHERE enabled = 1 ORDER BY phase ASC, sortOrder ASC, createdAt ASC")
  suspend fun getEnabled(): List<PipelineStepEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(step: PipelineStepEntity)

  @Query("UPDATE pipeline_steps SET enabled = :enabled WHERE id = :id")
  suspend fun setEnabled(id: String, enabled: Boolean)

  @Query("DELETE FROM pipeline_steps WHERE id = :id")
  suspend fun deleteById(id: String)

  @Query("SELECT COUNT(*) FROM pipeline_steps")
  suspend fun count(): Int
}

@Dao
interface PageActionDao {
  @Query("SELECT * FROM page_actions ORDER BY sortOrder ASC, createdAt ASC")
  fun observeAll(): Flow<List<PageActionEntity>>

  @Query("SELECT * FROM page_actions ORDER BY sortOrder ASC, createdAt ASC")
  suspend fun getAll(): List<PageActionEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(action: PageActionEntity)

  @Query("UPDATE page_actions SET enabled = :enabled WHERE id = :id")
  suspend fun setEnabled(id: String, enabled: Boolean)

  @Query("DELETE FROM page_actions WHERE id = :id")
  suspend fun deleteById(id: String)

  @Query("SELECT COUNT(*) FROM page_actions")
  suspend fun count(): Int
}

@Dao
interface WebMcpServerDao {
  @Query("SELECT * FROM web_mcp_servers ORDER BY createdAt ASC")
  fun observeAll(): Flow<List<WebMcpServerEntity>>

  @Query("SELECT * FROM web_mcp_servers WHERE id = :id LIMIT 1")
  suspend fun getById(id: String): WebMcpServerEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(server: WebMcpServerEntity)

  @Query("UPDATE web_mcp_servers SET enabled = :enabled WHERE id = :id")
  suspend fun setEnabled(id: String, enabled: Boolean)

  @Query("DELETE FROM web_mcp_servers WHERE id = :id")
  suspend fun deleteById(id: String)
}
