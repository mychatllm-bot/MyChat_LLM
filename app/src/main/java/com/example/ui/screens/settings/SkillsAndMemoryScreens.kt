package com.example.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.MemoryEntity
import com.example.data.local.SkillEntity
import com.example.data.local.UserSettings
import com.example.data.remote.SkillCodec
import com.example.data.remote.SlugHelper
import com.example.ui.theme.keyChatColors

@Composable
fun ManageSkillsContent(
  skills: List<SkillEntity>,
  settings: UserSettings,
  onToggleAutoInject: (Boolean) -> Unit,
  onNewSkill: () -> Unit,
  onEditSkill: (SkillEntity) -> Unit,
  onToggleSkill: (String, Boolean) -> Unit,
  onToggleAlwaysActive: (SkillEntity, Boolean) -> Unit,
  onDeleteSkill: (String) -> Unit,
  onAttachSkillToChat: (SkillEntity) -> Unit,
  onImportSkillsText: (String, String, String) -> Unit,
  onImportSkillsUrl: (String, (String?) -> Unit) -> Unit,
  onExportAllJson: () -> String
) {
  val context = LocalContext.current
  val colors = MaterialTheme.keyChatColors
  var query by remember { mutableStateOf("") }
  var filter by remember { mutableStateOf("all") } // all | always | chat | imported
  var showImport by remember { mutableStateOf(false) }

  WorkspaceCard(title = "Skill Behavior") {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text("Auto-apply Always-On skills", style = MaterialTheme.typography.bodyMedium)
        Text("Include enabled Always-On skills in every chat turn", style = MaterialTheme.typography.labelSmall, color = colors.mutedInk)
      }
      Switch(checked = settings.skillsAutoInjectEnabled, onCheckedChange = onToggleAutoInject)
    }
    Spacer(modifier = Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      Button(onClick = onNewSkill, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f).testTag("new_skill_button")) {
        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("Create Skill")
      }
      OutlinedButton(onClick = { showImport = true }, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f).testTag("import_skills_button")) {
        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("Import")
      }
    }
    if (skills.isNotEmpty()) {
      Spacer(modifier = Modifier.height(6.dp))
      TextButton(
        onClick = { sharePlainText(context, "Export Mychat LLM Skills", onExportAllJson()) },
        modifier = Modifier.fillMaxWidth()
      ) {
        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Export all skills (JSON)")
      }
    }
  }

  OutlinedTextField(
    value = query,
    onValueChange = { query = it },
    placeholder = { Text("Search skills by name, /slug, or tag…") },
    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
    singleLine = true,
    shape = RoundedCornerShape(14.dp),
    modifier = Modifier.fillMaxWidth()
  )

  Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    listOf("all" to "All (${skills.size})", "always" to "Always-On", "chat" to "From Chat", "imported" to "Imported").forEach { (id, label) ->
      FilterChip(selected = filter == id, onClick = { filter = id }, label = { Text(label) })
    }
  }

  val filtered = remember(skills, query, filter) {
    val q = query.trim().lowercase()
    skills.filter { sk ->
      val matchFilter = when (filter) {
        "always" -> sk.alwaysActive
        "chat" -> sk.source == "chat"
        "imported" -> sk.source in setOf("file", "url", "clipboard")
        else -> true
      }
      val matchQuery = q.isEmpty() || sk.name.lowercase().contains(q) || sk.slug.lowercase().contains(q) || sk.tags.lowercase().contains(q) || sk.description.lowercase().contains(q)
      matchFilter && matchQuery
    }
  }

  if (filtered.isEmpty()) {
    EmptyWorkspaceCard(
      title = "No matching skills",
      description = "Create a custom skill, turn any chat reply into a skill, or import SKILL.md / JSON from a file, clipboard, or GitHub URL."
    )
  } else {
    filtered.forEach { skill ->
      Surface(
        onClick = { onEditSkill(skill) },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (skill.alwaysActive && skill.enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else colors.border),
        modifier = Modifier.fillMaxWidth().testTag("skill_card_${skill.slug}")
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(skill.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Surface(shape = RoundedCornerShape(6.dp), color = colors.accentSoft) {
                  Text(
                    "/${skill.slug}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                  )
                }
              }
              if (skill.description.isNotBlank()) {
                Text(skill.description, style = MaterialTheme.typography.bodySmall, color = colors.mutedInk, maxLines = 2, overflow = TextOverflow.Ellipsis)
              }
            }
            Switch(checked = skill.enabled, onCheckedChange = { onToggleSkill(skill.id, it) })
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            FilterChip(
              selected = skill.alwaysActive,
              onClick = { onToggleAlwaysActive(skill, !skill.alwaysActive) },
              label = { Text(if (skill.alwaysActive) "Always-On" else "Slash /attach") }
            )
            Row {
              IconButton(onClick = { onAttachSkillToChat(skill) }) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Use skill in chat", tint = MaterialTheme.colorScheme.primary)
              }
              IconButton(onClick = { sharePlainText(context, "${skill.name} SKILL.md", SkillCodec.toMarkdown(skill)) }) {
                Icon(Icons.Rounded.Share, contentDescription = "Share SKILL.md", tint = colors.mutedInk)
              }
              IconButton(onClick = { onDeleteSkill(skill.id) }) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete skill", tint = MaterialTheme.colorScheme.error)
              }
            }
          }
        }
      }
    }
  }

  if (showImport) {
    UniversalImportDialog(
      title = "Import Skills",
      hint = "Supports SKILL.md (YAML frontmatter), JSON skill packs, or plain Markdown instructions from anywhere.",
      pastePlaceholder = "---\nname: SQL Tuner\nslug: sql-tuner\ndescription: Optimize queries\n---\nReview SQL queries for missing indexes…",
      urlPlaceholder = "https://github.com/user/repo/blob/main/SKILL.md",
      showTitleField = true,
      titleFieldLabel = "Fallback name (optional)",
      onImportText = { title, text, source -> onImportSkillsText(text, source, title) },
      onImportUrl = onImportSkillsUrl,
      onDismiss = { showImport = false }
    )
  }
}

