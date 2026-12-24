package com.example.ui.screens.settings

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.WebMcpServerEntity
import com.example.data.remote.UriTextReader
import com.example.ui.components.ClipboardHelper
import com.example.ui.theme.keyChatColors

enum class SettingsSection(val title: String) {
  HUB("Settings"),
  GENERAL("General Settings"),
  MODELS("Manage Models"),
  SKILLS("Manage Skills"),
  MEMORY("Memory"),
  KNOWLEDGE("Manage Knowledge"),
  PROMPTS("Manage Prompts"),
  MCP_SERVERS("MCP Servers"),
  SHARE("Manage Share"),
  ABOUT("About")
}

data class SkillDraft(
  val existingId: String? = null,
  val name: String = "",
  val slug: String = "",
  val description: String = "",
  val instructions: String = "",
  val examplePrompt: String = "",
  val tags: String = "",
  val alwaysActive: Boolean = false,
  val enabled: Boolean = true,
  val source: String = "manual"
)

data class BridgeTestState(
  val testing: Boolean = false,
  val ok: Boolean? = null,
  val message: String = ""
)

sealed interface WebMcpEditorTarget {
  data object New : WebMcpEditorTarget
  data class Edit(val server: WebMcpServerEntity) : WebMcpEditorTarget
}

fun sharePlainText(context: Context, title: String, text: String) {
  val intent = Intent(Intent.ACTION_SEND).apply {
    type = "text/plain"
    putExtra(Intent.EXTRA_SUBJECT, title)
    putExtra(Intent.EXTRA_TEXT, text)
  }
  runCatching {
    context.startActivity(Intent.createChooser(intent, title))
  }.onFailure {
    Toast.makeText(context, "No share target available on this device.", Toast.LENGTH_SHORT).show()
  }
}

@Composable
fun SettingsSubHeader(
  title: String,
  onBack: () -> Unit,
  trailing: (@Composable () -> Unit)? = null
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .statusBarsPadding()
      .padding(horizontal = 8.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    IconButton(
      onClick = onBack,
      modifier = Modifier.testTag("settings_back_button")
    ) {
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
        contentDescription = stringResource(R.string.cd_back),
        tint = MaterialTheme.colorScheme.onBackground
      )
    }
    Spacer(modifier = Modifier.width(4.dp))
    Text(
      text = title,
      style = MaterialTheme.typography.titleLarge,
      color = MaterialTheme.colorScheme.onBackground,
      modifier = Modifier.weight(1f)
    )
    if (trailing != null) {
      trailing()
    }
  }
}

@Composable
fun WorkspaceCard(
  title: String? = null,
  content: @Composable () -> Unit
) {
  val colors = MaterialTheme.keyChatColors
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (!title.isNullOrBlank()) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = colors.mutedInk
      )
    }
    Surface(
      shape = RoundedCornerShape(18.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, colors.border),
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(modifier = Modifier.padding(16.dp)) {
        content()
      }
    }
  }
}

@Composable
fun EmptyWorkspaceCard(
  title: String,
  description: String,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null
) {
  val colors = MaterialTheme.keyChatColors
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, colors.border),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Text(text = title, style = MaterialTheme.typography.titleSmall)
      Text(text = description, style = MaterialTheme.typography.bodySmall, color = colors.mutedInk)
      if (actionLabel != null && onAction != null) {
        Spacer(modifier = Modifier.height(4.dp))
        OutlinedButton(onClick = onAction, shape = RoundedCornerShape(12.dp)) {
          Text(actionLabel)
        }
      }
    }
  }
}

/**
 * Reusable zero-permission import dialog supporting:
 * 1) Android Document Picker (SAF OpenDocument)
 * 2) Direct Paste / Text Entry
 * 3) Remote HTTPS / GitHub blob URL fetch
 */
