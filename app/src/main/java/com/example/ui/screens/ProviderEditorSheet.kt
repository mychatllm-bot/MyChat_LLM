package com.example.ui.screens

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
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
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
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ProtocolType
import com.example.data.local.ProviderEntity
import com.example.data.remote.ImportedProviderConfig
import com.example.data.remote.ProviderConfigImporter
import com.example.data.remote.ProviderPresets
import com.example.data.security.SecurityGuard
import com.example.ui.TestConnectionState
import com.example.ui.components.ClipboardHelper
import com.example.ui.theme.keyChatColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProviderEditorSheet(
  existing: ProviderEntity?,
  existingMaskedKey: String,
  testState: TestConnectionState,
  onTestConnection: (String?, String, ProtocolType, String) -> Unit,
  onClearTestState: () -> Unit,
  onSave: (
    existingId: String?,
    name: String,
    presetId: String,
    protocol: ProtocolType,
    baseUrl: String,
    defaultModel: String,
    requiresApiKey: Boolean,
    apiKeyInput: String?,
    cachedModels: List<String>,
    setAsDefault: Boolean
  ) -> Unit,
  onDelete: (String) -> Unit,
  onDismiss: () -> Unit,
  onApplyGenerationParams: (temperature: Float?, maxTokens: Int?) -> Unit = { _, _ -> }
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val colors = MaterialTheme.keyChatColors
  val context = LocalContext.current

  var presetId by remember(existing?.id) { mutableStateOf(existing?.presetId ?: "ollama_cloud") }
  val initialPreset = ProviderPresets.findById(presetId)

  var name by remember(existing?.id) { mutableStateOf(existing?.name ?: initialPreset.displayName) }
  var protocol by remember(existing?.id) { mutableStateOf(existing?.protocolType ?: initialPreset.protocol) }
  var baseUrl by remember(existing?.id) { mutableStateOf(existing?.baseUrl ?: initialPreset.defaultBaseUrl) }
  var selectedModelFromDropdown by remember(existing?.id) {
    mutableStateOf(existing?.defaultModel ?: initialPreset.defaultModel)
  }
  var customModelOverride by remember(existing?.id) { mutableStateOf("") }
  var requiresApiKey by remember(existing?.id) { mutableStateOf(existing?.requiresApiKey ?: initialPreset.requiresApiKey) }
  var setAsDefault by remember(existing?.id) { mutableStateOf(existing?.isDefault ?: true) }

  var providerMenuExpanded by remember { mutableStateOf(false) }
  var modelMenuExpanded by remember { mutableStateOf(false) }

  var apiKeyInput by remember(existing?.id) { mutableStateOf("") }
  var keyCleared by remember(existing?.id) { mutableStateOf(false) }
  var showKey by remember { mutableStateOf(false) }
  var confirmDelete by remember { mutableStateOf(false) }
  var showUntestedConfirm by remember { mutableStateOf(false) }
  var showImportDialog by remember { mutableStateOf(false) }
  var importRawText by remember { mutableStateOf("") }
  var importError by remember { mutableStateOf<String?>(null) }
  var lastImportedSummary by remember(existing?.id) { mutableStateOf<ImportedProviderConfig?>(null) }
  var verifiedSignature by remember(existing?.id) { mutableStateOf<String?>(null) }

  val urlValidation = remember(baseUrl) { SecurityGuard.validateEndpointUrl(baseUrl) }
  val keyValidationError = remember(apiKeyInput) { SecurityGuard.validateApiKey(apiKeyInput) }
  val currentPreset = remember(presetId) { ProviderPresets.findById(presetId) }

  val currentSignature = remember(baseUrl, protocol, apiKeyInput, keyCleared) {
    "${baseUrl.trim()}|${protocol.name}|${apiKeyInput.trim()}|$keyCleared"
  }
  val isVerified = testState.result?.ok == true && verifiedSignature == currentSignature

  val isLocalOrCustom = presetId == "ollama_local" || presetId == "lm_studio" || presetId == "custom"

  val discoveredModels = testState.result?.models.orEmpty()
  androidx.compose.runtime.LaunchedEffect(discoveredModels) {
    if (discoveredModels.isNotEmpty()) {
      if (selectedModelFromDropdown.isBlank() || selectedModelFromDropdown !in discoveredModels) {
        selectedModelFromDropdown = discoveredModels.first()
      }
    }
  }

  val modelDropdownOptions = remember(
    discoveredModels,
    existing?.cachedModels,
    existing?.presetId,
    presetId,
    currentPreset.suggestedModels
  ) {
    val cachedForCurrent = if (existing?.presetId == presetId) existing.modelList else emptyList()
    (discoveredModels + cachedForCurrent + currentPreset.suggestedModels)
      .map { it.trim() }
      .filter { it.isNotEmpty() }
      .distinct()
  }

  val effectiveModelId = SecurityGuard.sanitizeModelId(
    customModelOverride.ifBlank { selectedModelFromDropdown }
  )

  fun performSave() {
    val keyUpdate: String? = when {
      apiKeyInput.isNotBlank() -> apiKeyInput
      keyCleared -> ""
      else -> null
    }
    onSave(
      existing?.id,
      name,
      presetId,
      protocol,
      urlValidation.normalizedUrl,
      effectiveModelId,
      requiresApiKey,
      keyUpdate,
      (discoveredModels + modelDropdownOptions).distinct(),
      setAsDefault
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
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Text(
          text = if (existing == null) "Add LLM provider" else "Configure provider",
          style = MaterialTheme.typography.titleLarge,
          modifier = Modifier.weight(1f)
        )
        TextButton(
          onClick = {
            importError = null
            showImportDialog = true
          },
          modifier = Modifier.testTag("import_provider_snippet_button")
        ) {
          Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Import")
        }
        if (existing != null) {
          IconButton(onClick = { confirmDelete = true }) {
            Icon(
              imageVector = Icons.Rounded.DeleteOutline,
              contentDescription = stringResource(R.string.cd_delete_provider),
              tint = MaterialTheme.colorScheme.error
            )
          }
        }
      }

      AnimatedVisibility(visible = lastImportedSummary != null) {
        lastImportedSummary?.let { imp ->
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.accentSoft,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(
              modifier = Modifier.padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
              Text(
                text = "Imported from ${imp.sourceFormat}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
              )
              if (imp.literalApiKey.isBlank() && !imp.apiKeyEnvVar.isNullOrBlank()) {
                Text(
                  text = "Paste your ${imp.apiKeyEnvVar} value in the API Key field below.",
                  style = MaterialTheme.typography.bodySmall,
                  color = colors.mutedInk
                )
              }
              val paramsLine = buildList {
                imp.temperature?.let { add("temp=$it") }
                imp.topP?.let { add("top_p=$it") }
                imp.maxTokens?.let { add("max_tokens=$it") }
                imp.enableThinking?.let { add("thinking=${if (it) "on" else "off"}") }
              }.joinToString(" · ")
              if (paramsLine.isNotBlank()) {
                Text(
                  text = "Detected params: $paramsLine",
                  style = MaterialTheme.typography.labelSmall,
                  color = colors.mutedInk
                )
                if (imp.temperature != null || imp.maxTokens != null) {
                  TextButton(
                    onClick = {
                      onApplyGenerationParams(imp.temperature, imp.maxTokens)
                      Toast.makeText(context, "Applied temperature/max tokens to chat settings", Toast.LENGTH_SHORT).show()
                    }
                  ) {
                    Text("Apply temperature & max tokens")
                  }
                }
              }
            }
          }
        }
      }

      // 1. Provider Dropdown
      ExposedDropdownMenuBox(
        expanded = providerMenuExpanded,
        onExpandedChange = { providerMenuExpanded = !providerMenuExpanded },
        modifier = Modifier.fillMaxWidth()
      ) {
        OutlinedTextField(
          value = currentPreset.displayName,
          onValueChange = {},
          readOnly = true,
          label = { Text("Provider") },
          supportingText = { Text(currentPreset.subtitle) },
          trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = providerMenuExpanded) },
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
            .testTag("provider_dropdown")
        )
        ExposedDropdownMenu(
          expanded = providerMenuExpanded,
          onDismissRequest = { providerMenuExpanded = false }
        ) {
          ProviderPresets.ALL.forEach { preset ->
            DropdownMenuItem(
              text = {
                Column {
                  Text(
                    text = preset.displayName,
                    style = MaterialTheme.typography.bodyMedium.copy(
                      fontWeight = if (preset.id == presetId) FontWeight.SemiBold else FontWeight.Normal
                    )
                  )
                  Text(
                    text = preset.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.mutedInk
                  )
                }
              },
              onClick = {
                presetId = preset.id
                name = preset.displayName
                protocol = preset.protocol
                baseUrl = preset.defaultBaseUrl
                selectedModelFromDropdown = preset.defaultModel
                customModelOverride = ""
                requiresApiKey = preset.requiresApiKey
                providerMenuExpanded = false
                onClearTestState()
              }
            )
          }
        }
      }

      // 2. API Host / Base URL (front & center for local AI & custom endpoints)
      OutlinedTextField(
        value = baseUrl,
        onValueChange = {
          baseUrl = it.take(SecurityGuard.MAX_URL_LENGTH)
          onClearTestState()
        },
        label = { Text("API Host / Base URL") },
        placeholder = { Text(currentPreset.defaultBaseUrl) },
        trailingIcon = {
          IconButton(
            onClick = {
              val pasted = ClipboardHelper.readText(context)?.trim()
              if (!pasted.isNullOrEmpty()) {
                baseUrl = pasted.take(SecurityGuard.MAX_URL_LENGTH)
                onClearTestState()
              } else {
                Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
              }
            }
          ) {
            Icon(
              imageVector = Icons.Rounded.ContentPaste,
              contentDescription = "Paste API host URL"
            )
          }
        },
        singleLine = true,
        isError = baseUrl.isNotBlank() && !urlValidation.isValid,
        supportingText = {
          val missingOllamaPort = presetId == "ollama_local" &&
            urlValidation.isValid &&
            runCatching { java.net.URI(urlValidation.normalizedUrl).port == -1 }.getOrDefault(false) &&
            urlValidation.normalizedUrl.startsWith("http://")
          when {
            baseUrl.isNotBlank() && !urlValidation.isValid -> {
              Text(urlValidation.error.orEmpty())
            }
            missingOllamaPort -> {
              Text("Tip: Ollama usually listens on port :11434 — e.g. ${urlValidation.normalizedUrl}:11434")
            }
            presetId == "ollama_local" || presetId == "lm_studio" -> {
              val port = if (presetId == "ollama_local") "11434" else "1234/v1"
              Text("Wi-Fi LAN (http://192.168.x.x:$port), Tailscale (http://100.x.x.x:$port), or http://10.0.2.2:$port")
            }
          }
        },
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("provider_url_input")
      )

      if (presetId == "ollama_local" || presetId == "lm_studio" || presetId == "custom") {
        val portSuffix = if (presetId == "lm_studio") "1234/v1" else "11434"
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          OutlinedButton(
            onClick = {
              baseUrl = "http://10.0.2.2:$portSuffix"
              onClearTestState()
            },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.weight(1f)
          ) {
            Text("Emulator", style = MaterialTheme.typography.labelSmall)
          }
          OutlinedButton(
            onClick = {
              baseUrl = "http://127.0.0.1:$portSuffix"
              onClearTestState()
            },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.weight(1f)
          ) {
            Text("Localhost", style = MaterialTheme.typography.labelSmall)
          }
        }
      }

      // 3. Cascading Model Dropdown (dynamically populated from selected provider + live fetch)
      ExposedDropdownMenuBox(
        expanded = modelMenuExpanded,
        onExpandedChange = { modelMenuExpanded = !modelMenuExpanded },
        modifier = Modifier.fillMaxWidth()
      ) {
        OutlinedTextField(
          value = selectedModelFromDropdown.ifBlank {
            if (isLocalOrCustom) "Optional — pick or auto-load on test"
            else if (modelDropdownOptions.isEmpty()) "Enter custom model below" else "Choose a model"
          },
          onValueChange = {},
          readOnly = true,
          label = {
            Text(
              when {
                discoveredModels.isNotEmpty() -> "Model (${discoveredModels.size} live + catalog)"
                isLocalOrCustom -> "${currentPreset.shortLabel} model (optional)"
                else -> "${currentPreset.shortLabel} model"
              }
            )
          },
          trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = modelMenuExpanded) },
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
            .testTag("model_dropdown")
        )
        ExposedDropdownMenu(
          expanded = modelMenuExpanded,
          onDismissRequest = { modelMenuExpanded = false }
        ) {
          if (isLocalOrCustom) {
            DropdownMenuItem(
              text = {
                Text(
                  text = "None (optional — auto-detect on connect)",
                  style = MaterialTheme.typography.bodySmall,
                  color = colors.mutedInk
                )
              },
              onClick = {
                selectedModelFromDropdown = ""
                customModelOverride = ""
                modelMenuExpanded = false
              }
            )
          }
          if (modelDropdownOptions.isEmpty()) {
            DropdownMenuItem(
              text = {
                Text(
                  "No preset models — type a model ID below or tap Test & Fetch Models",
                  style = MaterialTheme.typography.bodySmall,
                  color = colors.mutedInk
                )
              },
              onClick = { modelMenuExpanded = false }
            )
          } else {
            modelDropdownOptions.forEach { modelId ->
              DropdownMenuItem(
                text = {
                  Text(
                    text = if (modelId in discoveredModels) "$modelId  • installed" else modelId,
                    style = MaterialTheme.typography.bodyMedium.copy(
                      fontWeight = if (modelId == selectedModelFromDropdown) FontWeight.SemiBold else FontWeight.Normal
                    )
                  )
                },
                onClick = {
                  selectedModelFromDropdown = modelId
                  customModelOverride = ""
                  modelMenuExpanded = false
                }
              )
            }
          }
        }
      }

      // 4. Optional Custom LLM Model ID override box below the dropdown
      OutlinedTextField(
        value = customModelOverride,
        onValueChange = { customModelOverride = it },
        label = { Text("Custom model ID (optional)") },
        placeholder = { Text("e.g. gemma3:1b (leave blank to use dropdown)") },
        supportingText = {
          Text("Use the model name/tag (like gemma3:1b), not the numeric hash ID from ollama list.")
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("provider_model_input")
      )

      // Helper tip for selected provider
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.sidebar,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
      ) {
        Text(
          text = currentPreset.helperNote,
          style = MaterialTheme.typography.bodySmall,
          color = colors.mutedInk,
          modifier = Modifier.padding(12.dp)
        )
      }

      OutlinedTextField(
        value = name,
        onValueChange = { name = it.take(SecurityGuard.MAX_PROVIDER_NAME_LENGTH) },
        label = { Text("Display name") },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("provider_name_input")
      )

      // Protocol selector
      SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        SegmentedButton(
          selected = protocol == ProtocolType.OLLAMA_NATIVE,
          onClick = {
            protocol = ProtocolType.OLLAMA_NATIVE
            onClearTestState()
          },
          shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
        ) {
          Text("Ollama API")
        }
        SegmentedButton(
          selected = protocol == ProtocolType.OPENAI_COMPATIBLE,
          onClick = {
            protocol = ProtocolType.OPENAI_COMPATIBLE
            onClearTestState()
          },
          shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
        ) {
          Text("OpenAI-Compat")
        }
      }

      // API Key input with explicit Paste + Visibility toggle
      OutlinedTextField(
        value = apiKeyInput,
        onValueChange = {
          apiKeyInput = it.take(SecurityGuard.MAX_API_KEY_LENGTH)
          if (it.isNotEmpty()) keyCleared = false
        },
        label = { Text(if (requiresApiKey) "API Key" else "API Key (optional)") },
        placeholder = {
          Text(
            when {
              !keyCleared && existingMaskedKey.isNotBlank() -> "Saved: $existingMaskedKey (enter new to replace)"
              else -> currentPreset.keyHint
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
                  apiKeyInput = pasted.take(SecurityGuard.MAX_API_KEY_LENGTH)
                  keyCleared = false
                } else {
                  Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                }
              }
            ) {
              Icon(
                imageVector = Icons.Rounded.ContentPaste,
                contentDescription = "Paste API key"
              )
            }
            IconButton(onClick = { showKey = !showKey }) {
              Icon(
                imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                contentDescription = stringResource(R.string.cd_toggle_key_visibility)
              )
            }
          }
        },
        isError = keyValidationError != null,
        supportingText = keyValidationError?.let { err -> { Text(err) } },
        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("provider_apikey_input")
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
          text = "Keys are masked & encrypted in Android Keystore on this device",
          style = MaterialTheme.typography.labelSmall,
          color = colors.mutedInk
        )
      }

      if (!keyCleared && existingMaskedKey.isNotBlank() && apiKeyInput.isBlank()) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Text(
            text = "Key saved ($existingMaskedKey)",
            style = MaterialTheme.typography.labelSmall,
            color = colors.success
          )
          TextButton(onClick = { keyCleared = true }) {
            Text("Remove key")
          }
        }
      }

      // Test connection & live-populate the Model dropdown
      OutlinedButton(
        onClick = {
          verifiedSignature = currentSignature
          onTestConnection(existing?.id, baseUrl, protocol, apiKeyInput)
        },
        enabled = urlValidation.isValid && keyValidationError == null && !testState.testing,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("test_connection_button")
      ) {
        if (testState.testing) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
          Spacer(modifier = Modifier.width(8.dp))
          Text("Testing & fetching models…")
        } else {
          Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(if (isVerified) "Connection verified · Re-test" else "Test Connection & Fetch Models")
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
            Row(
              modifier = Modifier.padding(12.dp),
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
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Set as active default", style = MaterialTheme.typography.bodyMedium)
          Text(
            "Use this provider for new chats",
            style = MaterialTheme.typography.labelSmall,
            color = colors.mutedInk
          )
        }
        Switch(checked = setAsDefault, onCheckedChange = { setAsDefault = it })
      }

      Spacer(modifier = Modifier.height(4.dp))

      Button(
        onClick = {
          if (isVerified) {
            performSave()
          } else {
            showUntestedConfirm = true
          }
        },
        enabled = urlValidation.isValid && keyValidationError == null && name.isNotBlank(),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
          .fillMaxWidth()
          .height(52.dp)
          .testTag("save_provider_button")
      ) {
        Text(
          when {
            isVerified && existing == null -> "Save verified provider"
            isVerified -> "Save verified changes"
            existing == null -> "Save provider"
            else -> "Save changes"
          }
        )
      }
    }
  }

  if (showUntestedConfirm) {
    AlertDialog(
      onDismissRequest = { showUntestedConfirm = false },
      title = { Text("Test connection first?") },
      text = {
        Text("You haven't verified this key and endpoint yet. Test now to confirm it connects and fetches available models.")
      },
      confirmButton = {
        TextButton(
          onClick = {
            showUntestedConfirm = false
            verifiedSignature = currentSignature
            onTestConnection(existing?.id, baseUrl, protocol, apiKeyInput)
          }
        ) {
          Text("Test first")
        }
      },
      dismissButton = {
        TextButton(
          onClick = {
            showUntestedConfirm = false
            performSave()
          }
        ) {
          Text("Save anyway")
        }
      }
    )
  }

  if (confirmDelete && existing != null) {
    AlertDialog(
      onDismissRequest = { confirmDelete = false },
      title = { Text("Remove ${existing.name}?") },
      text = { Text("The saved API key for this provider will be permanently removed from this device.") },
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

  if (showImportDialog) {
    AlertDialog(
      onDismissRequest = { showImportDialog = false },
      title = { Text("Import LLM Config") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Paste a JSON config, Python/JS OpenAI SDK snippet (like NVIDIA NIM), or cURL command. Pasted code is parsed safely and never executed.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.mutedInk
          )
          OutlinedTextField(
            value = importRawText,
            onValueChange = {
              importRawText = it.take(16_000)
              importError = null
            },
            label = { Text("JSON / Snippet / cURL") },
            placeholder = { Text("{\"base_url\":\"https://api.apinex.bond/v1\",\"model\":\"...\"}") },
            minLines = 5,
            maxLines = 9,
            isError = importError != null,
            supportingText = importError?.let { err -> { Text(err) } },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("import_provider_snippet_input")
          )
          OutlinedButton(
            onClick = {
              val pasted = ClipboardHelper.readText(context)
              if (!pasted.isNullOrBlank()) {
                importRawText = pasted.take(16_000)
                importError = null
              } else {
                Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
              }
            },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Paste from clipboard")
          }
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            ProviderConfigImporter.parse(importRawText)
              .onSuccess { imp ->
                presetId = imp.presetId
                name = imp.displayName
                protocol = imp.protocol
                baseUrl = imp.baseUrl
                if (imp.modelId.isNotBlank()) {
                  selectedModelFromDropdown = imp.modelId
                  customModelOverride = imp.modelId
                }
                requiresApiKey = if (imp.literalApiKey.isNotBlank() || !imp.apiKeyEnvVar.isNullOrBlank()) {
                  true
                } else {
                  ProviderPresets.findById(imp.presetId).requiresApiKey
                }
                if (imp.literalApiKey.isNotBlank()) {
                  apiKeyInput = imp.literalApiKey
                  keyCleared = false
                }
                lastImportedSummary = imp
                showImportDialog = false
                onClearTestState()
              }
              .onFailure { err ->
                importError = err.message ?: "Could not parse snippet."
              }
          },
          modifier = Modifier.testTag("apply_provider_import_button")
        ) {
          Text("Import")
        }
      },
      dismissButton = {
        TextButton(onClick = { showImportDialog = false }) {
          Text("Cancel")
        }
      }
    )
  }
}