@Composable
fun SkillDraftDialog(
  draft: SkillDraft,
  onSave: (SkillDraft) -> Unit,
  onDismiss: () -> Unit
) {
  var name by remember(draft) { mutableStateOf(draft.name) }
  var slug by remember(draft) { mutableStateOf(draft.slug) }
  var description by remember(draft) { mutableStateOf(draft.description) }
  var instructions by remember(draft) { mutableStateOf(draft.instructions) }
  var tags by remember(draft) { mutableStateOf(draft.tags) }
  var alwaysActive by remember(draft) { mutableStateOf(draft.alwaysActive) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (draft.existingId == null) (if (draft.source == "chat") "Save as Skill" else "Create Skill") else "Edit Skill") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        OutlinedTextField(
          value = name,
          onValueChange = {
            name = it.take(60)
            if (draft.existingId == null) slug = SlugHelper.toSlug(it)
          },
          label = { Text("Skill name") },
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("skill_name_input")
        )
        OutlinedTextField(
          value = slug,
          onValueChange = { slug = SlugHelper.toSlug(it) },
          label = { Text("Slash command") },
          prefix = { Text("/") },
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
          value = description,
          onValueChange = { description = it.take(240) },
          label = { Text("Short description") },
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
          value = instructions,
          onValueChange = { instructions = it.take(16_000) },
          label = { Text("Skill instructions") },
          minLines = 4,
          maxLines = 8,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("skill_instructions_input")
        )
        OutlinedTextField(
          value = tags,
          onValueChange = { tags = it.take(120) },
          label = { Text("Tags (comma separated)") },
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth()
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Always active", style = MaterialTheme.typography.bodyMedium)
            Text("Auto-inject into every prompt when enabled", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.keyChatColors.mutedInk)
          }
          Switch(checked = alwaysActive, onCheckedChange = { alwaysActive = it })
        }
      }
    },
    confirmButton = {
      Button(
        enabled = name.isNotBlank() && instructions.isNotBlank(),
        onClick = {
          onSave(
            draft.copy(
              name = name.trim(),
              slug = SlugHelper.toSlug(slug.ifBlank { name }),
              description = description.trim(),
              instructions = instructions.trim(),
              tags = tags.trim(),
              alwaysActive = alwaysActive
            )
          )
        },
        modifier = Modifier.testTag("save_skill_confirm")
      ) { Text("Save Skill") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
  )
}

