package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ConversationEntity
import com.example.data.local.ProviderEntity
import com.example.ui.theme.EditorialSerifFamily
import com.example.ui.theme.keyChatColors
import java.util.Calendar

@Composable
fun SidebarContent(
  conversations: List<ConversationEntity>,
  activeConversationId: String?,
  searchQuery: String,
  activeProvider: ProviderEntity?,
  activeProviderHasKey: Boolean,
  onSearchChange: (String) -> Unit,
  onNewChat: () -> Unit,
  onSelectConversation: (ConversationEntity) -> Unit,
  onRenameConversation: (String, String) -> Unit,
  onDeleteConversation: (String) -> Unit,
  onSaveChatAsSkill: (ConversationEntity) -> Unit = {},
  onOpenSettings: () -> Unit,
  modifier: Modifier = Modifier
) {
  val colors = MaterialTheme.keyChatColors
  var renameTarget by remember { mutableStateOf<ConversationEntity?>(null) }
  var renameDraft by remember { mutableStateOf("") }

  val filtered = remember(conversations, searchQuery) {
    val q = searchQuery.trim().lowercase()
    if (q.isEmpty()) conversations else conversations.filter { it.title.lowercase().contains(q) }
  }
  val grouped = remember(filtered) { groupConversationsByDate(filtered) }

  Column(
    modifier = modifier
      .fillMaxHeight()
      .width(304.dp)
      .background(colors.sidebar)
      .statusBarsPadding()
      .navigationBarsPadding()
  ) {
    // Header brand + New chat action
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Text(
        text = stringResource(R.string.app_name),
        style = MaterialTheme.typography.headlineMedium.copy(
          fontFamily = EditorialSerifFamily,
          fontWeight = FontWeight.Medium
        ),
        color = MaterialTheme.colorScheme.onBackground
      )
      IconButton(
        onClick = onNewChat,
        modifier = Modifier.testTag("sidebar_new_chat_button")
      ) {
        Icon(
          imageVector = Icons.Rounded.Add,
          contentDescription = stringResource(R.string.cd_new_chat),
          tint = MaterialTheme.colorScheme.onBackground
        )
      }
    }

    // Search input pill
    Surface(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 6.dp),
      shape = RoundedCornerShape(14.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, colors.border)
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 12.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Icon(
          imageVector = Icons.Rounded.Search,
          contentDescription = null,
          tint = colors.mutedInk,
          modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(
          modifier = Modifier
            .weight(1f)
            .padding(vertical = 10.dp),
          contentAlignment = Alignment.CenterStart
        ) {
          if (searchQuery.isEmpty()) {
            Text(
              text = "Search chats…",
              style = MaterialTheme.typography.bodyMedium,
              color = colors.mutedInk
            )
          }
          BasicTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
              color = MaterialTheme.colorScheme.onSurface
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("sidebar_search_input")
          )
        }
        if (searchQuery.isNotEmpty()) {
          IconButton(onClick = { onSearchChange("") }) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = stringResource(R.string.cd_clear_search),
              tint = colors.mutedInk,
              modifier = Modifier.size(16.dp)
            )
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(6.dp))

    // Grouped history list
    LazyColumn(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
        .padding(horizontal = 10.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
      if (grouped.isEmpty()) {
        item {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally
          ) {
            Text(
              text = if (searchQuery.isBlank()) "No conversations yet" else "No matching chats",
              style = MaterialTheme.typography.bodyMedium,
              color = colors.mutedInk
            )
          }
        }
      } else {
        grouped.forEach { (sectionLabel, items) ->
          item(key = "hdr_$sectionLabel") {
            Text(
              text = sectionLabel,
              style = MaterialTheme.typography.labelSmall,
              color = colors.mutedInk,
              modifier = Modifier.padding(start = 10.dp, top = 14.dp, bottom = 4.dp)
            )
          }
          items(items, key = { it.id }) { conv ->
            val selected = conv.id == activeConversationId
            var menuExpanded by remember { mutableStateOf(false) }

            Surface(
              modifier = Modifier
                .fillMaxWidth()
                .testTag("conversation_item_${conv.id}"),
              shape = RoundedCornerShape(12.dp),
              color = if (selected) colors.userBubble else colors.sidebar
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { onSelectConversation(conv) }
                  .padding(start = 12.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  text = conv.title,
                  style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                  ),
                  color = MaterialTheme.colorScheme.onBackground,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 12.dp)
                )
                Box {
                  IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                      imageVector = Icons.Rounded.MoreVert,
                      contentDescription = "Chat options",
                      tint = colors.mutedInk,
                      modifier = Modifier.size(18.dp)
                    )
                  }
                  DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                  ) {
                    DropdownMenuItem(
                      text = { Text("Save chat as Skill") },
                      leadingIcon = { Icon(Icons.Rounded.AutoFixHigh, contentDescription = null) },
                      onClick = {
                        menuExpanded = false
                        onSaveChatAsSkill(conv)
                      }
                    )
                    DropdownMenuItem(
                      text = { Text("Rename") },
                      leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                      onClick = {
                        menuExpanded = false
                        renameTarget = conv
                        renameDraft = conv.title
                      }
                    )
                    DropdownMenuItem(
                      text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                      leadingIcon = {
                        Icon(
                          Icons.Rounded.DeleteOutline,
                          contentDescription = null,
                          tint = MaterialTheme.colorScheme.error
                        )
                      },
                      onClick = {
                        menuExpanded = false
                        onDeleteConversation(conv.id)
                      }
                    )
                  }
                }
              }
            }
          }
        }
      }
    }

    HorizontalDivider(color = colors.border)

    // Bottom active provider & Settings shortcut
    val needsKey = activeProvider != null && activeProvider.requiresApiKey && !activeProviderHasKey
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clickable(onClick = onOpenSettings)
        .padding(horizontal = 16.dp, vertical = 14.dp)
        .testTag("sidebar_settings_button"),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Box(
        modifier = Modifier
          .size(36.dp)
          .clip(CircleShape)
          .background(if (needsKey) colors.accentSoft else colors.successSoft),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.Rounded.Key,
          contentDescription = null,
          tint = if (needsKey) MaterialTheme.colorScheme.primary else colors.success,
          modifier = Modifier.size(18.dp)
        )
      }
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "Settings",
          style = MaterialTheme.typography.titleSmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = when {
            activeProvider == null -> "Connect a provider"
            needsKey -> "${activeProvider.name} · key needed"
            else -> activeProvider.name
          },
          style = MaterialTheme.typography.labelSmall,
          color = if (needsKey) MaterialTheme.colorScheme.primary else colors.mutedInk,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
      Icon(
        imageVector = Icons.Rounded.Settings,
        contentDescription = stringResource(R.string.cd_settings),
        tint = colors.mutedInk,
        modifier = Modifier.size(20.dp)
      )
    }
  }

  renameTarget?.let { target ->
    AlertDialog(
      onDismissRequest = { renameTarget = null },
      title = { Text("Rename chat") },
      text = {
        OutlinedTextField(
          value = renameDraft,
          onValueChange = { renameDraft = it },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            onRenameConversation(target.id, renameDraft)
            renameTarget = null
          }
        ) {
          Text("Save")
        }
      },
      dismissButton = {
        TextButton(onClick = { renameTarget = null }) {
          Text("Cancel")
        }
      }
    )
  }
}

