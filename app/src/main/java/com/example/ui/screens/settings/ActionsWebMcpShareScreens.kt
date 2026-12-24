package com.example.ui.screens.settings

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MailOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.local.ConversationEntity
import com.example.data.local.McpServerEntity
import com.example.data.local.PageActionEntity
import com.example.data.local.UserSettings
import com.example.data.remote.McpAuthMode
import com.example.data.remote.McpToolCodec
import com.example.ui.components.ClipboardHelper
import com.example.ui.theme.keyChatColors

@Composable
fun McpServersContent(
  mcpServers: List<McpServerEntity>,
  maskedMcpTokens: Map<String, String>,
  authModes: Map<String, McpAuthMode> = emptyMap(),
  headerCounts: Map<String, Int> = emptyMap(),
  humanInTheLoop: Boolean = true,
  mcpSystemPrompt: String = UserSettings.DEFAULT_MCP_SYSTEM_PROMPT,
  onToggleHumanInTheLoop: (Boolean) -> Unit = {},
  onSaveMcpSystemPrompt: (String) -> Unit = {},
  onAddMcpServer: () -> Unit,
  onEditMcpServer: (McpServerEntity) -> Unit,
  onToggleMcpServer: (String, Boolean) -> Unit
) {
  val colors = MaterialTheme.keyChatColors
  var showSafetyPrompt by remember { mutableStateOf(false) }
  var promptDraft by remember(mcpSystemPrompt) { mutableStateOf(mcpSystemPrompt) }

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(
      "Streamable HTTP MCP Servers",
      style = MaterialTheme.typography.titleSmall,
      color = colors.mutedInk
    )
    TextButton(
      onClick = onAddMcpServer,
      modifier = Modifier.testTag("settings_add_mcp_button")
    ) {
      Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.width(4.dp))
      Text("Add MCP Server")
    }
  }

  if (mcpServers.isEmpty()) {
    EmptyWorkspaceCard(
      title = "No MCP servers connected",
      description = "Add a Streamable HTTP MCP endpoint (e.g. https://example.com/mcp) with optional Bearer token, API key header, and custom headers. Legacy /sse endpoints are not supported.",
      actionLabel = "Add MCP Server",
      onAction = onAddMcpServer
    )
  } else {
    mcpServers.forEach { server ->
      val toolsCount = remember(server.cachedToolsJson) { McpToolCodec.decode(server.cachedToolsJson).size }
      val masked = maskedMcpTokens[server.id].orEmpty()
      val mode = authModes[server.id] ?: if (masked.isNotBlank()) McpAuthMode.BEARER else McpAuthMode.NO_AUTH
      val customHeaderCount = headerCounts[server.id] ?: 0
      Surface(
        onClick = { onEditMcpServer(server) },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth().testTag("mcp_card_${server.id}")
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              server.name,
              style = MaterialTheme.typography.titleSmall,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Text(
              server.serverUrl,
              style = MaterialTheme.typography.bodySmall,
              color = colors.mutedInk,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Text(
              text = buildString {
                append("Streamable HTTP · ")
                append(if (toolsCount == 1) "1 tool" else "$toolsCount tools")
                append(" · ")
                append(mode.label)
                if (customHeaderCount > 0) {
                  append(" · $customHeaderCount header${if (customHeaderCount == 1) "" else "s"}")
                }
              },
              style = MaterialTheme.typography.labelSmall,
              color = if (server.enabled) colors.success else colors.mutedInk
            )
          }
          Switch(checked = server.enabled, onCheckedChange = { onToggleMcpServer(server.id, it) })
        }
      }
    }
  }

  // Tool Safety & Guardrails card (native mobile equivalent inspired by WebMCP safety controls)
  WorkspaceCard(title = "Tool Safety & Guardrails") {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Icon(
            imageVector = Icons.Rounded.Shield,
            contentDescription = null,
            tint = colors.success,
            modifier = Modifier.size(16.dp)
          )
          Text("Human-in-the-loop approval", style = MaterialTheme.typography.bodyMedium)
        }
        Text(
          text = "Ask for confirmation before running external MCP tools in chat.",
          style = MaterialTheme.typography.bodySmall,
          color = colors.mutedInk
        )
      }
      Switch(
        checked = humanInTheLoop,
        onCheckedChange = onToggleHumanInTheLoop,
        modifier = Modifier.testTag("mcp_hitl_switch")
      )
    }

    Spacer(modifier = Modifier.height(10.dp))

    Surface(
      onClick = { showSafetyPrompt = !showSafetyPrompt },
      shape = RoundedCornerShape(12.dp),
      color = colors.sidebar,
      border = BorderStroke(1.dp, colors.border),
      modifier = Modifier.fillMaxWidth().testTag("mcp_safety_prompt_toggle")
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Instruction boundary prompt", style = MaterialTheme.typography.labelLarge)
          Text(
            "Treats tool names, descriptions, and results as untrusted data.",
            style = MaterialTheme.typography.labelSmall,
            color = colors.mutedInk
          )
        }
        Icon(
          imageVector = if (showSafetyPrompt) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
          contentDescription = if (showSafetyPrompt) "Collapse safety prompt" else "Expand safety prompt",
          tint = colors.mutedInk
        )
      }
    }

    if (showSafetyPrompt) {
      Spacer(modifier = Modifier.height(10.dp))
      OutlinedTextField(
        value = promptDraft,
        onValueChange = { promptDraft = it.take(8_000) },
        label = { Text("MCP safety instructions") },
        minLines = 5,
        maxLines = 10,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("mcp_safety_prompt_input")
      )
      Spacer(modifier = Modifier.height(8.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        TextButton(
          onClick = { promptDraft = UserSettings.DEFAULT_MCP_SYSTEM_PROMPT }
        ) {
          Text("Reset to default")
        }
        Button(
          onClick = { onSaveMcpSystemPrompt(promptDraft) },
          enabled = promptDraft != mcpSystemPrompt && promptDraft.isNotBlank(),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.testTag("mcp_safety_prompt_save")
        ) {
          Text("Save")
        }
      }
    }
  }
}

