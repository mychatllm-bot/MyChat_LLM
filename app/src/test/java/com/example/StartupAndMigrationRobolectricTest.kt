package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppPreferences
import com.example.data.local.KeyChatDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StartupAndMigrationRobolectricTest {

  @Test
  fun migration1To3_opensCleanlyAndQueriesAllTables() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbName = "test_mig_1_3.db"
    context.deleteDatabase(dbName)

    val rawDb = context.openOrCreateDatabase(dbName, Context.MODE_PRIVATE, null)
    rawDb.execSQL(
      """
      CREATE TABLE IF NOT EXISTS `providers` (
        `id` TEXT NOT NULL,
        `name` TEXT NOT NULL,
        `presetId` TEXT NOT NULL,
        `protocol` TEXT NOT NULL,
        `baseUrl` TEXT NOT NULL,
        `defaultModel` TEXT NOT NULL,
        `requiresApiKey` INTEGER NOT NULL,
        `isDefault` INTEGER NOT NULL,
        `cachedModels` TEXT NOT NULL,
        `lastTestedAt` INTEGER NOT NULL,
        `createdAt` INTEGER NOT NULL,
        PRIMARY KEY(`id`)
      )
      """.trimIndent()
    )
    rawDb.execSQL(
      """
      CREATE TABLE IF NOT EXISTS `conversations` (
        `id` TEXT NOT NULL,
        `title` TEXT NOT NULL,
        `providerId` TEXT NOT NULL,
        `modelId` TEXT NOT NULL,
        `systemPrompt` TEXT NOT NULL,
        `createdAt` INTEGER NOT NULL,
        `updatedAt` INTEGER NOT NULL,
        PRIMARY KEY(`id`)
      )
      """.trimIndent()
    )
    rawDb.execSQL(
      """
      CREATE TABLE IF NOT EXISTS `messages` (
        `id` TEXT NOT NULL,
        `conversationId` TEXT NOT NULL,
        `role` TEXT NOT NULL,
        `content` TEXT NOT NULL,
        `thinking` TEXT NOT NULL,
        `modelId` TEXT NOT NULL,
        `providerName` TEXT NOT NULL,
        `durationMs` INTEGER NOT NULL,
        `tokenCount` INTEGER NOT NULL,
        `isError` INTEGER NOT NULL,
        `timestamp` INTEGER NOT NULL,
        PRIMARY KEY(`id`),
        FOREIGN KEY(`conversationId`) REFERENCES `conversations`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
      )
      """.trimIndent()
    )
    rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_conversationId` ON `messages` (`conversationId`)")
    rawDb.version = 1
    rawDb.close()

    val migrated = Room.databaseBuilder(context, KeyChatDatabase::class.java, dbName)
      .addMigrations(KeyChatDatabase.MIGRATION_1_2, KeyChatDatabase.MIGRATION_2_3)
      .build()

    try {
      assertEquals(0, migrated.providerDao().count())
      assertEquals(0, migrated.skillDao().count())
      assertEquals(0, migrated.promptTemplateDao().count())
      assertEquals(0, migrated.pipelineStepDao().count())
      assertEquals(0, migrated.pageActionDao().count())
      assertNotNull(migrated.mcpServerDao())
      assertNotNull(migrated.memoryDao())
      assertNotNull(migrated.knowledgeDocDao())
      assertNotNull(migrated.webMcpServerDao())
    } finally {
      migrated.close()
      context.deleteDatabase(dbName)
    }
  }

  @Test
  fun migration2To3_opensCleanlyWithExistingMcpServer() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbName = "test_mig_2_3.db"
    context.deleteDatabase(dbName)

    val rawDb: SQLiteDatabase = context.openOrCreateDatabase(dbName, Context.MODE_PRIVATE, null)
    rawDb.execSQL(
      """
      CREATE TABLE IF NOT EXISTS `providers` (
        `id` TEXT NOT NULL,
        `name` TEXT NOT NULL,
        `presetId` TEXT NOT NULL,
        `protocol` TEXT NOT NULL,
        `baseUrl` TEXT NOT NULL,
        `defaultModel` TEXT NOT NULL,
        `requiresApiKey` INTEGER NOT NULL,
        `isDefault` INTEGER NOT NULL,
        `cachedModels` TEXT NOT NULL,
        `lastTestedAt` INTEGER NOT NULL,
        `createdAt` INTEGER NOT NULL,
        PRIMARY KEY(`id`)
      )
      """.trimIndent()
    )
    rawDb.execSQL(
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
    rawDb.execSQL(
      """
      CREATE TABLE IF NOT EXISTS `conversations` (
        `id` TEXT NOT NULL,
        `title` TEXT NOT NULL,
        `providerId` TEXT NOT NULL,
        `modelId` TEXT NOT NULL,
        `systemPrompt` TEXT NOT NULL,
        `createdAt` INTEGER NOT NULL,
        `updatedAt` INTEGER NOT NULL,
        PRIMARY KEY(`id`)
      )
      """.trimIndent()
    )
    rawDb.execSQL(
      """
      CREATE TABLE IF NOT EXISTS `messages` (
        `id` TEXT NOT NULL,
        `conversationId` TEXT NOT NULL,
        `role` TEXT NOT NULL,
        `content` TEXT NOT NULL,
        `thinking` TEXT NOT NULL,
        `modelId` TEXT NOT NULL,
        `providerName` TEXT NOT NULL,
        `durationMs` INTEGER NOT NULL,
        `tokenCount` INTEGER NOT NULL,
        `isError` INTEGER NOT NULL,
        `timestamp` INTEGER NOT NULL,
        PRIMARY KEY(`id`),
        FOREIGN KEY(`conversationId`) REFERENCES `conversations`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
      )
      """.trimIndent()
    )
    rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_conversationId` ON `messages` (`conversationId`)")
    rawDb.version = 2
    rawDb.close()

    val migrated = Room.databaseBuilder(context, KeyChatDatabase::class.java, dbName)
      .addMigrations(KeyChatDatabase.MIGRATION_1_2, KeyChatDatabase.MIGRATION_2_3)
      .build()

    try {
      assertEquals(0, migrated.providerDao().count())
      assertEquals(0, migrated.skillDao().count())
      org.junit.Assert.assertNull(migrated.mcpServerDao().getById("missing"))
    } finally {
      migrated.close()
      context.deleteDatabase(dbName)
    }
  }

  @Test
  fun appPreferences_recoversSafelyFromMismatchedPreferenceTypes() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = context.getSharedPreferences("keychat_preferences", Context.MODE_PRIVATE)
    prefs.edit()
      .clear()
      .putString("temperature", "not_a_float")
      .putString("max_tokens", "not_an_int")
      .putString("streaming_enabled", "not_a_bool")
      .putInt("attached_skill_ids", 123)
      .commit()

    val appPrefs = AppPreferences(context)
    val loaded = appPrefs.settings.value
    assertEquals(0.7f, loaded.temperature, 0.001f)
    assertEquals(0, loaded.maxTokens)
    assertEquals(true, loaded.streamingEnabled)
    assertEquals(emptySet<String>(), loaded.attachedSkillIds)
  }
}
