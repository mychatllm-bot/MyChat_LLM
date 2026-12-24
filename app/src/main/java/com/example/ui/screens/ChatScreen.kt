package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ConversationEntity
import com.example.data.local.MessageEntity
import com.example.data.local.MessageRole
import com.example.data.local.PromptTemplateEntity
import com.example.data.local.ProviderEntity
import com.example.data.local.SkillEntity
import com.example.ui.components.AssistantMessageBlock
import com.example.ui.components.ChatComposer
import com.example.ui.components.UserMessageBubble
import com.example.ui.theme.EditorialSerifFamily
import com.example.ui.theme.keyChatColors
import kotlinx.coroutines.launch

@Composable
fun ChatScreen(
  providers: List<ProviderEntity>,
  activeProvider: ProviderEntity?,
  activeModelId: String,
  keyStatusMap: Map<String, Boolean>,
  conversations: List<ConversationEntity>,
  activeConversationId: String?,
  messages: List<MessageEntity>,
  isStreaming: Boolean,
  composerInput: String,
  editingMessage: MessageEntity?,
  searchQuery: String,
  skills: List<SkillEntity> = emptyList(),
  prompts: List<PromptTemplateEntity> = emptyList(),
  attachedSkills: List<SkillEntity> = emptyList(),
  onAttachSkill: (SkillEntity) -> Unit = {},
  onDetachSkill: (String) -> Unit = {},
  onSaveReplyAsSkill: (String) -> Unit = {},
  onSaveReplyToMemory: (String) -> Unit = {},
  onSaveChatAsSkill: (ConversationEntity) -> Unit = {},
  onSearchChange: (String) -> Unit,
  onComposerInputChange: (String) -> Unit,
  onSend: () -> Unit,
  onStop: () -> Unit,
  onQuickPrompt: (String) -> Unit,
  onEditMessage: (MessageEntity) -> Unit,
  onCancelEdit: () -> Unit,
  onRegenerate: () -> Unit,
  onReportMessage: (String, String) -> Unit,
  onNewChat: () -> Unit,
  onSelectConversation: (ConversationEntity) -> Unit,
  onRenameConversation: (String, String) -> Unit,
  onDeleteConversation: (String) -> Unit,
  onOpenModelSheet: () -> Unit,
  onOpenSettings: () -> Unit,
  onSetupProviderKey: (ProviderEntity?) -> Unit
) {
  val scope = rememberCoroutineScope()
  val drawerState = rememberDrawerState(DrawerValue.Closed)
  val activeProviderHasKey = activeProvider?.let { keyStatusMap[it.id] == true } ?: false

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val isExpanded = maxWidth >= 840.dp

    val drawerContent: @Composable () -> Unit = {
      SidebarContent(
        conversations = conversations,
        activeConversationId = activeConversationId,
        searchQuery = searchQuery,
        activeProvider = activeProvider,
        activeProviderHasKey = activeProviderHasKey,
        onSearchChange = onSearchChange,
        onNewChat = {
          onNewChat()
          if (!isExpanded) scope.launch { drawerState.close() }
        },
        onSelectConversation = { conv ->
          onSelectConversation(conv)
          if (!isExpanded) scope.launch { drawerState.close() }
        },
        onRenameConversation = onRenameConversation,
        onDeleteConversation = onDeleteConversation,
        onSaveChatAsSkill = { conv ->
          onSaveChatAsSkill(conv)
          if (!isExpanded) scope.launch { drawerState.close() }
        },
        onOpenSettings = {
          onOpenSettings()
          if (!isExpanded) scope.launch { drawerState.close() }
        }
      )
    }

    val mainPane: @Composable () -> Unit = {
      ChatMainPane(
        showMenuButton = !isExpanded,
        activeProvider = activeProvider,
        activeModelId = activeModelId,
        activeProviderHasKey = activeProviderHasKey,
        messages = messages,
        isStreaming = isStreaming,
        composerInput = composerInput,
        editingMessage = editingMessage,
        skills = skills,
        prompts = prompts,
        attachedSkills = attachedSkills,
        onAttachSkill = onAttachSkill,
        onDetachSkill = onDetachSkill,
        onSaveReplyAsSkill = onSaveReplyAsSkill,
        onSaveReplyToMemory = onSaveReplyToMemory,
        onOpenDrawer = { scope.launch { drawerState.open() } },
        onNewChat = onNewChat,
        onOpenModelSheet = onOpenModelSheet,
        onComposerInputChange = onComposerInputChange,
        onSend = onSend,
        onStop = onStop,
        onQuickPrompt = onQuickPrompt,
        onEditMessage = onEditMessage,
        onCancelEdit = onCancelEdit,
        onRegenerate = onRegenerate,
        onReportMessage = onReportMessage,
        onOpenSettings = onOpenSettings,
        onSetupProviderKey = { onSetupProviderKey(activeProvider) }
      )
    }

    if (isExpanded) {
      PermanentNavigationDrawer(
        drawerContent = {
          PermanentDrawerSheet(drawerContainerColor = MaterialTheme.keyChatColors.sidebar) {
            drawerContent()
          }
        },
        content = mainPane
      )
    } else {
      ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
          ModalDrawerSheet(drawerContainerColor = MaterialTheme.keyChatColors.sidebar) {
            drawerContent()
          }
        },
        content = mainPane
      )
    }
  }
}

