package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities = [
    ProviderEntity::class,
    McpServerEntity::class,
    ConversationEntity::class,
    MessageEntity::class,
    SkillEntity::class,
    MemoryEntity::class,
    KnowledgeDocEntity::class,
    PromptTemplateEntity::class,
    PipelineStepEntity::class,
    PageActionEntity::class,
    WebMcpServerEntity::class
  ],
  version = 3,
  exportSchema = false
)
abstract class KeyChatDatabase : RoomDatabase() {
  abstract fun providerDao(): ProviderDao
  abstract fun mcpServerDao(): McpServerDao
  abstract fun conversationDao(): ConversationDao
  abstract fun messageDao(): MessageDao
  abstract fun skillDao(): SkillDao
  abstract fun memoryDao(): MemoryDao
  abstract fun knowledgeDocDao(): KnowledgeDocDao
  abstract fun promptTemplateDao(): PromptTemplateDao
  abstract fun pipelineStepDao(): PipelineStepDao
  abstract fun pageActionDao(): PageActionDao
  abstract fun webMcpServerDao(): WebMcpServerDao

  companion object {
    val MIGRATION_1_2 = object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `mcp_servers` (
            `id` TEXT NOT NULL,
            `name` TEXT NOT NULL,
            `serverUrl` TEXT NOT NULL,
            `enabled` INTEGER NOT NULL,
            `cachedToolsJson` TEXT NOT NULL,
            `serverInfo` TEXT NOT NULL,
            `lastCheckedAt` INTEGER NOT NULL,
            `createdAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
      }
    }

    val MIGRATION_2_3 = object : Migration(2, 3) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `skills` (
            `id` TEXT NOT NULL,
            `name` TEXT NOT NULL,
            `slug` TEXT NOT NULL,
            `description` TEXT NOT NULL,
            `instructions` TEXT NOT NULL,
            `examplePrompt` TEXT NOT NULL,
            `tags` TEXT NOT NULL,
            `alwaysActive` INTEGER NOT NULL,
            `enabled` INTEGER NOT NULL,
            `source` TEXT NOT NULL,
            `createdAt` INTEGER NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `memories` (
            `id` TEXT NOT NULL,
            `content` TEXT NOT NULL,
            `category` TEXT NOT NULL,
            `enabled` INTEGER NOT NULL,
            `source` TEXT NOT NULL,
            `createdAt` INTEGER NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `knowledge_docs` (
            `id` TEXT NOT NULL,
            `title` TEXT NOT NULL,
            `content` TEXT NOT NULL,
            `source` TEXT NOT NULL,
            `sourceRef` TEXT NOT NULL,
            `enabled` INTEGER NOT NULL,
            `charCount` INTEGER NOT NULL,
            `createdAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `prompt_templates` (
            `id` TEXT NOT NULL,
            `title` TEXT NOT NULL,
            `category` TEXT NOT NULL,
            `description` TEXT NOT NULL,
            `content` TEXT NOT NULL,
            `createdAt` INTEGER NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `pipeline_steps` (
            `id` TEXT NOT NULL,
            `name` TEXT NOT NULL,
            `phase` TEXT NOT NULL,
            `instruction` TEXT NOT NULL,
            `enabled` INTEGER NOT NULL,
            `sortOrder` INTEGER NOT NULL,
            `createdAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `page_actions` (
            `id` TEXT NOT NULL,
            `title` TEXT NOT NULL,
            `description` TEXT NOT NULL,
            `promptTemplate` TEXT NOT NULL,
            `enabled` INTEGER NOT NULL,
            `sortOrder` INTEGER NOT NULL,
            `createdAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `web_mcp_servers` (
            `id` TEXT NOT NULL,
            `name` TEXT NOT NULL,
            `serverUrl` TEXT NOT NULL,
            `enabled` INTEGER NOT NULL,
            `cachedToolsJson` TEXT NOT NULL,
            `serverInfo` TEXT NOT NULL,
            `lastCheckedAt` INTEGER NOT NULL,
            `createdAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
      }
    }

    @Volatile
    private var INSTANCE: KeyChatDatabase? = null

    fun getInstance(context: Context): KeyChatDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          KeyChatDatabase::class.java,
          "keychat.db"
        )
          .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
          .fallbackToDestructiveMigration(dropAllTables = false)
          .build()
          .also { INSTANCE = it }
      }
    }
  }
}