@Composable
fun UniversalImportDialog(
  title: String,
  hint: String,
  pastePlaceholder: String,
  urlPlaceholder: String,
  showTitleField: Boolean = false,
  titleFieldLabel: String = "Title (optional)",
  onImportText: (title: String, text: String, source: String) -> Unit,
  onImportUrl: (url: String, onDone: (String?) -> Unit) -> Unit,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val colors = MaterialTheme.keyChatColors
  var tab by remember { mutableIntStateOf(0) } // 0 = Paste, 1 = File, 2 = URL
  var customTitle by remember { mutableStateOf("") }
  var rawText by remember { mutableStateOf("") }
  var urlText by remember { mutableStateOf("") }
  var loading by remember { mutableStateOf(false) }
  var errorMsg by remember { mutableStateOf<String?>(null) }

  val fileLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri != null) {
      UriTextReader.read(context, uri)
        .onSuccess { content ->
          val fileName = uri.lastPathSegment
            ?.substringAfterLast('/')
            ?.substringAfterLast(':')
            ?.removeSuffix(".md")
            ?.removeSuffix(".json")
            ?.removeSuffix(".txt")
            .orEmpty()
          onImportText(customTitle.ifBlank { fileName }, content, "file")
          onDismiss()
        }
        .onFailure { err ->
          errorMsg = err.message ?: "Could not read the selected file."
        }
    }
  }

  AlertDialog(
    onDismissRequest = { if (!loading) onDismiss() },
    title = { Text(title) },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text(text = hint, style = MaterialTheme.typography.bodySmall, color = colors.mutedInk)

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          val tabs = listOf("Paste", "File", "URL")
          tabs.forEachIndexed { idx, label ->
            SegmentedButton(
              selected = tab == idx,
              onClick = {
                tab = idx
                errorMsg = null
              },
              shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size)
            ) {
              Text(label, maxLines = 1)
            }
          }
        }

        if (showTitleField && tab != 2) {
          OutlinedTextField(
            value = customTitle,
            onValueChange = { customTitle = it.take(80) },
            label = { Text(titleFieldLabel) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
          )
        }

        when (tab) {
          0 -> {
            OutlinedTextField(
              value = rawText,
              onValueChange = {
                rawText = it
                errorMsg = null
              },
              placeholder = { Text(pastePlaceholder) },
              minLines = 4,
              maxLines = 8,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("import_paste_input")
            )
            OutlinedButton(
              onClick = {
                val pasted = ClipboardHelper.readText(context)
                if (!pasted.isNullOrBlank()) {
                  rawText = pasted
                  errorMsg = null
                } else {
                  Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                }
              },
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Paste from clipboard")
            }
          }

          1 -> {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = colors.sidebar,
              border = BorderStroke(1.dp, colors.border),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
              ) {
                Icon(
                  imageVector = Icons.Rounded.UploadFile,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(30.dp)
                )
                Text(
                  text = "Choose a file from Files, Drive, or Downloads. Zero storage permissions required.",
                  style = MaterialTheme.typography.bodySmall,
                  color = colors.mutedInk
                )
                Button(
                  onClick = {
                    fileLauncher.launch(arrayOf("text/*", "application/json", "application/octet-stream", "*/*"))
                  },
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("import_pick_file_button")
                ) {
                  Text("Pick file")
                }
              }
            }
          }

          2 -> {
            OutlinedTextField(
              value = urlText,
              onValueChange = {
                urlText = it
                errorMsg = null
              },
              label = { Text("HTTPS or GitHub URL") },
              placeholder = { Text(urlPlaceholder) },
              leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
              trailingIcon = {
                IconButton(
                  onClick = {
                    val pasted = ClipboardHelper.readText(context)?.trim()
                    if (!pasted.isNullOrBlank()) {
                      urlText = pasted
                      errorMsg = null
                    }
                  }
                ) {
                  Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste URL")
                }
              },
              singleLine = true,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("import_url_input")
            )
            Text(
              text = "GitHub blob links are automatically converted to raw links. Public URLs require HTTPS.",
              style = MaterialTheme.typography.labelSmall,
              color = colors.mutedInk
            )
          }
        }

        if (errorMsg != null) {
          Text(
            text = errorMsg.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
          )
        }
        if (loading) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Text("Importing…", style = MaterialTheme.typography.bodySmall)
          }
        }
      }
    },
    confirmButton = {
      if (tab == 0) {
        TextButton(
          enabled = rawText.isNotBlank() && !loading,
          onClick = {
            onImportText(customTitle, rawText, "clipboard")
            onDismiss()
          }
        ) {
          Text("Import")
        }
      } else if (tab == 2) {
        TextButton(
          enabled = urlText.isNotBlank() && !loading,
          onClick = {
            loading = true
            errorMsg = null
            onImportUrl(urlText.trim()) { err ->
              loading = false
              if (err == null) onDismiss() else errorMsg = err
            }
          }
        ) {
          Text("Fetch & Import")
        }
      }
    },
    dismissButton = {
      TextButton(enabled = !loading, onClick = onDismiss) {
        Text("Cancel")
      }
    }
  )
}
