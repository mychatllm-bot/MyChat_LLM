package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.MessageEntity
import com.example.data.remote.ThinkTagParser
import com.example.ui.theme.keyChatColors
import kotlinx.coroutines.delay

@Composable
fun UserMessageBubble(
  message: MessageEntity,
  onEdit: () -> Unit,
  modifier: Modifier = Modifier
) {
  val colors = MaterialTheme.keyChatColors
  val context = LocalContext.current
  var copied by remember { mutableStateOf(false) }

  LaunchedEffect(copied) {
    if (copied) {
      delay(1500)
      copied = false
    }
  }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 6.dp),
    horizontalAlignment = Alignment.End
  ) {
    Surface(
      shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp),
      color = colors.userBubble,
      modifier = Modifier.widthIn(max = 310.dp)
    ) {
      SelectionContainer {
        Text(
          text = message.content,
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onBackground,
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )
      }
    }
    Row(
      modifier = Modifier.padding(top = 2.dp),
      horizontalArrangement = Arrangement.spacedBy(0.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      IconButton(
        onClick = {
          if (ClipboardHelper.copyText(context, "message", message.content)) {
            copied = true
          }
        },
        modifier = Modifier.testTag("copy_user_message")
      ) {
        Icon(
          imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
          contentDescription = stringResource(R.string.cd_copy_message),
          tint = if (copied) colors.success else colors.mutedInk.copy(alpha = 0.7f),
          modifier = Modifier.size(16.dp)
        )
      }
      IconButton(
        onClick = onEdit,
        modifier = Modifier.testTag("edit_user_message")
      ) {
        Icon(
          imageVector = Icons.Rounded.Edit,
          contentDescription = stringResource(R.string.cd_edit_message),
          tint = colors.mutedInk.copy(alpha = 0.7f),
          modifier = Modifier.size(16.dp)
        )
      }
    }
  }
}

