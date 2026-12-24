package com.example.ui.screens.settings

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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.KnowledgeDocEntity
import com.example.data.local.PipelineStepEntity
import com.example.data.local.PromptTemplateEntity
import com.example.data.local.UserSettings
import com.example.ui.theme.keyChatColors

@Composable
fun ManageKnowledgeContent(
  docs: List<KnowledgeDocEntity>,
  settings: UserSettings,
  onToggleKnowledgeEnabled: (Boolean) -> Unit,
  onAddKnowledgeText: (String, String, String) -> Unit,
  onImportKnowledgeUrl: (String, (String?) -> Unit) -> Unit,
  onToggleDoc: (String, Boolean) -> Unit,
  onDeleteDoc: (String) -> Unit
) {
  val colors = MaterialTheme.keyChatColors
  var showImport by remember { mutableStateOf(false) }
  var previewDoc by remember { mutableStateOf<KnowledgeDocEntity?>(null) }

  WorkspaceCard(title = "Local Knowledge Base (RAG-lite)") {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text("Search knowledge on send", style = MaterialTheme.typography.bodyMedium)
        Text("Matches top passages by keyword overlap & injects them into context", style = MaterialTheme.typography.labelSmall, color = colors.mutedInk)
      }
      Switch(checked = settings.knowledgeEnabled, onCheckedChange = onToggleKnowledgeEnabled)
    }
    Spacer(modifier = Modifier.height(10.dp))
    Button(
      onClick = { showImport = true },
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth().testTag("add_knowledge_button")
    ) {
      Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.width(6.dp))
      Text("Add Document (Paste / File / URL)")
    }
  }

  if (docs.isEmpty()) {
    EmptyWorkspaceCard(
      title = "No knowledge documents",
      description = "Add notes, Markdown docs, JSON specs, or public HTTPS webpages so the model can answer using your reference material."
    )
  } else {
    docs.forEach { doc ->
      Surface(
        onClick = { previewDoc = doc },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(doc.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
              text = "${doc.charCount} chars · ${doc.source}",
              style = MaterialTheme.typography.labelSmall,
              color = colors.mutedInk
            )
            Text(
              text = doc.content.take(120).replace("\n", " "),
              style = MaterialTheme.typography.bodySmall,
              color = colors.mutedInk,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis
            )
          }
          Switch(checked = doc.enabled, onCheckedChange = { onToggleDoc(doc.id, it) })
          IconButton(onClick = { onDeleteDoc(doc.id) }) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete document", tint = MaterialTheme.colorScheme.error)
          }
        }
      }
    }
  }

  if (showImport) {
    UniversalImportDialog(
      title = "Add Knowledge Document",
      hint = "Import Markdown, TXT, JSON, CSV, or webpage text locally. Zero storage permissions required.",
      pastePlaceholder = "Paste reference notes, docs, or meeting transcripts…",
      urlPlaceholder = "https://example.com/docs/guide.md",
      showTitleField = true,
      titleFieldLabel = "Document title",
      onImportText = { title, text, source -> onAddKnowledgeText(title, text, source) },
      onImportUrl = onImportKnowledgeUrl,
      onDismiss = { showImport = false }
    )
  }

  previewDoc?.let { doc ->
    AlertDialog(
      onDismissRequest = { previewDoc = null },
      title = { Text(doc.title) },
      text = {
        Text(
          text = doc.content.take(4000),
          style = MaterialTheme.typography.bodySmall,
          modifier = Modifier.verticalScroll(rememberScrollState())
        )
      },
      confirmButton = { TextButton(onClick = { previewDoc = null }) { Text("Close") } }
    )
  }
}