@Composable
private fun ChatMainPane(
  showMenuButton: Boolean,
  activeProvider: ProviderEntity?,
  activeModelId: String,
  activeProviderHasKey: Boolean,
  messages: List<MessageEntity>,
  isStreaming: Boolean,
  composerInput: String,
  editingMessage: MessageEntity?,
  skills: List<SkillEntity>,
  prompts: List<PromptTemplateEntity>,
  attachedSkills: List<SkillEntity>,
  onAttachSkill: (SkillEntity) -> Unit,
  onDetachSkill: (String) -> Unit,
  onSaveReplyAsSkill: (String) -> Unit,
  onSaveReplyToMemory: (String) -> Unit,
  onOpenDrawer: () -> Unit,
  onNewChat: () -> Unit,
  onOpenModelSheet: () -> Unit,
  onComposerInputChange: (String) -> Unit,
  onSend: () -> Unit,
  onStop: () -> Unit,
  onQuickPrompt: (String) -> Unit,
  onEditMessage: (MessageEntity) -> Unit,
  onCancelEdit: () -> Unit,
  onRegenerate: () -> Unit,
  onReportMessage: (String, String) -> Unit,
  onOpenSettings: () -> Unit,
  onSetupProviderKey: () -> Unit
) {
  val colors = MaterialTheme.keyChatColors
  val listState = rememberLazyListState()
  val scope = rememberCoroutineScope()

  val isNearBottom by remember {
    derivedStateOf {
      val info = listState.layoutInfo
      val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
      info.totalItemsCount == 0 || lastVisible >= info.totalItemsCount - 2
    }
  }

  // Keep latest streamed content visible while user stays near bottom
  val lastContentLen = messages.lastOrNull()?.content?.length ?: 0
  LaunchedEffect(messages.size, lastContentLen) {
    if (messages.isNotEmpty() && (isNearBottom || !isStreaming)) {
      listState.animateScrollToItem(messages.lastIndex)
    }
  }

  val modelShortName = activeModelId.ifBlank { activeProvider?.defaultModel.orEmpty() }
    .substringAfterLast('/')
    .ifBlank { "Choose model" }
  val needsKey = activeProvider != null && activeProvider.requiresApiKey && !activeProviderHasKey

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
  ) {
    // Minimal ChatGPT/Claude top bar
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .statusBarsPadding()
        .padding(horizontal = 8.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      if (showMenuButton) {
        IconButton(
          onClick = onOpenDrawer,
          modifier = Modifier.testTag("open_drawer_button")
        ) {
          Icon(
            imageVector = Icons.Rounded.Menu,
            contentDescription = stringResource(R.string.cd_open_drawer),
            tint = MaterialTheme.colorScheme.onBackground
          )
        }
      } else {
        Spacer(modifier = Modifier.width(48.dp))
      }

      // Active model/provider pill selector
      Surface(
        onClick = onOpenModelSheet,
        shape = RoundedCornerShape(20.dp),
        color = colors.userBubble.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier
          .widthIn(max = 240.dp)
          .testTag("model_selector_pill")
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Box(
            modifier = Modifier
              .size(7.dp)
              .clip(CircleShape)
              .background(if (needsKey || activeProvider == null) MaterialTheme.colorScheme.primary else colors.success)
          )
          Text(
            text = modelShortName,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
          )
          Icon(
            imageVector = Icons.Rounded.KeyboardArrowDown,
            contentDescription = stringResource(R.string.cd_select_model),
            tint = colors.mutedInk,
            modifier = Modifier.size(18.dp)
          )
        }
      }

      if (messages.isNotEmpty()) {
        IconButton(
          onClick = onNewChat,
          modifier = Modifier.testTag("topbar_new_chat_button")
        ) {
          Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = stringResource(R.string.cd_new_chat),
            tint = MaterialTheme.colorScheme.onBackground
          )
        }
      } else {
        Spacer(modifier = Modifier.size(48.dp))
      }
    }

    // Center content area
    Box(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
    ) {
      if (messages.isEmpty()) {
        WelcomeEmptyState(
          activeProvider = activeProvider,
          needsKey = needsKey,
          onSetupProviderKey = onSetupProviderKey,
          onOpenSettings = onOpenSettings,
          onQuickPrompt = onQuickPrompt,
          modifier = Modifier.fillMaxSize()
        )
      } else {
        LazyColumn(
          state = listState,
          modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 760.dp)
            .align(Alignment.TopCenter),
          contentPadding = PaddingValues(top = 8.dp, bottom = 20.dp)
        ) {
          val lastAssistantIdx = messages.indexOfLast { it.roleType == MessageRole.ASSISTANT }
          itemsIndexed(messages, key = { _, msg -> msg.id }) { index, msg ->
            when (msg.roleType) {
              MessageRole.USER -> {
                UserMessageBubble(
                  message = msg,
                  onEdit = { onEditMessage(msg) }
                )
              }

              MessageRole.ASSISTANT -> {
                AssistantMessageBlock(
                  message = msg,
                  isStreaming = isStreaming && index == messages.lastIndex,
                  isLastAssistant = index == lastAssistantIdx,
                  onRegenerate = onRegenerate,
                  onReport = { reason -> onReportMessage(msg.id, reason) },
                  onOpenSettings = onOpenSettings,
                  onSaveAsSkill = onSaveReplyAsSkill,
                  onSaveToMemory = onSaveReplyToMemory
                )
              }

              MessageRole.SYSTEM -> Unit
            }
          }
        }

        androidx.compose.animation.AnimatedVisibility(
          visible = !isNearBottom && messages.size > 2,
          enter = fadeIn(),
          exit = fadeOut(),
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 12.dp)
        ) {
          SmallFloatingActionButton(
            onClick = {
              scope.launch { listState.animateScrollToItem(messages.lastIndex) }
            },
            shape = CircleShape,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
          ) {
            Icon(
              imageVector = Icons.Rounded.KeyboardArrowDown,
              contentDescription = stringResource(R.string.cd_scroll_bottom)
            )
          }
        }
      }
    }

    // Bottom composer pinned above keyboard and nav bar
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .widthIn(max = 780.dp)
        .align(Alignment.CenterHorizontally)
    ) {
      ChatComposer(
        input = composerInput,
        onInputChange = onComposerInputChange,
        isStreaming = isStreaming,
        activeModelLabel = modelShortName,
        editingMessagePreview = editingMessage?.content,
        skills = skills,
        prompts = prompts,
        attachedSkills = attachedSkills,
        onAttachSkill = onAttachSkill,
        onDetachSkill = onDetachSkill,
        onCancelEdit = onCancelEdit,
        onSend = onSend,
        onStop = onStop
      )
    }
  }
}