@Composable
fun ManageMemoryContent(
  memories: List<MemoryEntity>,
  settings: UserSettings,
  onToggleMemoryEnabled: (Boolean) -> Unit,
  onSaveMemory: (String?, String, String, Boolean, String) -> Unit,
  onToggleMemory: (String, Boolean) -> Unit,
  onDeleteMemory: (String) -> Unit,
  onClearMemories: () -> Unit,
  onImportText: (String, String) -> Unit,
  onImportUrl: (String, (String?) -> Unit) -> Unit,
  onExportJson: () -> String,
  onExportMarkdown: () -> String
) {
  val context = LocalContext.current
  val colors = MaterialTheme.keyChatColors
  var editTarget by remember { mutableStateOf<MemoryEntity?>(null) }
  var showAdd by remember { mutableStateOf(false) }
  var showImport by remember { mutableStateOf(false) }
  var showClearConfirm by remember { mutableStateOf(false) }

  WorkspaceCard(title = "Memory Controls") {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text("Use saved memory in chats", style = MaterialTheme.typography.bodyMedium)
        Text("Enabled memories are injected into the system prompt on this device", style = MaterialTheme.typography.labelSmall, color = colors.mutedInk)
      }
      Switch(checked = settings.memoryEnabled, onCheckedChange = onToggleMemoryEnabled)
    }
    Spacer(modifier = Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      Button(onClick = { showAdd = true }, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f).testTag("add_memory_button")) {
        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("Add")
      }
      OutlinedButton(onClick = { showImport = true }, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f).testTag("import_memory_button")) {
        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("Import")
      }
    }
    if (memories.isNotEmpty()) {
      Spacer(modifier = Modifier.height(6.dp))
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(onClick = { sharePlainText(context, "Memory Export (JSON)", onExportJson()) }) {
          Text("Export JSON")
        }
        TextButton(onClick = { sharePlainText(context, "Memory Export (Markdown)", onExportMarkdown()) }) {
          Text("Export MD")
        }
        TextButton(onClick = { showClearConfirm = true }) {
          Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Clear", color = MaterialTheme.colorScheme.error)
        }
      }
    }
  }

  if (memories.isEmpty()) {
    EmptyWorkspaceCard(
      title = "No memories saved yet",
      description = "Add personal facts/preferences, tap \"Save to Memory\" on any AI reply, or import memory exports (JSON, Markdown bullets, or plain lines)."
    )
  } else {
    memories.forEach { mem ->
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Surface(shape = RoundedCornerShape(6.dp), color = colors.accentSoft) {
              Text(
                text = mem.category.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
              )
            }
            Text(mem.content, style = MaterialTheme.typography.bodyMedium)
          }
          IconButton(onClick = { editTarget = mem }) {
            Icon(Icons.Rounded.Edit, contentDescription = "Edit memory", tint = colors.mutedInk, modifier = Modifier.size(18.dp))
          }
          Switch(checked = mem.enabled, onCheckedChange = { onToggleMemory(mem.id, it) })
          IconButton(onClick = { onDeleteMemory(mem.id) }) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete memory", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
          }
        }
      }
    }
  }

  if (showAdd || editTarget != null) {
    val existing = editTarget
    MemoryEditDialog(
      initialContent = existing?.content.orEmpty(),
      initialCategory = existing?.category ?: "preference",
      onSave = { content, category ->
        onSaveMemory(existing?.id, content, category, existing?.enabled ?: true, existing?.source ?: "manual")
        showAdd = false
        editTarget = null
      },
      onDismiss = { showAdd = false; editTarget = null }
    )
  }

  if (showImport) {
    UniversalImportDialog(
      title = "Import Memory",
      hint = "Import from JSON arrays/objects (ChatGPT, Claude, OpenWebUI exports), Markdown bullet lists, or one fact per line.",
      pastePlaceholder = "- I prefer concise Kotlin examples\n- My server runs Ollama on Tailscale",
      urlPlaceholder = "https://example.com/memories.json",
      onImportText = { _, text, source -> onImportText(text, source) },
      onImportUrl = onImportUrl,
      onDismiss = { showImport = false }
    )
  }

  if (showClearConfirm) {
    AlertDialog(
      onDismissRequest = { showClearConfirm = false },
      title = { Text("Clear all memories?") },
      text = { Text("This deletes all saved memory items from this device.") },
      confirmButton = {
        TextButton(onClick = { showClearConfirm = false; onClearMemories() }) {
          Text("Clear all", color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = { TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") } }
    )
  }
}

@Composable
fun MemoryEditDialog(
  initialContent: String,
  initialCategory: String = "preference",
  title: String = "Save to Memory",
  onSave: (String, String) -> Unit,
  onDismiss: () -> Unit
) {
  var content by remember(initialContent) { mutableStateOf(initialContent) }
  var category by remember(initialCategory) { mutableStateOf(initialCategory) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf("preference", "profile", "project", "fact").forEach { cat ->
            FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat.replaceFirstChar { it.uppercase() }) })
          }
        }
        OutlinedTextField(
          value = content,
          onValueChange = { content = it.take(1_000) },
          label = { Text("Memory fact or preference") },
          minLines = 3,
          maxLines = 6,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("memory_content_input")
        )
      }
    },
    confirmButton = {
      Button(enabled = content.isNotBlank(), onClick = { onSave(content.trim(), category) }) {
        Text("Save")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
  )
}
