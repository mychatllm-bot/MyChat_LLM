package com.example.ui.screens.settings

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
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
import androidx.compose.material3.Slider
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ProtocolType
import com.example.data.local.ProviderEntity
import com.example.data.local.ThemeMode
import com.example.data.local.UserSettings
import com.example.ui.theme.keyChatColors
import kotlin.math.roundToInt

@Composable
fun GeneralSettingsContent(
  settings: UserSettings,
  onThemeChange: (ThemeMode) -> Unit,
  onSystemPromptChange: (String) -> Unit,
  onTemperatureChange: (Float) -> Unit,
  onMaxTokensChange: (Int) -> Unit,
  onStreamingChange: (Boolean) -> Unit,
  onScreenCaptureProtectionChange: (Boolean) -> Unit,
  onClearAllChats: () -> Unit
) {
  val colors = MaterialTheme.keyChatColors
  var showClearDialog by remember { mutableStateOf(false) }
  var showDataSafetyDialog by remember { mutableStateOf(false) }
  var maxTokensText by remember(settings.maxTokens) {
    mutableStateOf(if (settings.maxTokens == 0) "" else settings.maxTokens.toString())
  }

  WorkspaceCard(title = "Appearance") {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
      val modes = listOf(ThemeMode.SYSTEM to "System", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark")
      modes.forEachIndexed { idx, (mode, label) ->
        SegmentedButton(
          selected = settings.themeMode == mode,
          onClick = { onThemeChange(mode) },
          shape = SegmentedButtonDefaults.itemShape(index = idx, count = modes.size)
        ) { Text(label) }
      }
    }
  }

  WorkspaceCard(title = "Generation Defaults") {
    OutlinedTextField(
      value = settings.systemPrompt,
      onValueChange = onSystemPromptChange,
      label = { Text("System prompt") },
      minLines = 3,
      maxLines = 5,
      shape = RoundedCornerShape(14.dp),
      modifier = Modifier.fillMaxWidth()
    )
    Spacer(modifier = Modifier.height(14.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text("Temperature", style = MaterialTheme.typography.bodyMedium)
      Text(
        text = String.format("%.1f", settings.temperature),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary
      )
    }
    Slider(
      value = settings.temperature,
      onValueChange = { onTemperatureChange((it * 10f).roundToInt() / 10f) },
      valueRange = 0f..2f,
      steps = 19
    )
    Spacer(modifier = Modifier.height(8.dp))
    OutlinedTextField(
      value = maxTokensText,
      onValueChange = { raw ->
        val digits = raw.filter { it.isDigit() }.take(6)
        maxTokensText = digits
        onMaxTokensChange(digits.toIntOrNull() ?: 0)
      },
      label = { Text("Max output tokens (optional)") },
      placeholder = { Text("Provider default") },
      singleLine = true,
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
      shape = RoundedCornerShape(14.dp),
      modifier = Modifier.fillMaxWidth()
    )
    Spacer(modifier = Modifier.height(12.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text("Stream responses live", style = MaterialTheme.typography.bodyMedium)
        Text("Display tokens as they arrive from the model", style = MaterialTheme.typography.labelSmall, color = colors.mutedInk)
      }
      Switch(checked = settings.streamingEnabled, onCheckedChange = onStreamingChange)
    }
  }

  WorkspaceCard(title = "Privacy & Security") {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text("Block screenshots everywhere", style = MaterialTheme.typography.bodyMedium)
        Text("Hide app content from screenshots & recent apps", style = MaterialTheme.typography.labelSmall, color = colors.mutedInk)
      }
      Switch(checked = settings.screenCaptureProtection, onCheckedChange = onScreenCaptureProtectionChange)
    }
    Spacer(modifier = Modifier.height(14.dp))
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Icon(Icons.Rounded.Lock, contentDescription = null, tint = colors.success, modifier = Modifier.padding(top = 2.dp).size(20.dp))
      Text(
        text = "Protected with Android Keystore AES-256-GCM encryption, HTTPS-only public transport, blocked redirects, parameterized Room queries, input sanitization, bounded responses (1 MB cap), and backups disabled.",
        style = MaterialTheme.typography.bodySmall,
        color = colors.mutedInk
      )
    }
    Spacer(modifier = Modifier.height(10.dp))
    OutlinedButton(
      onClick = { showDataSafetyDialog = true },
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth().testTag("data_safety_button")
    ) { Text("Data Safety & AI Disclosure") }
    Spacer(modifier = Modifier.height(10.dp))
    Surface(
      shape = RoundedCornerShape(12.dp),
      color = colors.errorSoft,
      modifier = Modifier
        .fillMaxWidth()
        .clickable { showClearDialog = true }
        .testTag("clear_all_chats_button")
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
        Text("Delete all chat history", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
      }
    }
  }

  if (showDataSafetyDialog) {
    DataSafetyDialog(onDismiss = { showDataSafetyDialog = false })
  }
  if (showClearDialog) {
    AlertDialog(
      onDismissRequest = { showClearDialog = false },
      title = { Text("Delete all conversations?") },
      text = { Text("This clears all saved chat messages from this device. Your API keys, skills, and memories stay saved.") },
      confirmButton = {
        TextButton(onClick = { showClearDialog = false; onClearAllChats() }) {
          Text("Delete all", color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = { TextButton(onClick = { showClearDialog = false }) { Text("Cancel") } }
    )
  }
}

@Composable
fun DataSafetyDialog(onDismiss: () -> Unit) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Data Safety & AI Disclosure") },
    text = {
      Text(
        text = "• On-device storage: API keys, MCP tokens, chats, skills, and memories stay strictly on this phone (keys encrypted via Android Keystore AES-256-GCM).\n\n" +
          "• Direct BYOK connections: Prompts and active context are sent directly to the provider endpoint you configure.\n\n" +
          "• Zero tracking or ads: No ad SDKs, no analytics SDKs, no background location, no storage/media permissions, and no dynamic code loading.\n\n" +
          "• AI-generated content: Responses come from third-party or self-hosted models and may be inaccurate. Use the Flag icon under any reply to report and remove it locally.",
        style = MaterialTheme.typography.bodySmall
      )
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
  )
}

@Composable
fun ProviderCardRow(
  provider: ProviderEntity,
  hasKey: Boolean,
  maskedKey: String,
  onEdit: () -> Unit,
  onSetDefault: () -> Unit
) {
  val colors = MaterialTheme.keyChatColors
  val needsKey = provider.requiresApiKey && !hasKey

  Surface(
    onClick = onEdit,
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, if (provider.isDefault) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else colors.border),
    modifier = Modifier.fillMaxWidth().testTag("provider_card_${provider.id}")
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Box(
        modifier = Modifier.size(40.dp).clip(CircleShape).background(if (needsKey) colors.accentSoft else colors.sidebar),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = if (provider.protocolType == ProtocolType.OLLAMA_NATIVE) Icons.Rounded.Computer else Icons.Rounded.CloudQueue,
          contentDescription = null,
          tint = if (needsKey) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.size(20.dp)
        )
      }
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(provider.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
          if (provider.isDefault) {
            Surface(shape = RoundedCornerShape(6.dp), color = colors.accentSoft) {
              Text(
                "Active",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
              )
            }
          }
        }
        Text(
          text = provider.defaultModel.ifBlank { provider.baseUrl },
          style = MaterialTheme.typography.bodySmall,
          color = colors.mutedInk,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = when {
            hasKey -> "Key: $maskedKey"
            needsKey -> "Tap to add API key"
            else -> provider.baseUrl
          },
          style = MaterialTheme.typography.labelSmall,
          color = when {
            hasKey -> colors.success
            needsKey -> MaterialTheme.colorScheme.primary
            else -> colors.mutedInk
          },
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
      if (!provider.isDefault) {
        TextButton(onClick = onSetDefault) { Text("Use") }
      } else {
        Icon(
          imageVector = if (needsKey) Icons.Rounded.Key else Icons.Rounded.CheckCircle,
          contentDescription = null,
          tint = if (needsKey) MaterialTheme.colorScheme.primary else colors.success,
          modifier = Modifier.padding(horizontal = 8.dp).size(20.dp)
        )
      }
    }
  }
}