@Composable
fun PageActionContent(
  actions: List<PageActionEntity>,
  onSaveAction: (String?, String, String, String, Boolean) -> Unit,
  onToggleAction: (String, Boolean) -> Unit,
  onDeleteAction: (String) -> Unit,
  onRunOnText: (PageActionEntity, String) -> Unit,
  onRunOnUrl: (PageActionEntity, String, (String?) -> Unit) -> Unit
) {
  val context = LocalContext.current
  val colors = MaterialTheme.keyChatColors
  var showAdd by remember { mutableStateOf(false) }
  var editTarget by remember { mutableStateOf<PageActionEntity?>(null) }
  var runTarget by remember { mutableStateOf<PageActionEntity?>(null) }

  WorkspaceCard(title = "Android Share & Text Actions") {
    Text(
      text = "Select text in any Android app and tap \"Mychat LLM\", or share text/links here, to run a saved Page Action straight into chat. No accessibility service or special permissions required.",
      style = MaterialTheme.typography.bodySmall,
      color = colors.mutedInk
    )
    Spacer(modifier = Modifier.height(10.dp))
    Button(onClick = { showAdd = true }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().testTag("add_page_action_button")) {
      Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.width(6.dp))
      Text("Create Page Action")
    }
  }

  actions.forEach { action ->
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, colors.border),
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Column(modifier = Modifier.weight(1f)) {
            Text(action.title, style = MaterialTheme.typography.titleSmall)
            if (action.description.isNotBlank()) {
              Text(action.description, style = MaterialTheme.typography.bodySmall, color = colors.mutedInk)
            }
          }
          Switch(checked = action.enabled, onCheckedChange = { onToggleAction(action.id, it) })
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = { runTarget = action }) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Run on text / URL")
          }
          TextButton(onClick = { editTarget = action }) { Text("Edit") }
          IconButton(onClick = { onDeleteAction(action.id) }) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete action", tint = MaterialTheme.colorScheme.error)
          }
        }
      }
    }
  }

  if (showAdd || editTarget != null) {
    val existing = editTarget
    var title by remember(existing) { mutableStateOf(existing?.title.orEmpty()) }
    var desc by remember(existing) { mutableStateOf(existing?.description.orEmpty()) }
    var template by remember(existing) { mutableStateOf(existing?.promptTemplate ?: "Summarize this concisely:\n\n{{text}}") }
    AlertDialog(
      onDismissRequest = { showAdd = false; editTarget = null },
      title = { Text(if (existing == null) "New Page Action" else "Edit Page Action") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = title, onValueChange = { title = it.take(40) }, label = { Text("Action name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = desc, onValueChange = { desc = it.take(120) }, label = { Text("Short description") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = template, onValueChange = { template = it.take(2_000) }, label = { Text("Template (uses {{text}})") }, minLines = 3, maxLines = 6, modifier = Modifier.fillMaxWidth())
        }
      },
      confirmButton = {
        Button(
          enabled = title.isNotBlank() && template.isNotBlank(),
          onClick = { onSaveAction(existing?.id, title, desc, template, existing?.enabled ?: true); showAdd = false; editTarget = null }
        ) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { showAdd = false; editTarget = null }) { Text("Cancel") } }
    )
  }

  runTarget?.let { action ->
    var input by remember(action) { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val isUrl = input.trim().startsWith("http://") || input.trim().startsWith("https://")
    AlertDialog(
      onDismissRequest = { if (!loading) runTarget = null },
      title = { Text("Run \"${action.title}\"") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Paste any text or an HTTPS webpage URL to fetch & send straight into chat.", style = MaterialTheme.typography.bodySmall, color = colors.mutedInk)
          OutlinedTextField(
            value = input,
            onValueChange = { input = it; err = null },
            placeholder = { Text("Text or https://example.com/article") },
            minLines = 3,
            maxLines = 6,
            modifier = Modifier.fillMaxWidth()
          )
          OutlinedButton(
            onClick = {
              val pasted = ClipboardHelper.readText(context)
              if (!pasted.isNullOrBlank()) input = pasted
            },
            modifier = Modifier.fillMaxWidth()
          ) {
            Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Paste from clipboard")
          }
          if (loading) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
          if (err != null) Text(err.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
      },
      confirmButton = {
        Button(
          enabled = input.isNotBlank() && !loading,
          onClick = {
            if (isUrl) {
              loading = true
              onRunOnUrl(action, input.trim()) { error ->
                loading = false
                if (error == null) runTarget = null else err = error
              }
            } else {
              onRunOnText(action, input.trim())
              runTarget = null
            }
          }
        ) { Text(if (isUrl) "Fetch & Run" else "Run in Chat") }
      },
      dismissButton = { TextButton(enabled = !loading, onClick = { runTarget = null }) { Text("Cancel") } }
    )
  }
}

@Composable
fun ManageShareContent(
  conversations: List<ConversationEntity>,
  onExportConversation: (String, String, (String) -> Unit) -> Unit,
  onExportFullBackup: ((String) -> Unit) -> Unit,
  onImportFullBackup: (String) -> Unit = {}
) {
  val context = LocalContext.current
  val colors = MaterialTheme.keyChatColors
  var showRestoreDialog by remember { mutableStateOf(false) }

  WorkspaceCard(title = "Full Workspace Backup (Key-Free)") {
    Text(
      text = "Exports and restores all conversations, skills, memories, prompts, and knowledge docs locally as JSON. API keys and MCP bearer tokens are NEVER included.",
      style = MaterialTheme.typography.bodySmall,
      color = colors.mutedInk
    )
    Spacer(modifier = Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      Button(
        onClick = { onExportFullBackup { json -> sharePlainText(context, "Mychat LLM Backup", json) } },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.weight(1f).testTag("export_backup_button")
      ) {
        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Share JSON")
      }
      OutlinedButton(
        onClick = {
          onExportFullBackup { json ->
            if (ClipboardHelper.copyText(context, "backup", json)) {
              Toast.makeText(context, "Backup JSON copied", Toast.LENGTH_SHORT).show()
            }
          }
        },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.weight(1f)
      ) {
        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Copy")
      }
    }
    Spacer(modifier = Modifier.height(8.dp))
    OutlinedButton(
      onClick = { showRestoreDialog = true },
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth().testTag("restore_backup_button")
    ) {
      Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
      Spacer(modifier = Modifier.width(6.dp))
      Text("Restore Backup (File / Paste)")
    }
  }

  if (showRestoreDialog) {
    UniversalImportDialog(
      title = "Restore Workspace Backup",
      hint = "Pick or paste a Mychat LLM backup JSON file to restore chats, skills, memories, prompts, and knowledge docs locally on this device.",
      pastePlaceholder = "{\"app\":\"Mychat LLM\",\"version\":4,…}",
      urlPlaceholder = "https://example.com/mychat-backup.json",
      onImportText = { _, text, _ -> onImportFullBackup(text) },
      onImportUrl = { _, onDone -> onDone("Use File or Paste to restore a local backup JSON.") },
      onDismiss = { showRestoreDialog = false }
    )
  }

  Text("Export Conversations", style = MaterialTheme.typography.titleSmall, color = colors.mutedInk)
  if (conversations.isEmpty()) {
    EmptyWorkspaceCard("No conversations yet", "Start a chat to share or export it as Markdown, text, or JSON.")
  } else {
    conversations.forEach { conv ->
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(conv.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
          Text(conv.modelId.ifBlank { "default" }, style = MaterialTheme.typography.labelSmall, color = colors.mutedInk)
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton(onClick = { onExportConversation(conv.id, "md") { sharePlainText(context, conv.title, it) } }) { Text("Markdown") }
            TextButton(onClick = { onExportConversation(conv.id, "txt") { sharePlainText(context, conv.title, it) } }) { Text("Text") }
            TextButton(onClick = { onExportConversation(conv.id, "json") { sharePlainText(context, conv.title, it) } }) { Text("JSON") }
          }
        }
      }
    }
  }
}