private fun groupConversationsByDate(
  conversations: List<ConversationEntity>
): List<Pair<String, List<ConversationEntity>>> {
  if (conversations.isEmpty()) return emptyList()
  val cal = Calendar.getInstance()
  cal.set(Calendar.HOUR_OF_DAY, 0)
  cal.set(Calendar.MINUTE, 0)
  cal.set(Calendar.SECOND, 0)
  cal.set(Calendar.MILLISECOND, 0)
  val startOfToday = cal.timeInMillis
  val dayMs = 24L * 60L * 60L * 1000L
  val startOfYesterday = startOfToday - dayMs
  val startOfWeek = startOfToday - 7L * dayMs

  val today = mutableListOf<ConversationEntity>()
  val yesterday = mutableListOf<ConversationEntity>()
  val week = mutableListOf<ConversationEntity>()
  val older = mutableListOf<ConversationEntity>()

  conversations.forEach { c ->
    when {
      c.updatedAt >= startOfToday -> today.add(c)
      c.updatedAt >= startOfYesterday -> yesterday.add(c)
      c.updatedAt >= startOfWeek -> week.add(c)
      else -> older.add(c)
    }
  }

  return buildList {
    if (today.isNotEmpty()) add("Today" to today)
    if (yesterday.isNotEmpty()) add("Yesterday" to yesterday)
    if (week.isNotEmpty()) add("Previous 7 days" to week)
    if (older.isNotEmpty()) add("Older" to older)
  }
}
