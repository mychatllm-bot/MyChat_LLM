package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.ConversationEntity
import com.example.data.local.KnowledgeDocEntity
import com.example.data.local.McpServerEntity
import com.example.data.local.MemoryEntity
import com.example.data.local.PromptTemplateEntity
import com.example.data.local.ProviderEntity
import com.example.data.local.SkillEntity
import com.example.data.local.ThemeMode
import com.example.data.local.UserSettings
import com.example.data.remote.McpAuthMode
import com.example.ui.screens.settings.AboutContent
import com.example.ui.screens.settings.GeneralSettingsContent
import com.example.ui.screens.settings.ManageKnowledgeContent
import com.example.ui.screens.settings.ManageMemoryContent
import com.example.ui.screens.settings.ManageModelsContent
import com.example.ui.screens.settings.ManagePromptsContent
import com.example.ui.screens.settings.ManageShareContent
import com.example.ui.screens.settings.ManageSkillsContent
import com.example.ui.screens.settings.McpServersContent
import com.example.ui.screens.settings.SettingsSection
import com.example.ui.screens.settings.SettingsSubHeader
import com.example.ui.theme.keyChatColors

private data class SettingsMenuEntry(
  val section: SettingsSection,
  val icon: ImageVector,
  val subtitle: String? = null
)