private data class StarterSuggestion(
  val icon: ImageVector,
  val title: String,
  val prompt: String
)

@Composable
private fun WelcomeEmptyState(
  activeProvider: ProviderEntity?,
  needsKey: Boolean,
  onSetupProviderKey: () -> Unit,
  onOpenSettings: () -> Unit,
  onQuickPrompt: (String) -> Unit,
  modifier: Modifier = Modifier
) {
  val colors = MaterialTheme.keyChatColors
  val starters = remember {
    listOf(
      StarterSuggestion(
        Icons.Rounded.School,
        "Explain a concept",
        "Explain how transformers and attention work in simple terms with an analogy."
      ),
      StarterSuggestion(
        Icons.Rounded.Code,
        "Write Kotlin code",
        "Write a clean Kotlin coroutine helper with exponential backoff retry."
      ),
      StarterSuggestion(
        Icons.Rounded.Lightbulb,
        "Brainstorm ideas",
        "Give me 5 creative side-project ideas that use local LLMs on mobile."
      ),
      StarterSuggestion(
        Icons.Rounded.Summarize,
        "Polish a draft",
        "Help me turn rough bullet notes into a clear, concise project update."
      )
    )
  }

  Column(
    modifier = modifier
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 24.dp, vertical = 20.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center
  ) {
    Surface(
      shape = RoundedCornerShape(22.dp),
      border = BorderStroke(1.dp, colors.border),
      shadowElevation = if (colors.isDark) 0.dp else 1.dp,
      modifier = Modifier.size(68.dp)
    ) {
      Image(
        painter = painterResource(R.drawable.mychat_logo_mark),
        contentDescription = stringResource(R.string.cd_chat_emblem),
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
      )
    }

    Spacer(modifier = Modifier.height(18.dp))

    Text(
      text = "Where shall we start?",
      style = MaterialTheme.typography.displaySmall.copy(fontFamily = EditorialSerifFamily),
      color = MaterialTheme.colorScheme.onBackground,
      textAlign = TextAlign.Center
    )

    Spacer(modifier = Modifier.height(8.dp))

    Text(
      text = if (activeProvider != null) {
        "Connected to ${activeProvider.name}"
      } else {
        "Bring your own key for Ollama, Llama, and more"
      },
      style = MaterialTheme.typography.bodyMedium,
      color = colors.mutedInk,
      textAlign = TextAlign.Center
    )

    Spacer(modifier = Modifier.height(22.dp))

    if (needsKey || activeProvider == null) {
      Surface(
        modifier = Modifier
          .fillMaxWidth()
          .widthIn(max = 460.dp),
        shape = RoundedCornerShape(18.dp),
        color = colors.accentSoft,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Icon(
              imageVector = Icons.Rounded.Key,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp)
            )
            Text(
              text = if (activeProvider != null) "Add your ${activeProvider.name} key" else "Connect your first LLM",
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onBackground
            )
          }
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = "Keys stay encrypted in Android Keystore on this device and talk directly to your provider.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.mutedInk,
            textAlign = TextAlign.Center
          )
          Spacer(modifier = Modifier.height(12.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
              onClick = onSetupProviderKey,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.testTag("welcome_add_key_button")
            ) {
              Text("Configure Key")
            }
          }
        }
      }
      Spacer(modifier = Modifier.height(22.dp))
    }

    // 2x2 starter prompt grid
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .widthIn(max = 520.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      starters.chunked(2).forEach { pair ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          pair.forEach { item ->
            Surface(
              onClick = { onQuickPrompt(item.prompt) },
              modifier = Modifier.weight(1f),
              shape = RoundedCornerShape(16.dp),
              color = MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, colors.border)
            ) {
              Column(modifier = Modifier.padding(14.dp)) {
                Icon(
                  imageVector = item.icon,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                  text = item.title,
                  style = MaterialTheme.typography.titleSmall,
                  color = MaterialTheme.colorScheme.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
            }
          }
        }
      }
    }

    if (!needsKey && activeProvider != null) {
      Spacer(modifier = Modifier.height(14.dp))
      Surface(
        onClick = onOpenSettings,
        shape = RoundedCornerShape(20.dp),
        color = colors.sidebar,
        border = BorderStroke(1.dp, colors.border)
      ) {
        Text(
          text = "Manage Ollama / Llama keys",
          style = MaterialTheme.typography.labelMedium,
          color = colors.mutedInk,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        )
      }
    }
  }
}
