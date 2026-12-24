package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.data.local.McpServerEntity
import com.example.data.remote.McpAuthMode
import com.example.data.remote.McpConnectionConfig
import com.example.data.remote.McpHeaderEntry
import com.example.data.remote.McpTestResult
import com.example.data.remote.McpToolCodec
import com.example.data.remote.McpToolInfo
import com.example.data.security.SecurityGuard
import com.example.ui.components.ClipboardHelper
import com.example.ui.theme.keyChatColors
import java.util.UUID

data class McpTestState(
  val testing: Boolean = false,
  val result: McpTestResult? = null
)

private data class EditableHeaderRow(
  val id: String = UUID.randomUUID().toString(),
  val name: String = "",
  val value: String = "",
  val revealValue: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun McpEditorSheet(
  existing: McpServerEntity?,
  initialAuthMode: McpAuthMode = McpAuthMode.NO_AUTH,
  initialApiKeyHeaderName: String = McpConnectionConfig.DEFAULT_API_KEY_HEADER,
  initialCustomHeaders: List<McpHeaderEntry> = emptyList(),
  existingMaskedToken: String,
  testState: McpTestState,
  onTestServer: (
    serverId: String?,
    serverUrl: String,
    authMode: McpAuthMode,
    authSecretInput: String,
    apiKeyHeaderName: String,
    customHeaders: List<McpHeaderEntry>,
    clearExistingSecret: Boolean
  ) -> Unit,
  onClearTestState: () -> Unit,
  onSave: (
    existingId: String?,
    name: String,
    serverUrl: String,
    authMode: McpAuthMode,
    authSecretInput: String?,
    apiKeyHeaderName: String,
    customHeaders: List<McpHeaderEntry>,
    enabled: Boolean,
    discoveredTools: List<McpToolInfo>,
    serverInfo: String,
    validateBeforeSave: Boolean
  ) -> Unit,
  onDelete: (String) -> Unit,
  onDismiss: () -> Unit
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val colors = MaterialTheme.keyChatColors
  val context = LocalContext.current

  var name by remember(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
  var serverUrl by remember(existing?.id) { mutableStateOf(existing?.serverUrl.orEmpty()) }
  var transportExpanded by remember { mutableStateOf(false) }

  var authMode by remember(existing?.id, initialAuthMode) { mutableStateOf(initialAuthMode) }
  var authExpanded by remember { mutableStateOf(false) }
  var apiKeyHeaderName by remember(existing?.id, initialApiKeyHeaderName) {
    mutableStateOf(initialApiKeyHeaderName.ifBlank { McpConnectionConfig.DEFAULT_API_KEY_HEADER })
  }
  var secretInput by remember(existing?.id) { mutableStateOf("") }
  var secretCleared by remember(existing?.id) { mutableStateOf(false) }
  var showSecret by remember { mutableStateOf(false) }

  var enabled by remember(existing?.id) { mutableStateOf(existing?.enabled ?: true) }
  val customHeaderRows = remember(existing?.id, initialCustomHeaders) {
    mutableStateListOf<EditableHeaderRow>().apply {
      initialCustomHeaders.forEach { entry ->
        add(EditableHeaderRow(name = entry.name, value = entry.value))
      }
    }
  }

  var confirmDelete by remember { mutableStateOf(false) }
  var verifiedSignature by remember(existing?.id) { mutableStateOf<String?>(null) }

  val initialHeadersSignature = remember(initialCustomHeaders) {
    initialCustomHeaders.joinToString(";") { "${it.name.trim()}=${it.value.trim()}" }
  }
  val currentHeadersSignature = customHeaderRows.joinToString(";") { "${it.name.trim()}=${it.value.trim()}" }

  val urlValidation = remember(serverUrl) { SecurityGuard.validateMcpEndpointUrl(serverUrl) }
  val secretError = remember(secretInput, authMode) {
    if (authMode == McpAuthMode.NO_AUTH) null else SecurityGuard.validateApiKey(secretInput)
  }
  val apiKeyHeaderError = remember(apiKeyHeaderName, authMode) {
    if (authMode == McpAuthMode.API_KEY_HEADER) {
      SecurityGuard.validateHttpHeaderName(
        apiKeyHeaderName.ifBlank { McpConnectionConfig.DEFAULT_API_KEY_HEADER },
        allowAuthorization = true
      )
    } else null
  }
  val headerRowErrors = customHeaderRows.associate { row ->
    val err = if (row.name.isBlank() && row.value.isBlank()) null
    else SecurityGuard.validateHttpHeaderName(row.name) ?: SecurityGuard.validateHttpHeaderValue(row.value)
    row.id to err
  }
  val hasHeaderError = headerRowErrors.values.any { it != null }

  val currentSignature = "$serverUrl|${authMode.name}|${apiKeyHeaderName.trim()}|${secretInput.trim()}|$secretCleared|$currentHeadersSignature"
  val configChangedFromSaved = existing == null ||
    serverUrl.trim().trimEnd('/') != existing.serverUrl.trimEnd('/') ||
    authMode != initialAuthMode ||
    (authMode == McpAuthMode.API_KEY_HEADER && apiKeyHeaderName.trim() != initialApiKeyHeaderName.trim()) ||
    secretInput.isNotBlank() ||
    secretCleared ||
    currentHeadersSignature != initialHeadersSignature

  val isVerifiedForCurrent = testState.result?.ok == true && verifiedSignature == currentSignature
  val cachedTools = remember(existing?.cachedToolsJson) {
    existing?.let { McpToolCodec.decode(it.cachedToolsJson) }.orEmpty()
  }
  val displayedTools = remember(testState.result, cachedTools) {
    if (testState.result?.ok == true) testState.result.tools else cachedTools
  }
  val needsValidationOnSave = !isVerifiedForCurrent && (cachedTools.isEmpty() || configChangedFromSaved)

  fun cleanHeaders(): List<McpHeaderEntry> {
    return customHeaderRows
      .filter { it.name.isNotBlank() || it.value.isNotBlank() }
      .map { McpHeaderEntry(it.name.trim(), it.value.trim()) }
  }

  fun secretUpdatePayload(): String? = when {
    authMode == McpAuthMode.NO_AUTH -> ""
    secretInput.isNotBlank() -> secretInput.trim()
    secretCleared -> ""
    else -> null
  }

  val canSubmit = name.isNotBlank() &&
    urlValidation.isValid &&
    secretError == null &&
    apiKeyHeaderError == null &&
    !hasHeaderError &&
    !testState.testing

  fun triggerSave(validateFirst: Boolean) {
    if (validateFirst) verifiedSignature = currentSignature
    val serverInfo = testState.result?.serverName?.ifBlank { existing?.serverInfo.orEmpty() }
      ?: existing?.serverInfo.orEmpty()
    onSave(
      existing?.id,
      name,
      urlValidation.normalizedUrl,
      authMode,
      secretUpdatePayload(),
      apiKeyHeaderName.trim().ifBlank { McpConnectionConfig.DEFAULT_API_KEY_HEADER },
      cleanHeaders(),
      enabled,
      displayedTools,
      serverInfo,
      validateFirst
    )
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    contentColor = MaterialTheme.colorScheme.onSurface
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .imePadding()
        .navigationBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp)
        .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      // Header matching Add MCP Server layout with close button
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Text(
          text = if (existing == null) "Add MCP Server" else "Configure MCP Server",
          style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (existing != null) {
            IconButton(
              onClick = { confirmDelete = true },
              modifier = Modifier.testTag("mcp_delete_button")
            ) {
              Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Remove MCP server",
                tint = MaterialTheme.colorScheme.error
              )
            }
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("mcp_close_button")
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = "Close",
              tint = colors.mutedInk
            )
          }
        }
      }

      // * Server Name
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        RequiredFieldLabel("Server Name")
        OutlinedTextField(
          value = name,
          onValueChange = { name = it.take(SecurityGuard.MAX_PROVIDER_NAME_LENGTH) },
          placeholder = { Text("My MCP Server") },
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("mcp_name_input")
        )
      }

      // Transport dropdown (Streamable HTTP only)
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = "Transport",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurface
        )
        ExposedDropdownMenuBox(
          expanded = transportExpanded,
          onExpandedChange = { transportExpanded = it }
        ) {
          OutlinedTextField(
            value = "Streamable HTTP",
            onValueChange = {},
            readOnly = true,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = transportExpanded) },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .menuAnchor(MenuAnchorType.PrimaryNotEditable)
              .fillMaxWidth()
              .testTag("mcp_transport_dropdown")
          )
          ExposedDropdownMenu(
            expanded = transportExpanded,
            onDismissRequest = { transportExpanded = false }
          ) {
            DropdownMenuItem(
              text = {
                Column {
                  Text("Streamable HTTP", style = MaterialTheme.typography.bodyMedium)
                  Text(
                    "JSON-RPC 2.0 over HTTP/HTTPS (recommended)",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.mutedInk
                  )
                }
              },
              onClick = { transportExpanded = false }
            )
          }
        }
      }

      // * Server URL
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        RequiredFieldLabel("Server URL")
        OutlinedTextField(
          value = serverUrl,
          onValueChange = {
            serverUrl = it.take(SecurityGuard.MAX_URL_LENGTH)
            onClearTestState()
            verifiedSignature = null
          },
          placeholder = { Text("https://example.com/mcp") },
          trailingIcon = {
            IconButton(
              onClick = {
                val pasted = ClipboardHelper.readText(context)?.trim()
                if (!pasted.isNullOrEmpty()) {
                  serverUrl = pasted.take(SecurityGuard.MAX_URL_LENGTH)
                  onClearTestState()
                  verifiedSignature = null
                } else {
                  Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                }
              }
            ) {
              Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste MCP URL")
            }
          },
          singleLine = true,
          isError = serverUrl.isNotBlank() && !urlValidation.isValid,
          supportingText = if (serverUrl.isNotBlank() && !urlValidation.isValid) {
            { Text(urlValidation.error.orEmpty()) }
          } else null,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("mcp_url_input")
        )
        Text(
          text = "Mychat LLM supports Streamable HTTP MCP servers only. Legacy SSE endpoints such as /sse or /messages?sessionId=... are not supported.",
          style = MaterialTheme.typography.bodySmall,
          color = colors.mutedInk
        )
      }

      // Authentication dropdown
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = "Authentication",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurface
        )
        ExposedDropdownMenuBox(
          expanded = authExpanded,
          onExpandedChange = { authExpanded = it }
        ) {
          OutlinedTextField(
            value = authMode.label,
            onValueChange = {},
            readOnly = true,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = authExpanded) },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .menuAnchor(MenuAnchorType.PrimaryNotEditable)
              .fillMaxWidth()
              .testTag("mcp_auth_dropdown")
          )
          ExposedDropdownMenu(
            expanded = authExpanded,
            onDismissRequest = { authExpanded = false }
          ) {
            McpAuthMode.entries.forEach { mode ->
              DropdownMenuItem(
                text = { Text(mode.label) },
                onClick = {
                  authMode = mode
                  authExpanded = false
                  onClearTestState()
                  verifiedSignature = null
                }
              )
            }
          }
        }
      }

      AnimatedVisibility(visible = authMode != McpAuthMode.NO_AUTH) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          if (authMode == McpAuthMode.API_KEY_HEADER) {
            OutlinedTextField(
              value = apiKeyHeaderName,
              onValueChange = {
                apiKeyHeaderName = it.take(SecurityGuard.MAX_HEADER_NAME_LENGTH)
                onClearTestState()
                verifiedSignature = null
              },
              label = { Text("Header Name") },
              placeholder = { Text(McpConnectionConfig.DEFAULT_API_KEY_HEADER) },
              isError = apiKeyHeaderError != null,
              supportingText = apiKeyHeaderError?.let { err -> { Text(err) } },
              singleLine = true,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("mcp_auth_header_name_input")
            )
          }

          OutlinedTextField(
            value = secretInput,
            onValueChange = {
              secretInput = it.take(SecurityGuard.MAX_API_KEY_LENGTH)
              if (it.isNotEmpty()) secretCleared = false
              verifiedSignature = null
            },
            label = {
              Text(if (authMode == McpAuthMode.BEARER) "Bearer Token" else "API Key Value")
            },
            placeholder = {
              Text(
                if (!secretCleared && existingMaskedToken.isNotBlank()) {
                  "Saved: $existingMaskedToken (enter new to replace)"
                } else {
                  if (authMode == McpAuthMode.BEARER) "Paste bearer token" else "Paste API key"
                }
              )
            },
            leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
            trailingIcon = {
              Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                  onClick = {
                    val pasted = ClipboardHelper.readText(context)?.trim()
                    if (!pasted.isNullOrEmpty()) {
                      secretInput = pasted.take(SecurityGuard.MAX_API_KEY_LENGTH)
                      secretCleared = false
                      verifiedSignature = null
                    } else {
                      Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                    }
                  }
                ) {
                  Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste secret")
                }
                IconButton(onClick = { showSecret = !showSecret }) {
                  Icon(
                    imageVector = if (showSecret) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = "Toggle secret visibility"
                  )
                }
              }
            },
            isError = secretError != null,
            supportingText = secretError?.let { err -> { Text(err) } },
            visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("mcp_token_input")
          )

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Icon(
              imageVector = Icons.Rounded.Shield,
              contentDescription = null,
              tint = colors.success,
              modifier = Modifier.size(15.dp)
            )
            Text(
              text = "Encrypted locally with Android Keystore AES-256-GCM",
              style = MaterialTheme.typography.labelSmall,
              color = colors.mutedInk
            )
          }

          if (!secretCleared && existingMaskedToken.isNotBlank() && secretInput.isBlank()) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Text(
                text = "Credential saved ($existingMaskedToken)",
                style = MaterialTheme.typography.labelSmall,
                color = colors.success
              )
              TextButton(onClick = {
                secretCleared = true
                onClearTestState()
                verifiedSignature = null
              }) {
                Text("Remove")
              }
            }
          }
        }
      }

      // Global Enable switch
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = "Global Enable",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurface
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Text(
            text = "Include this server in active MCP integrations",
            style = MaterialTheme.typography.bodySmall,
            color = colors.mutedInk,
            modifier = Modifier.weight(1f)
          )
          Switch(
            checked = enabled,
            onCheckedChange = { enabled = it },
            modifier = Modifier.testTag("mcp_global_enable_switch")
          )
        }
      }

      // Custom Headers section
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Text(
            text = "Custom Headers",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
          )
          OutlinedButton(
            onClick = {
              if (customHeaderRows.size < SecurityGuard.MAX_CUSTOM_HEADERS) {
                customHeaderRows.add(EditableHeaderRow())
              }
            },
            enabled = customHeaderRows.size < SecurityGuard.MAX_CUSTOM_HEADERS,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.testTag("mcp_add_header_button")
          ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Add Header")
          }
        }

        customHeaderRows.forEachIndexed { index, row ->
          val rowErr = headerRowErrors[row.id]
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.sidebar,
            border = BorderStroke(
              1.dp,
              if (rowErr != null) MaterialTheme.colorScheme.error.copy(alpha = 0.6f) else colors.border
            ),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(
              modifier = Modifier.padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                OutlinedTextField(
                  value = row.name,
                  onValueChange = { updated ->
                    customHeaderRows[index] = row.copy(name = updated.take(SecurityGuard.MAX_HEADER_NAME_LENGTH))
                    onClearTestState()
                    verifiedSignature = null
                  },
                  label = { Text("Header") },
                  placeholder = { Text("X-Custom-Header") },
                  singleLine = true,
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier
                    .weight(1f)
                    .testTag("mcp_header_name_$index")
                )
                IconButton(
                  onClick = {
                    customHeaderRows.removeAt(index)
                    onClearTestState()
                    verifiedSignature = null
                  },
                  modifier = Modifier.testTag("mcp_header_remove_$index")
                ) {
                  Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Remove header",
                    tint = MaterialTheme.colorScheme.error
                  )
                }
              }
              OutlinedTextField(
                value = row.value,
                onValueChange = { updated ->
                  customHeaderRows[index] = row.copy(value = updated.take(SecurityGuard.MAX_HEADER_VALUE_LENGTH))
                  onClearTestState()
                  verifiedSignature = null
                },
                label = { Text("Value") },
                placeholder = { Text("Header value") },
                singleLine = true,
                visualTransformation = if (row.revealValue) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                      onClick = {
                        val pasted = ClipboardHelper.readText(context)?.trim()
                        if (!pasted.isNullOrEmpty()) {
                          customHeaderRows[index] = row.copy(value = pasted.take(SecurityGuard.MAX_HEADER_VALUE_LENGTH))
                          onClearTestState()
                          verifiedSignature = null
                        }
                      }
                    ) {
                      Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste header value")
                    }
                    IconButton(
                      onClick = {
                        customHeaderRows[index] = row.copy(revealValue = !row.revealValue)
                      }
                    ) {
                      Icon(
                        imageVector = if (row.revealValue) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = "Toggle header value visibility"
                      )
                    }
                  }
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("mcp_header_value_$index")
              )
              if (rowErr != null) {
                Text(
                  text = rowErr,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.error
                )
              }
            }
          }
        }
      }

      // Manual probe & discovered tools preview
      OutlinedButton(
        onClick = {
          verifiedSignature = currentSignature
          onTestServer(
            existing?.id,
            serverUrl,
            authMode,
            secretInput,
            apiKeyHeaderName.trim().ifBlank { McpConnectionConfig.DEFAULT_API_KEY_HEADER },
            cleanHeaders(),
            secretCleared
          )
        },
        enabled = urlValidation.isValid && secretError == null && apiKeyHeaderError == null && !hasHeaderError && !testState.testing,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("mcp_test_button")
      ) {
        if (testState.testing) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
          Spacer(modifier = Modifier.width(8.dp))
          Text("Validating & discovering tools…")
        } else {
          Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Test & Discover Tools")
        }
      }

      AnimatedVisibility(visible = testState.result != null) {
        testState.result?.let { res ->
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (res.ok) colors.successSoft else colors.errorSoft,
            border = BorderStroke(
              1.dp,
              if (res.ok) colors.success.copy(alpha = 0.4f) else MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
            ),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                Icon(
                  imageVector = if (res.ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                  contentDescription = null,
                  tint = if (res.ok) colors.success else MaterialTheme.colorScheme.error,
                  modifier = Modifier.size(18.dp)
                )
                Text(
                  text = res.message,
                  style = MaterialTheme.typography.bodySmall,
                  color = if (res.ok) colors.success else MaterialTheme.colorScheme.error
                )
              }
              if (!res.ok && canSubmit) {
                TextButton(
                  onClick = { triggerSave(validateFirst = false) },
                  modifier = Modifier.align(Alignment.End)
                ) {
                  Text("Save without verification")
                }
              }
            }
          }
        }
      }

      if (displayedTools.isNotEmpty()) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = colors.sidebar,
          border = BorderStroke(1.dp, colors.border),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Text(
              text = "Discovered tools (${displayedTools.size})",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurface
            )
            displayedTools.take(8).forEach { tool ->
              Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                Icon(
                  imageVector = Icons.Rounded.Extension,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier
                    .padding(top = 2.dp)
                    .size(15.dp)
                )
                Column {
                  Text(
                    text = tool.name,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                  )
                  if (tool.description.isNotBlank()) {
                    Text(
                      text = tool.description,
                      style = MaterialTheme.typography.bodySmall,
                      color = colors.mutedInk,
                      maxLines = 2
                    )
                  }
                }
              }
            }
          }
        }
      }

      // Primary Save MCP Server action + helper note matching screenshot
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(
          onClick = { triggerSave(validateFirst = needsValidationOnSave) },
          enabled = canSubmit,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .testTag("mcp_save_button")
        ) {
          Text(
            text = if (testState.testing) "Validating…" else "Save MCP Server",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
          )
        }
        Text(
          text = "Saving will validate the current configuration if the cached tool list is stale or missing.",
          style = MaterialTheme.typography.bodySmall,
          color = colors.mutedInk
        )
      }
    }
  }

  if (confirmDelete && existing != null) {
    AlertDialog(
      onDismissRequest = { confirmDelete = false },
      title = { Text("Remove ${existing.name}?") },
      text = {
        Text("This MCP server, its encrypted credentials, and custom headers will be removed from this device.")
      },
      confirmButton = {
        TextButton(
          onClick = {
            confirmDelete = false
            onDelete(existing.id)
          }
        ) {
          Text("Remove", color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(onClick = { confirmDelete = false }) {
          Text("Cancel")
        }
      }
    )
  }
}

@Composable
private fun RequiredFieldLabel(label: String) {
  val errorColor = MaterialTheme.colorScheme.error
  val textColor = MaterialTheme.colorScheme.onSurface
  Text(
    text = buildAnnotatedString {
      withStyle(SpanStyle(color = errorColor, fontWeight = FontWeight.Bold)) {
        append("* ")
      }
      withStyle(SpanStyle(color = textColor)) {
        append(label)
      }
    },
    style = MaterialTheme.typography.labelLarge
  )
}