@Composable
fun AboutContent() {
  val context = LocalContext.current
  val colors = MaterialTheme.keyChatColors
  var showDisclosure by remember { mutableStateOf(false) }
  val feedbackEmail = "mychatllm@gmail.com"

  WorkspaceCard(title = "Mychat LLM") {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Image(
        painter = painterResource(R.drawable.mychat_logo_mark),
        contentDescription = "Mychat LLM logo",
        contentScale = ContentScale.Crop,
        modifier = Modifier
          .size(48.dp)
          .clip(RoundedCornerShape(14.dp))
      )
      Column {
        Text("Mychat LLM", style = MaterialTheme.typography.titleMedium)
        Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall, color = colors.mutedInk)
      }
    }
    Spacer(modifier = Modifier.height(10.dp))
    Text(
      text = "A private, 100% local-storage BYOK AI workspace for Android. All settings, providers, chats, Skills, Memory, Knowledge, Prompts, and MCP servers are saved locally on this device.",
      style = MaterialTheme.typography.bodySmall,
      color = colors.mutedInk
    )
    Spacer(modifier = Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Icon(Icons.Rounded.Lock, contentDescription = null, tint = colors.success, modifier = Modifier.size(18.dp))
      Text(
        text = "Zero cloud sync, zero ads, zero trackers, zero storage permissions. Backups and device transfers are disabled, and all secrets stay encrypted in Android Keystore AES-256-GCM.",
        style = MaterialTheme.typography.bodySmall,
        color = colors.mutedInk
      )
    }
    Spacer(modifier = Modifier.height(12.dp))
    OutlinedButton(onClick = { showDisclosure = true }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
      Text("View Data Safety & AI Disclosure")
    }
  }

  WorkspaceCard(title = "Feedback") {
    Text(
      text = "Have questions, bug reports, or ideas to improve Mychat LLM? Send feedback anytime:",
      style = MaterialTheme.typography.bodySmall,
      color = colors.mutedInk
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = feedbackEmail,
      style = MaterialTheme.typography.titleSmall,
      color = MaterialTheme.colorScheme.primary
    )
    Spacer(modifier = Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      Button(
        onClick = {
          val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:$feedbackEmail")
            putExtra(Intent.EXTRA_EMAIL, arrayOf(feedbackEmail))
            putExtra(Intent.EXTRA_SUBJECT, "Mychat LLM Feedback")
          }
          runCatching {
            context.startActivity(Intent.createChooser(intent, "Send feedback"))
          }.onFailure {
            if (ClipboardHelper.copyText(context, "feedback_email", feedbackEmail)) {
              Toast.makeText(context, "No email app found. Copied $feedbackEmail", Toast.LENGTH_SHORT).show()
            }
          }
        },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.weight(1f).testTag("about_send_feedback_button")
      ) {
        Icon(Icons.Rounded.MailOutline, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Send Feedback")
      }
      OutlinedButton(
        onClick = {
          if (ClipboardHelper.copyText(context, "feedback_email", feedbackEmail)) {
            Toast.makeText(context, "Email copied", Toast.LENGTH_SHORT).show()
          }
        },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.testTag("about_copy_feedback_email_button")
      ) {
        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Copy")
      }
    }
  }

  WorkspaceCard(title = "Supported Import Formats") {
    Text(
      text = "• Providers: JSON configs, Python OpenAI SDK snippets, cURL commands\n" +
        "• Skills: SKILL.md (YAML frontmatter), JSON skill packs, plain Markdown, GitHub URLs\n" +
        "• Memory: JSON arrays/objects (ChatGPT, Claude, OpenWebUI), Markdown bullets, plain lines\n" +
        "• Knowledge: TXT, MD, JSON, CSV, or public HTTPS webpage text\n" +
        "• Prompts: JSON prompt packs or plain text",
      style = MaterialTheme.typography.bodySmall,
      color = colors.mutedInk
    )
  }

  if (showDisclosure) DataSafetyDialog(onDismiss = { showDisclosure = false })
}