@Composable
fun ManagePromptsContent(
  prompts: List<PromptTemplateEntity>,
  onSavePrompt: (String?, String, String, String, String) -> Unit,
  onDeletePrompt: (String) -> Unit,
  onUsePrompt: (String) -> Unit,
  onImportPromptsText: (String) -> Unit,
  onExportPromptsJson: () -> String
) {
  val context = LocalContext.current
  val colors = MaterialTheme.keyChatColors
  var query by remember { mutableStateOf("") }
  var selectedCat by remember { mutableStateOf("All") }
  var showAdd by remember { mutableStateOf(false) }
  var editTarget by remember { mutableStateOf<PromptTemplateEntity?>(null) }
  var showImport by remember { mutableStateOf(false) }

  val categories = remember(prompts) {
    listOf("All") + prompts.map { it.category }.filter { it.isNotBlank() }.distinct().sorted()
  }

  Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
    Button(onClick = { showAdd = true }, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f).testTag("add_prompt_button")) {
      Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.width(4.dp))
      Text("New Prompt")
    }
    OutlinedButton(onClick = { showImport = true }, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f)) {
      Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.width(4.dp))
      Text("Import")
    }
  }

  if (prompts.isNotEmpty()) {
    TextButton(
      onClick = { sharePlainText(context, "Prompt Library JSON", onExportPromptsJson()) },
      modifier = Modifier.fillMaxWidth()
    ) {
      Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
      Spacer(modifier = Modifier.width(6.dp))
      Text("Export prompt library (JSON)")
    }
  }

  OutlinedTextField(
    value = query,
    onValueChange = { query = it },
    placeholder = { Text("Search prompt templates…") },
    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
    singleLine = true,
    shape = RoundedCornerShape(14.dp),
    modifier = Modifier.fillMaxWidth()
  )

  Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    categories.forEach { cat ->
      FilterChip(selected = selectedCat == cat, onClick = { selectedCat = cat }, label = { Text(cat) })
    }
  }

  val filtered = remember(prompts, query, selectedCat) {
    val q = query.trim().lowercase()
    prompts.filter { p ->
      (selectedCat == "All" || p.category == selectedCat) &&
        (q.isEmpty() || p.title.lowercase().contains(q) || p.content.lowercase().contains(q) || p.description.lowercase().contains(q))
    }
  }

  if (filtered.isEmpty()) {
    EmptyWorkspaceCard("No prompt templates", "Create reusable templates using {{input}} placeholders and launch them straight into chat.")
  } else {
    filtered.forEach { prompt ->
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(prompt.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Surface(shape = RoundedCornerShape(6.dp), color = colors.accentSoft) {
              Text(prompt.category, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
            }
          }
          if (prompt.description.isNotBlank()) {
            Text(prompt.description, style = MaterialTheme.typography.bodySmall, color = colors.mutedInk)
          }
          Text(prompt.content, style = MaterialTheme.typography.bodySmall, color = colors.mutedInk, maxLines = 3, overflow = TextOverflow.Ellipsis)
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { onUsePrompt(prompt.content.replace("{{input}}", "")) }) {
              Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Use in chat")
            }
            IconButton(onClick = { editTarget = prompt }) {
              Icon(Icons.Rounded.Edit, contentDescription = "Edit prompt", tint = colors.mutedInk, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = { onDeletePrompt(prompt.id) }) {
              Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete prompt", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
            }
          }
        }
      }
    }
  }

  if (showAdd || editTarget != null) {
    val existing = editTarget
    var title by remember(existing) { mutableStateOf(existing?.title.orEmpty()) }
    var category by remember(existing) { mutableStateOf(existing?.category ?: "General") }
    var description by remember(existing) { mutableStateOf(existing?.description.orEmpty()) }
    var content by remember(existing) { mutableStateOf(existing?.content.orEmpty()) }
    AlertDialog(
      onDismissRequest = { showAdd = false; editTarget = null },
      title = { Text(if (existing == null) "New Prompt Template" else "Edit Prompt") },
      text = {
        Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = title, onValueChange = { title = it.take(60) }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = category, onValueChange = { category = it.take(30) }, label = { Text("Category") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = description, onValueChange = { description = it.take(200) }, label = { Text("Description (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = content, onValueChange = { content = it.take(8_000) }, label = { Text("Prompt text (use {{input}})") }, minLines = 4, maxLines = 8, modifier = Modifier.fillMaxWidth())
        }
      },
      confirmButton = {
        Button(
          enabled = title.isNotBlank() && content.isNotBlank(),
          onClick = {
            onSavePrompt(existing?.id, title, category, description, content)
            showAdd = false
            editTarget = null
          }
        ) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { showAdd = false; editTarget = null }) { Text("Cancel") } }
    )
  }

  if (showImport) {
    UniversalImportDialog(
      title = "Import Prompts",
      hint = "Supports JSON arrays/objects or plain text prompts.",
      pastePlaceholder = "[{\"title\":\"Code Review\",\"category\":\"Coding\",\"content\":\"Review this:\n{{input}}\"}]",
      urlPlaceholder = "https://example.com/prompts.json",
      onImportText = { _, text, _ -> onImportPromptsText(text) },
      onImportUrl = { _, onDone -> onDone("Paste or pick a JSON file to import prompts.") },
      onDismiss = { showImport = false }
    )
  }
}

