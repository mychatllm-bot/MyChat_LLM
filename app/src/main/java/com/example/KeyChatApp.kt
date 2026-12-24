package com.example

import android.app.Application
import com.example.data.local.AppPreferences
import com.example.data.local.KeyChatDatabase
import com.example.data.remote.LlmApiClient
import com.example.data.remote.McpClient
import com.example.data.remote.RemoteTextFetcher
import com.example.data.repository.ChatRepository
import com.example.data.repository.WorkspaceRepository
import com.example.data.security.ApiKeyVault

class KeyChatApp : Application() {

  val database: KeyChatDatabase by lazy { KeyChatDatabase.getInstance(this) }
  val apiKeyVault: ApiKeyVault by lazy { ApiKeyVault(this) }
  val preferences: AppPreferences by lazy { AppPreferences(this) }
  val llmApiClient: LlmApiClient by lazy { LlmApiClient() }
  val mcpClient: McpClient by lazy { McpClient() }
  val remoteTextFetcher: RemoteTextFetcher by lazy { RemoteTextFetcher() }

  val chatRepository: ChatRepository by lazy {
    ChatRepository(
      providerDao = database.providerDao(),
      mcpServerDao = database.mcpServerDao(),
      conversationDao = database.conversationDao(),
      messageDao = database.messageDao(),
      apiKeyVault = apiKeyVault,
      preferences = preferences,
      apiClient = llmApiClient,
      mcpClient = mcpClient
    )
  }

  val workspaceRepository: WorkspaceRepository by lazy {
    WorkspaceRepository(
      skillDao = database.skillDao(),
      memoryDao = database.memoryDao(),
      knowledgeDocDao = database.knowledgeDocDao(),
      promptTemplateDao = database.promptTemplateDao(),
      pipelineStepDao = database.pipelineStepDao(),
      pageActionDao = database.pageActionDao(),
      webMcpServerDao = database.webMcpServerDao(),
      conversationDao = database.conversationDao(),
      messageDao = database.messageDao(),
      apiKeyVault = apiKeyVault,
      preferences = preferences,
      remoteFetcher = remoteTextFetcher,
      mcpClient = mcpClient
    )
  }
}