@Composable
fun AssistantMessageBlock(
  message: MessageEntity,
  isStreaming: Boolean,
  isLastAssistant: Boolean,
  onRegenerate: () -> Unit,
  onReport: (String) -> Unit,
  onOpenSettings: () -> Unit,
  onSaveAsSkill: (String) -> Unit = {},
  onSaveToMemory: (String) -> Unit = {},
  modifier: Modifier = Modifier
) {
  val colors = MaterialTheme.keyChatColors
  val context = LocalContext.current
  var copied by remember { mutableStateOf(false) }
  var showReportDialog by remember { mutableStateOf(false) }
  var selectedReason by remember { mutableStateOf("Harmful or unsafe") }

  LaunchedEffect(copied) {
    if (copied) {
      delay(1500)
      copied = false
    }
  }

  val parsedInline = remember(message.content) { ThinkTagParser.split(message.content) }
  val combinedThinking = remember(message.thinking, parsedInline.thinking) {
    listOf(message.thinking.trim(), parsedInline.thinking.trim())
      .filter { it.isNotEmpty() }
      .joinToString("\n\n")
  }
  val answerText = parsedInline.answer

  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 10.dp)
  ) {
    // Editorial avatar + model header row (Claude/ChatGPT style)
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.padding(bottom = 8.dp)
    ) {
      Box(
        modifier = Modifier
          .size(26.dp)
          .clip(CircleShape)
          .background(if (message.isError) colors.errorSoft else colors.accentSoft),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = if (message.isError) Icons.Rounded.ErrorOutline else Icons.Rounded.AutoAwesome,
          contentDescription = null,
          tint = if (message.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(14.dp)
        )
      }
      Text(
        text = message.modelId.ifBlank { message.providerName.ifBlank { "Assistant" } },
        style = MaterialTheme.typography.labelMedium,
        color = colors.mutedInk,
        maxLines = 1
      )
    }

    if (message.isError) {
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.errorSoft,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(14.dp)) {
          Text(
            text = message.content,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error
          )
          Spacer(modifier = Modifier.height(6.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onRegenerate) {
              Text("Retry")
            }
            TextButton(onClick = onOpenSettings) {
              Text("Check API Key")
            }
          }
        }
      }
    } else {
      if (combinedThinking.isNotBlank()) {
        ThinkingAccordion(
          thinking = combinedThinking,
          isStreaming = isStreaming && answerText.isBlank(),
          modifier = Modifier.padding(bottom = 10.dp)
        )
      }

      if (isStreaming && answerText.isBlank() && combinedThinking.isBlank()) {
        StreamingPulseDots()
      } else {
        MarkdownText(
          text = answerText,
          showCursor = isStreaming
        )
      }

      if (!isStreaming && answerText.isNotBlank()) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          IconButton(
            onClick = {
              if (ClipboardHelper.copyText(context, "assistant_reply", answerText)) {
                copied = true
              }
            },
            modifier = Modifier.testTag("copy_assistant_message")
          ) {
            Icon(
              imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
              contentDescription = stringResource(R.string.cd_copy_message),
              tint = if (copied) colors.success else colors.mutedInk,
              modifier = Modifier.size(17.dp)
            )
          }
          if (isLastAssistant) {
            IconButton(
              onClick = onRegenerate,
              modifier = Modifier.testTag("regenerate_button")
            ) {
              Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = stringResource(R.string.cd_regenerate),
                tint = colors.mutedInk,
                modifier = Modifier.size(18.dp)
              )
            }
          }
          IconButton(
            onClick = { onSaveAsSkill(answerText) },
            modifier = Modifier.testTag("save_reply_as_skill")
          ) {
            Icon(
              imageVector = Icons.Rounded.AutoFixHigh,
              contentDescription = "Save reply as Skill",
              tint = colors.mutedInk,
              modifier = Modifier.size(17.dp)
            )
          }
          IconButton(
            onClick = { onSaveToMemory(answerText) },
            modifier = Modifier.testTag("save_reply_to_memory")
          ) {
            Icon(
              imageVector = Icons.Rounded.Psychology,
              contentDescription = "Save reply to Memory",
              tint = colors.mutedInk,
              modifier = Modifier.size(17.dp)
            )
          }
          IconButton(
            onClick = { showReportDialog = true },
            modifier = Modifier.testTag("report_assistant_message")
          ) {
            Icon(
              imageVector = androidx.compose.material.icons.Icons.Rounded.Flag,
              contentDescription = "Report AI response",
              tint = colors.mutedInk.copy(alpha = 0.8f),
              modifier = Modifier.size(17.dp)
            )
          }
          Spacer(modifier = Modifier.weight(1f))
          val metaParts = buildList {
            if (message.durationMs > 0L) {
              val secs = message.durationMs / 1000.0
              add(if (secs >= 10) "${secs.toInt()}s" else String.format("%.1fs", secs))
            }
            if (message.tokenCount > 0) {
              add("${message.tokenCount} tok")
            }
          }
          if (metaParts.isNotEmpty()) {
            Text(
              text = metaParts.joinToString(" · "),
              style = MaterialTheme.typography.labelSmall,
              color = colors.mutedInk.copy(alpha = 0.75f)
            )
          }
        }
      }
    }
  }

  if (showReportDialog) {
    val reasons = listOf(
      "Harmful or unsafe",
      "Hate or harassment",
      "Inaccurate or misleading",
      "Privacy concern",
      "Other"
    )
    androidx.compose.material3.AlertDialog(
      onDismissRequest = { showReportDialog = false },
      title = { Text("Report AI response") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = "Flagging removes this AI-generated message from your local chat. Because Mychat LLM connects directly to your chosen provider (${message.providerName.ifBlank { "external LLM" }}), no copy is sent to the app developer.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.mutedInk
          )
          Spacer(modifier = Modifier.height(8.dp))
          reasons.forEach { reason ->
            androidx.compose.foundation.layout.Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(if (selectedReason == reason) colors.accentSoft else androidx.compose.ui.graphics.Color.Transparent)
                .padding(horizontal = 4.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              androidx.compose.material3.RadioButton(
                selected = selectedReason == reason,
                onClick = { selectedReason = reason }
              )
              Text(
                text = reason,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(end = 8.dp)
              )
            }
          }
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            showReportDialog = false
            onReport(selectedReason)
          }
        ) {
          Text("Flag & remove", color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(onClick = { showReportDialog = false }) {
          Text("Cancel")
        }
      }
    )
  }
}

@Composable
private fun StreamingPulseDots() {
  val transition = rememberInfiniteTransition(label = "pulse")
  val a1 by transition.animateFloat(
    initialValue = 0.25f, targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(550), RepeatMode.Reverse),
    label = "d1"
  )
  val a2 by transition.animateFloat(
    initialValue = 0.25f, targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(550, delayMillis = 150), RepeatMode.Reverse),
    label = "d2"
  )
  val a3 by transition.animateFloat(
    initialValue = 0.25f, targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(550, delayMillis = 300), RepeatMode.Reverse),
    label = "d3"
  )

  Row(
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.padding(vertical = 8.dp)
  ) {
    listOf(a1, a2, a3).forEach { alphaVal ->
      Box(
        modifier = Modifier
          .size(7.dp)
          .alpha(alphaVal)
          .clip(CircleShape)
          .background(MaterialTheme.colorScheme.primary)
      )
    }
  }
}