@Composable
fun PipelineSettingsContent(
  steps: List<PipelineStepEntity>,
  settings: UserSettings,
  onTogglePipelinesEnabled: (Boolean) -> Unit,
  onSaveStep: (String?, String, String, String, Boolean) -> Unit,
  onToggleStep: (String, Boolean) -> Unit,
  onDeleteStep: (String) -> Unit
) {
  val colors = MaterialTheme.keyChatColors
  var showAdd by remember { mutableStateOf(false) }
  var editTarget by remember { mutableStateOf<PipelineStepEntity?>(null) }

  WorkspaceCard(title = "Response Pipeline") {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text("Enable prompt pipelines", style = MaterialTheme.typography.bodyMedium)
        Text("Run PRE / POST instruction stages around every chat request", style = MaterialTheme.typography.labelSmall, color = colors.mutedInk)
      }
      Switch(checked = settings.pipelinesEnabled, onCheckedChange = onTogglePipelinesEnabled)
    }
    Spacer(modifier = Modifier.height(10.dp))
    Button(onClick = { showAdd = true }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().testTag("add_pipeline_button")) {
      Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.width(6.dp))
      Text("Add Pipeline Step")
    }
  }

  if (steps.isEmpty()) {
    EmptyWorkspaceCard("No pipeline steps", "Add PRE reasoning instructions or POST formatting/verification rules.")
  } else {
    steps.forEach { step ->
      Surface(
        onClick = { editTarget = step },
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
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Surface(shape = RoundedCornerShape(6.dp), color = colors.accentSoft) {
                Text(step.phase, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
              }
              Text(step.name, style = MaterialTheme.typography.titleSmall)
            }
            Text(step.instruction, style = MaterialTheme.typography.bodySmall, color = colors.mutedInk, maxLines = 3, overflow = TextOverflow.Ellipsis)
          }
          Switch(checked = step.enabled, onCheckedChange = { onToggleStep(step.id, it) })
          IconButton(onClick = { onDeleteStep(step.id) }) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete pipeline step", tint = MaterialTheme.colorScheme.error)
          }
        }
      }
    }
  }

  if (showAdd || editTarget != null) {
    val existing = editTarget
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var phase by remember(existing) { mutableStateOf(existing?.phase ?: "PRE") }
    var instruction by remember(existing) { mutableStateOf(existing?.instruction.orEmpty()) }
    AlertDialog(
      onDismissRequest = { showAdd = false; editTarget = null },
      title = { Text(if (existing == null) "Add Pipeline Step" else "Edit Pipeline Step") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            listOf("PRE", "POST").forEachIndexed { idx, p ->
              SegmentedButton(
                selected = phase == p,
                onClick = { phase = p },
                shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2)
              ) { Text(if (p == "PRE") "Pre-process" else "Post-format") }
            }
          }
          OutlinedTextField(value = name, onValueChange = { name = it.take(60) }, label = { Text("Step name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = instruction, onValueChange = { instruction = it.take(2_000) }, label = { Text("Instruction") }, minLines = 3, maxLines = 6, modifier = Modifier.fillMaxWidth())
        }
      },
      confirmButton = {
        Button(
          enabled = name.isNotBlank() && instruction.isNotBlank(),
          onClick = {
            onSaveStep(existing?.id, name, phase, instruction, existing?.enabled ?: true)
            showAdd = false
            editTarget = null
          }
        ) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { showAdd = false; editTarget = null }) { Text("Cancel") } }
    )
  }
}
