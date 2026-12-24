package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ProtocolType
import com.example.data.local.ProviderEntity
import com.example.ui.theme.keyChatColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ModelPickerSheet(
  providers: List<ProviderEntity>,
  activeProviderId: String,
  activeModelId: String,
  keyStatusMap: Map<String, Boolean>,
  onSelectModel: (ProviderEntity, String) -> Unit,
  onAddProvider: () -> Unit,
  onEditProvider: (ProviderEntity) -> Unit,
  onDismiss: () -> Unit
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val colors = MaterialTheme.keyChatColors
  var customModelInput by remember { mutableStateOf("") }
  val activeProvider = providers.find { it.id == activeProviderId } ?: providers.firstOrNull()

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    contentColor = MaterialTheme.colorScheme.onSurface
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 20.dp)
        .padding(bottom = 20.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Text(
          text = "Select model",
          style = MaterialTheme.typography.titleLarge
        )
        TextButton(
          onClick = {
            onDismiss()
            onAddProvider()
          },
          modifier = Modifier.testTag("sheet_add_provider_button")
        ) {
          Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Add")
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        items(providers, key = { it.id }) { provider ->
          val hasKey = keyStatusMap[provider.id] == true
          val needsKey = provider.requiresApiKey && !hasKey
          val isSelectedProvider = provider.id == activeProviderId

          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = if (isSelectedProvider) colors.accentSoft.copy(alpha = 0.45f) else colors.sidebar,
            border = BorderStroke(
              1.dp,
              if (isSelectedProvider) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else colors.border
            )
          ) {
            Column(modifier = Modifier.padding(14.dp)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
              ) {
                Box(
                  modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface),
                  contentAlignment = Alignment.Center
                ) {
                  Icon(
                    imageVector = if (provider.protocolType == ProtocolType.OLLAMA_NATIVE) {
                      Icons.Rounded.Computer
                    } else {
                      Icons.Rounded.CloudQueue
                    },
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                  )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = provider.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                  ) {
                    Text(
                      text = if (needsKey) "API key required"
                      else if (hasKey) "Key saved securely"
                      else "No key needed",
                      style = MaterialTheme.typography.labelSmall,
                      color = if (needsKey) MaterialTheme.colorScheme.primary else colors.success
                    )
                  }
                }
                TextButton(
                  onClick = {
                    onDismiss()
                    onEditProvider(provider)
                  }
                ) {
                  Icon(
                    imageVector = if (needsKey) Icons.Rounded.Key else Icons.Rounded.Settings,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(if (needsKey) "Key" else "Edit")
                }
              }

              val models = remember(provider.cachedModels, provider.defaultModel) {
                (listOf(provider.defaultModel) + provider.modelList)
                  .map { it.trim() }
                  .filter { it.isNotEmpty() }
                  .distinct()
                  .take(8)
              }

              if (models.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                  models.forEach { model ->
                    val selected = isSelectedProvider && model == activeModelId
                    Surface(
                      onClick = {
                        onSelectModel(provider, model)
                        onDismiss()
                      },
                      shape = RoundedCornerShape(12.dp),
                      color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                      border = BorderStroke(
                        1.dp,
                        if (selected) MaterialTheme.colorScheme.primary else colors.border
                      )
                    ) {
                      Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                      ) {
                        if (selected) {
                          Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(14.dp)
                          )
                        }
                        Text(
                          text = model.substringAfterLast('/'),
                          style = MaterialTheme.typography.labelMedium,
                          color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }

        if (activeProvider != null) {
          item {
            Spacer(modifier = Modifier.height(4.dp))
            HorizontalDivider(color = colors.border)
            Spacer(modifier = Modifier.height(10.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              OutlinedTextField(
                value = customModelInput,
                onValueChange = { customModelInput = it },
                placeholder = { Text("Or type any model ID…") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f)
              )
              Surface(
                onClick = {
                  val m = customModelInput.trim()
                  if (m.isNotEmpty()) {
                    onSelectModel(activeProvider, m)
                    onDismiss()
                  }
                },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primary,
                enabled = customModelInput.isNotBlank()
              ) {
                Text(
                  text = "Use",
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.onPrimary,
                  modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)
                )
              }
            }
          }
        }
      }
    }
  }
}