@Composable
fun SettingsScreen(
  activeSection: SettingsSection,
  onSelectSection: (SettingsSection) -> Unit,
  onBackToHub: () -> Unit,
  onBackToChat: () -> Unit,
  providers: List<ProviderEntity>,
  activeProviderId: String,
  activeModelId: String,
  mcpServers: List<McpServerEntity>,
  conversations: List<ConversationEntity>,
  skills: List<SkillEntity>,
  memories: List<MemoryEntity>,
  knowledgeDocs: List<KnowledgeDocEntity>,
  prompts: List<PromptTemplateEntity>,
  keyStatusMap: Map<String, Boolean>,
  maskedKeysMap: Map<String, String>,
  maskedMcpTokens: Map<String, String>,
  mcpAuthModes: Map<String, McpAuthMode> = emptyMap(),
  mcpHeaderCounts: Map<String, Int> = emptyMap(),
  settings: UserSettings,
  onAddProvider: () -> Unit,
  onEditProvider: (ProviderEntity) -> Unit,
  onSetDefaultProvider: (ProviderEntity) -> Unit,
  onSelectModel: (ProviderEntity, String) -> Unit,
  onAddCustomModel: (ProviderEntity, String) -> Unit,
  onRemoveModel: (ProviderEntity, String) -> Unit,
  onRefreshProvider: (ProviderEntity) -> Unit,
  onAddMcpServer: () -> Unit,
  onEditMcpServer: (McpServerEntity) -> Unit,
  onToggleMcpServer: (String, Boolean) -> Unit,
  onMcpHumanInTheLoopChange: (Boolean) -> Unit = {},
  onMcpSystemPromptChange: (String) -> Unit = {},
  onThemeChange: (ThemeMode) -> Unit,
  onSystemPromptChange: (String) -> Unit,
  onTemperatureChange: (Float) -> Unit,
  onMaxTokensChange: (Int) -> Unit,
  onStreamingChange: (Boolean) -> Unit,
  onScreenCaptureProtectionChange: (Boolean) -> Unit,
  onClearAllChats: () -> Unit,
  onOllamaKeepAliveChange: (String) -> Unit,
  onOllamaNumCtxChange: (Int) -> Unit,
  onOllamaTopPChange: (Float) -> Unit,
  onOllamaRepeatPenaltyChange: (Float) -> Unit,
  onToggleSkillsAutoInject: (Boolean) -> Unit,
  onNewSkill: () -> Unit,
  onEditSkill: (SkillEntity) -> Unit,
  onToggleSkill: (String, Boolean) -> Unit,
  onToggleSkillAlwaysActive: (SkillEntity, Boolean) -> Unit,
  onDeleteSkill: (String) -> Unit,
  onAttachSkillToChat: (SkillEntity) -> Unit,
  onImportSkillsText: (String, String, String) -> Unit,
  onImportSkillsUrl: (String, (String?) -> Unit) -> Unit,
  onExportAllSkillsJson: () -> String,
  onToggleMemoryEnabled: (Boolean) -> Unit,
  onSaveMemory: (String?, String, String, Boolean, String) -> Unit,
  onToggleMemory: (String, Boolean) -> Unit,
  onDeleteMemory: (String) -> Unit,
  onClearMemories: () -> Unit,
  onImportMemoriesText: (String, String) -> Unit,
  onImportMemoriesUrl: (String, (String?) -> Unit) -> Unit,
  onExportMemoriesJson: () -> String,
  onExportMemoriesMarkdown: () -> String,
  onToggleKnowledgeEnabled: (Boolean) -> Unit,
  onAddKnowledgeText: (String, String, String) -> Unit,
  onImportKnowledgeUrl: (String, (String?) -> Unit) -> Unit,
  onToggleKnowledge: (String, Boolean) -> Unit,
  onDeleteKnowledge: (String) -> Unit,
  onSavePrompt: (String?, String, String, String, String) -> Unit,
  onDeletePrompt: (String) -> Unit,
  onUsePromptInChat: (String) -> Unit,
  onImportPromptsText: (String) -> Unit,
  onExportPromptsJson: () -> String,
  onExportConversation: (String, String, (String) -> Unit) -> Unit,
  onExportFullBackup: ((String) -> Unit) -> Unit,
  onImportFullBackup: (String) -> Unit = {}
) {
  BackHandler {
    if (activeSection == SettingsSection.HUB) onBackToChat() else onBackToHub()
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
  ) {
    SettingsSubHeader(
      title = if (activeSection == SettingsSection.HUB) "Settings" else activeSection.title,
      onBack = { if (activeSection == SettingsSection.HUB) onBackToChat() else onBackToHub() }
    )

    Column(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .navigationBarsPadding()
        .padding(horizontal = 16.dp)
        .padding(bottom = 28.dp)
        .widthIn(max = 680.dp)
        .align(Alignment.CenterHorizontally),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      when (activeSection) {
        SettingsSection.HUB -> {
          val entries = listOf(
            SettingsMenuEntry(SettingsSection.GENERAL, Icons.Rounded.Settings, "Theme, generation, privacy"),
            SettingsMenuEntry(SettingsSection.MODELS, Icons.Rounded.Memory, "Ollama & BYOK providers (${providers.size})"),
            SettingsMenuEntry(SettingsSection.SKILLS, Icons.Rounded.AutoFixHigh, "${skills.count { it.enabled }} active · Create & Import"),
            SettingsMenuEntry(SettingsSection.MEMORY, Icons.Rounded.Psychology, "${memories.count { it.enabled }} active · Import/Export"),
            SettingsMenuEntry(SettingsSection.KNOWLEDGE, Icons.Rounded.LibraryBooks, "${knowledgeDocs.count { it.enabled }} active docs"),
            SettingsMenuEntry(SettingsSection.PROMPTS, Icons.Rounded.Description, "${prompts.size} templates"),
            SettingsMenuEntry(SettingsSection.MCP_SERVERS, Icons.Rounded.Hub, "${mcpServers.size} Streamable HTTP server${if (mcpServers.size == 1) "" else "s"}"),
            SettingsMenuEntry(SettingsSection.SHARE, Icons.Rounded.Share, "Backup, restore & export chats"),
            SettingsMenuEntry(SettingsSection.ABOUT, Icons.Rounded.Info, "Mychat LLM v4.0")
          )

          Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.keyChatColors.border),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column {
              entries.forEachIndexed { index, entry ->
                SettingsHubRow(
                  entry = entry,
                  onClick = { onSelectSection(entry.section) }
                )
                if (index < entries.lastIndex) {
                  HorizontalDivider(
                    color = MaterialTheme.keyChatColors.border.copy(alpha = 0.65f),
                    modifier = Modifier.padding(start = 56.dp)
                  )
                }
              }
            }
          }
        }

        SettingsSection.GENERAL -> GeneralSettingsContent(
          settings = settings,
          onThemeChange = onThemeChange,
          onSystemPromptChange = onSystemPromptChange,
          onTemperatureChange = onTemperatureChange,
          onMaxTokensChange = onMaxTokensChange,
          onStreamingChange = onStreamingChange,
          onScreenCaptureProtectionChange = onScreenCaptureProtectionChange,
          onClearAllChats = onClearAllChats
        )

        SettingsSection.MODELS -> ManageModelsContent(
          providers = providers,
          activeProviderId = activeProviderId,
          activeModelId = activeModelId,
          keyStatusMap = keyStatusMap,
          maskedKeysMap = maskedKeysMap,
          settings = settings,
          onAddProvider = onAddProvider,
          onEditProvider = onEditProvider,
          onSetDefaultProvider = onSetDefaultProvider,
          onSelectModel = onSelectModel,
          onAddCustomModel = onAddCustomModel,
          onRemoveModel = onRemoveModel,
          onRefreshProvider = onRefreshProvider,
          onOllamaKeepAliveChange = onOllamaKeepAliveChange,
          onOllamaNumCtxChange = onOllamaNumCtxChange,
          onOllamaTopPChange = onOllamaTopPChange,
          onOllamaRepeatPenaltyChange = onOllamaRepeatPenaltyChange
        )

        SettingsSection.MCP_SERVERS -> McpServersContent(
          mcpServers = mcpServers,
          maskedMcpTokens = maskedMcpTokens,
          authModes = mcpAuthModes,
          headerCounts = mcpHeaderCounts,
          humanInTheLoop = settings.mcpHumanInTheLoop,
          mcpSystemPrompt = settings.mcpSystemPrompt,
          onToggleHumanInTheLoop = onMcpHumanInTheLoopChange,
          onSaveMcpSystemPrompt = onMcpSystemPromptChange,
          onAddMcpServer = onAddMcpServer,
          onEditMcpServer = onEditMcpServer,
          onToggleMcpServer = onToggleMcpServer
        )

        SettingsSection.MEMORY -> ManageMemoryContent(
          memories = memories,
          settings = settings,
          onToggleMemoryEnabled = onToggleMemoryEnabled,
          onSaveMemory = onSaveMemory,
          onToggleMemory = onToggleMemory,
          onDeleteMemory = onDeleteMemory,
          onClearMemories = onClearMemories,
          onImportText = onImportMemoriesText,
          onImportUrl = onImportMemoriesUrl,
          onExportJson = onExportMemoriesJson,
          onExportMarkdown = onExportMemoriesMarkdown
        )

        SettingsSection.SKILLS -> ManageSkillsContent(
          skills = skills,
          settings = settings,
          onToggleAutoInject = onToggleSkillsAutoInject,
          onNewSkill = onNewSkill,
          onEditSkill = onEditSkill,
          onToggleSkill = onToggleSkill,
          onToggleAlwaysActive = onToggleSkillAlwaysActive,
          onDeleteSkill = onDeleteSkill,
          onAttachSkillToChat = onAttachSkillToChat,
          onImportSkillsText = onImportSkillsText,
          onImportSkillsUrl = onImportSkillsUrl,
          onExportAllJson = onExportAllSkillsJson
        )

        SettingsSection.KNOWLEDGE -> ManageKnowledgeContent(
          docs = knowledgeDocs,
          settings = settings,
          onToggleKnowledgeEnabled = onToggleKnowledgeEnabled,
          onAddKnowledgeText = onAddKnowledgeText,
          onImportKnowledgeUrl = onImportKnowledgeUrl,
          onToggleDoc = onToggleKnowledge,
          onDeleteDoc = onDeleteKnowledge
        )

        SettingsSection.PROMPTS -> ManagePromptsContent(
          prompts = prompts,
          onSavePrompt = onSavePrompt,
          onDeletePrompt = onDeletePrompt,
          onUsePrompt = onUsePromptInChat,
          onImportPromptsText = onImportPromptsText,
          onExportPromptsJson = onExportPromptsJson
        )

        SettingsSection.SHARE -> ManageShareContent(
          conversations = conversations,
          onExportConversation = onExportConversation,
          onExportFullBackup = onExportFullBackup,
          onImportFullBackup = onImportFullBackup
        )

        SettingsSection.ABOUT -> AboutContent()
      }
    }
  }
}

@Composable
private fun SettingsHubRow(
  entry: SettingsMenuEntry,
  onClick: () -> Unit
) {
  val colors = MaterialTheme.keyChatColors
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .padding(horizontal = 16.dp, vertical = 14.dp)
      .testTag("settings_item_${entry.section.name.lowercase()}"),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Box(
      modifier = Modifier
        .size(34.dp)
        .background(colors.accentSoft, RoundedCornerShape(10.dp)),
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = entry.icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(19.dp)
      )
    }
    Spacer(modifier = Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = entry.section.title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface
      )
      if (!entry.subtitle.isNullOrBlank()) {
        Text(
          text = entry.subtitle,
          style = MaterialTheme.typography.labelSmall,
          color = colors.mutedInk
        )
      }
    }
    Icon(
      imageVector = Icons.Rounded.ChevronRight,
      contentDescription = null,
      tint = colors.mutedInk.copy(alpha = 0.7f),
      modifier = Modifier.size(20.dp)
    )
  }
}
