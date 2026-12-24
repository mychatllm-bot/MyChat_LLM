package com.example.ui.components

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.PromptTemplateEntity
import com.example.data.local.SkillEntity
import com.example.ui.theme.keyChatColors

@Composable
fun ChatComposer(
  input: String,
  onInputChange: (String) -> Unit,
  isStreaming: Boolean,
  activeModelLabel: String,
  editingMessagePreview: String?,
  skills: List<SkillEntity> = emptyList(),
  prompts: List<PromptTemplateEntity> = emptyList(),
  attachedSkills: List<SkillEntity> = emptyList(),
  onAttachSkill: (SkillEntity) -> Unit = {},
  onDetachSkill: (String) -> Unit = {},
  onCancelEdit: () -> Unit,
  onSend: () -> Unit,
  onStop: () -> Unit,
  modifier: Modifier = Modifier
) {
  val colors = MaterialTheme.keyChatColors
  val context = LocalContext.current
  var forceShowPicker by remember { mutableStateOf(false) }

  val isSlashMode = input.startsWith("/") && !input.contains('\n') && input.length <= 32
  val showPicker = (isSlashMode || forceShowPicker) && (skills.isNotEmpty() || prompts.isNotEmpty())
  val slashQuery = if (isSlashMode) input.removePrefix("/").trim().lowercase() else ""

  val matchedSkills = remember(skills, slashQuery) {
    skills.filter { sk ->
      sk.enabled && (slashQuery.isEmpty() || sk.slug.lowercase().contains(slashQuery) || sk.name.lowercase().contains(slashQuery))
    }.take(5)
  }
  val matchedPrompts = remember(prompts, slashQuery) {
    prompts.filter { p ->
      slashQuery.isEmpty() || p.title.lowercase().contains(slashQuery) || p.category.lowercase().contains(slashQuery)
    }.take(4)
  }

  val canSend = input.isNotBlank() && !isStreaming
  val buttonColor by animateColorAsState(
    targetValue = when {
      isStreaming -> MaterialTheme.colorScheme.onBackground
      canSend -> MaterialTheme.colorScheme.primary
      else -> colors.border
    },
    label = "send_btn_color"
  )
  val buttonScale by animateFloatAsState(
    targetValue = if (canSend || isStreaming) 1f else 0.94f,
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    label = "send_btn_scale"
  )

  Column(
    modifier = modifier
      .fillMaxWidth()
      .background(MaterialTheme.colorScheme.background)
      .imePadding()
      .navigationBarsPadding()
      .padding(horizontal = 14.dp, vertical = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    // Slash / Skills & Prompts Quick Picker
    AnimatedVisibility(visible = showPicker && (matchedSkills.isNotEmpty() || matchedPrompts.isNotEmpty())) {
      Surface(
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 8.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, colors.border),
        shadowElevation = if (colors.isDark) 0.dp else 3.dp
      ) {
        Column(
          modifier = Modifier
            .heightIn(max = 220.dp)
            .verticalScroll(rememberScrollState())
            .padding(vertical = 6.dp)
        ) {
          if (matchedSkills.isNotEmpty()) {
            Text(
              text = "Skills",
              style = MaterialTheme.typography.labelSmall,
              color = colors.mutedInk,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
            )
            matchedSkills.forEach { sk ->
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable {
                    onAttachSkill(sk)
                    if (isSlashMode) onInputChange("")
                    forceShowPicker = false
                  }
                  .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
              ) {
                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(sk.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                    Text("/${sk.slug}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                  }
                  if (sk.description.isNotBlank()) {
                    Text(sk.description, style = MaterialTheme.typography.labelSmall, color = colors.mutedInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                }
              }
            }
          }
          if (matchedSkills.isNotEmpty() && matchedPrompts.isNotEmpty()) {
            HorizontalDivider(color = colors.border.copy(alpha = 0.6f), modifier = Modifier.padding(vertical = 4.dp))
          }
          if (matchedPrompts.isNotEmpty()) {
            Text(
              text = "Prompt Templates",
              style = MaterialTheme.typography.labelSmall,
              color = colors.mutedInk,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
            )
            matchedPrompts.forEach { p ->
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable {
                    onInputChange(p.content.replace("{{input}}", ""))
                    forceShowPicker = false
                  }
                  .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
              ) {
                Icon(Icons.Rounded.Description, contentDescription = null, tint = colors.mutedInk, modifier = Modifier.size(18.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(p.title, style = MaterialTheme.typography.bodyMedium)
                  Text(p.category, style = MaterialTheme.typography.labelSmall, color = colors.mutedInk)
                }
              }
            }
          }
        }
      }
    }

    // Attached Skill chips
    if (attachedSkills.isNotEmpty()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .padding(bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        attachedSkills.forEach { sk ->
          InputChip(
            selected = true,
            onClick = { onDetachSkill(sk.id) },
            label = { Text("/${sk.slug}") },
            leadingIcon = { Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp)) },
            trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = "Remove ${sk.name}", modifier = Modifier.size(15.dp)) }
          )
        }
      }
    }

    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(26.dp),
      color = colors.composer,
      border = BorderStroke(1.dp, colors.border),
      shadowElevation = if (colors.isDark) 0.dp else 2.dp
    ) {
      Column {
        if (editingMessagePreview != null) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .background(colors.accentSoft.copy(alpha = 0.7f))
              .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
              text = "Editing message",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.weight(1f)
            )
            Box(
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(32.dp)
                .clip(CircleShape)
                .clickable(onClick = onCancelEdit),
              contentAlignment = Alignment.Center
            ) {
              Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Cancel editing",
                tint = colors.mutedInk,
                modifier = Modifier.size(16.dp)
              )
            }
          }
        }

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
          verticalAlignment = Alignment.Bottom
        ) {
          // Skills / Prompts picker button
          if (!isStreaming && (skills.isNotEmpty() || prompts.isNotEmpty())) {
            Box(
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(48.dp)
                .clip(CircleShape)
                .clickable { forceShowPicker = !forceShowPicker }
                .testTag("composer_skills_button"),
              contentAlignment = Alignment.Center
            ) {
              Icon(
                imageVector = Icons.Rounded.AutoFixHigh,
                contentDescription = "Skills & prompts",
                tint = if (showPicker || attachedSkills.isNotEmpty()) MaterialTheme.colorScheme.primary else colors.mutedInk,
                modifier = Modifier.size(20.dp)
              )
            }
          } else {
            Spacer(modifier = Modifier.width(10.dp))
          }

          Box(
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 38.dp, max = 140.dp)
              .padding(vertical = 7.dp),
            contentAlignment = Alignment.CenterStart
          ) {
            if (input.isEmpty()) {
              Text(
                text = "Message $activeModelLabel… (or type /)",
                style = MaterialTheme.typography.bodyLarge,
                color = colors.mutedInk.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
            BasicTextField(
              value = input,
              onValueChange = {
                onInputChange(it)
                if (!it.startsWith("/")) forceShowPicker = false
              },
              modifier = Modifier
                .fillMaxWidth()
                .testTag("chat_input_field"),
              textStyle = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onBackground
              ),
              cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
              keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
              maxLines = 6
            )
          }

          Spacer(modifier = Modifier.width(2.dp))

          // Explicit Paste button
          if (!isStreaming) {
            Box(
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(48.dp)
                .clip(CircleShape)
                .clickable {
                  val pasted = ClipboardHelper.readText(context)
                  if (!pasted.isNullOrEmpty()) {
                    onInputChange(if (input.isEmpty()) pasted else "$input$pasted")
                  } else {
                    Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                  }
                }
                .testTag("composer_paste_button"),
              contentAlignment = Alignment.Center
            ) {
              Icon(
                imageVector = Icons.Rounded.ContentPaste,
                contentDescription = "Paste from clipboard",
                tint = colors.mutedInk,
                modifier = Modifier.size(19.dp)
              )
            }
          }

          // Send / Stop button
          Box(
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .scale(buttonScale)
              .size(48.dp)
              .clip(CircleShape)
              .clickable(enabled = isStreaming || canSend) {
                forceShowPicker = false
                if (isStreaming) onStop() else onSend()
              }
              .testTag(if (isStreaming) "stop_button" else "send_button"),
            contentAlignment = Alignment.Center
          ) {
            Box(
              modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(buttonColor),
              contentAlignment = Alignment.Center
            ) {
              Icon(
                imageVector = if (isStreaming) Icons.Rounded.Stop else Icons.Rounded.ArrowUpward,
                contentDescription = stringResource(
                  if (isStreaming) R.string.cd_stop_generation else R.string.cd_send_message
                ),
                tint = when {
                  isStreaming -> MaterialTheme.colorScheme.background
                  canSend -> MaterialTheme.colorScheme.onPrimary
                  else -> colors.mutedInk
                },
                modifier = Modifier.size(20.dp)
              )
            }
          }
        }
      }
    }

    Row(
      modifier = Modifier.padding(top = 6.dp),
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text(
        text = "Direct connection via your key · AI can make mistakes",
        style = MaterialTheme.typography.labelSmall,
        color = colors.mutedInk.copy(alpha = 0.72f)
      )
    }
  }
}