/**
 * Unified BYOK provider & model manager: add/edit Ollama, OpenAI-compatible APIs,
 * or any other LLM using your own API key / host URL, sync or customize models,
 * and tune Ollama runtime options in one place.
 */
@Composable
fun ManageModelsContent(
  providers: List<ProviderEntity>,
  activeProviderId: String,
  activeModelId: String,
  keyStatusMap: Map<String, Boolean>,
  maskedKeysMap: Map<String, String>,
  settings: UserSettings,
  onAddProvider: () -> Unit,
  onEditProvider: (ProviderEntity) -> Unit,
  onSetDefaultProvider: (ProviderEntity) -> Unit,
  onSelectModel: (ProviderEntity, String) -> Unit,
  onAddCustomModel: (ProviderEntity, String) -> Unit,
  onRemoveModel: (ProviderEntity, String) -> Unit,
  onRefreshProvider: (ProviderEntity) -> Unit,
  onOllamaKeepAliveChange: (String) -> Unit,
  onOllamaNumCtxChange: (Int) -> Unit,
  onOllamaTopPChange: (Float) -> Unit,
  onOllamaRepeatPenaltyChange: (Float) -> Unit
) {
  val colors = MaterialTheme.keyChatColors
  var query by remember { mutableStateOf("") }
  var addTarget by remember { mutableStateOf<ProviderEntity?>(null) }
  var newModelId by remember { mutableStateOf("") }

  WorkspaceCard(title = "BYOK Providers & Connections") {
    Text(
      text = "Add Ollama (local/LAN/Tailscale), OpenAI, Groq, OpenRouter, DeepSeek, LM Studio, or any OpenAI-compatible LLM using your own API key or host URL.",
      style = MaterialTheme.typography.bodySmall,
      color = colors.mutedInk
    )
    Spacer(modifier = Modifier.height(10.dp))
    Button(
      onClick = onAddProvider,
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth().testTag("settings_add_provider_button")
    ) {
      Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.width(6.dp))
      Text("Add LLM Provider (BYOK)")
    }
  }

  if (providers.isNotEmpty()) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("Configured Providers", style = MaterialTheme.typography.titleSmall, color = colors.mutedInk)
      providers.forEach { p ->
        ProviderCardRow(
          provider = p,
          hasKey = keyStatusMap[p.id] == true,
          maskedKey = maskedKeysMap[p.id].orEmpty(),
          onEdit = { onEditProvider(p) },
          onSetDefault = { onSetDefaultProvider(p) }
        )
      }
    }

    OutlinedTextField(
      value = query,
      onValueChange = { query = it },
      placeholder = { Text("Search models across all providers…") },
      leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
      singleLine = true,
      shape = RoundedCornerShape(14.dp),
      modifier = Modifier.fillMaxWidth().testTag("manage_models_search")
    )

    val q = query.trim().lowercase()
    providers.forEach { provider ->
      val models = remember(provider.cachedModels, provider.defaultModel, q) {
        val list = (provider.modelList + listOfNotNull(provider.defaultModel.takeIf { it.isNotBlank() })).distinct()
        if (q.isEmpty()) list else list.filter { it.lowercase().contains(q) || provider.name.lowercase().contains(q) }
      }
      WorkspaceCard {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(provider.name, style = MaterialTheme.typography.titleSmall)
            Text(
              text = provider.baseUrl,
              style = MaterialTheme.typography.labelSmall,
              color = colors.mutedInk,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
          Row {
            IconButton(onClick = { onRefreshProvider(provider) }) {
              Icon(Icons.Rounded.Sync, contentDescription = "Sync models from ${provider.name}", tint = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = { addTarget = provider; newModelId = "" }) {
              Icon(Icons.Rounded.Add, contentDescription = "Add model to ${provider.name}")
            }
          }
        }
        Spacer(modifier = Modifier.height(6.dp))
        if (models.isEmpty()) {
          Text(
            "No models saved yet. Tap sync to load models from your server, or + to add one.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.mutedInk
          )
        } else {
          models.forEach { modelId ->
            val isCurrent = provider.id == activeProviderId && modelId == activeModelId
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(if (isCurrent) colors.accentSoft else androidx.compose.ui.graphics.Color.Transparent)
                .clickable { onSelectModel(provider, modelId) }
                .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                text = modelId,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              if (isCurrent) {
                Text("Active", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
              }
              IconButton(onClick = { onRemoveModel(provider, modelId) }) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove $modelId", tint = colors.mutedInk, modifier = Modifier.size(18.dp))
              }
            }
          }
        }
      }
    }

    val hasOllama = remember(providers) {
      providers.any { it.protocolType == ProtocolType.OLLAMA_NATIVE || it.presetId.contains("ollama", true) }
    }
    if (hasOllama) {
      WorkspaceCard(title = "Ollama Runtime Options") {
        Text("Keep model in memory (keep_alive)", style = MaterialTheme.typography.bodyMedium)
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf("0" to "Unload", "5m" to "5m", "15m" to "15m", "1h" to "1h", "-1" to "Forever").forEach { (value, label) ->
            FilterChip(
              selected = settings.ollamaKeepAlive == value,
              onClick = { onOllamaKeepAliveChange(value) },
              label = { Text(label) }
            )
          }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text("Context window (num_ctx)", style = MaterialTheme.typography.bodyMedium)
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf(0 to "Default", 2048 to "2K", 4096 to "4K", 8192 to "8K", 16384 to "16K", 32768 to "32K").forEach { (value, label) ->
            FilterChip(
              selected = settings.ollamaNumCtx == value,
              onClick = { onOllamaNumCtxChange(value) },
              label = { Text(label) }
            )
          }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text("Top-P", style = MaterialTheme.typography.bodyMedium)
          Text(String.format("%.2f", settings.ollamaTopP), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
          value = settings.ollamaTopP,
          onValueChange = { onOllamaTopPChange((it * 20f).roundToInt() / 20f) },
          valueRange = 0.1f..1.0f
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text("Repeat penalty", style = MaterialTheme.typography.bodyMedium)
          Text(String.format("%.2f", settings.ollamaRepeatPenalty), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
          value = settings.ollamaRepeatPenalty,
          onValueChange = { onOllamaRepeatPenaltyChange((it * 20f).roundToInt() / 20f) },
          valueRange = 0.5f..2.0f
        )
      }
    }
  } else {
    EmptyWorkspaceCard(
      title = "No providers configured",
      description = "Tap \"Add LLM Provider (BYOK)\" above to connect Ollama, OpenAI, or any other LLM."
    )
  }

  addTarget?.let { target ->
    AlertDialog(
      onDismissRequest = { addTarget = null },
      title = { Text("Add model to ${target.name}") },
      text = {
        OutlinedTextField(
          value = newModelId,
          onValueChange = { newModelId = it },
          label = { Text("Model ID") },
          placeholder = { Text("e.g. gemma3:1b, qwen3:8b") },
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth()
        )
      },
      confirmButton = {
        TextButton(
          enabled = newModelId.isNotBlank(),
          onClick = { onAddCustomModel(target, newModelId); addTarget = null }
        ) { Text("Add") }
      },
      dismissButton = { TextButton(onClick = { addTarget = null }) { Text("Cancel") } }
    )
  }
}
