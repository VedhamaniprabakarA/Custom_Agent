package com.jarvis.aiagent.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.aiagent.agent.AgentUiState
import com.jarvis.aiagent.model.ModelConfig
import com.jarvis.aiagent.model.ModelTestStatus
import com.jarvis.aiagent.model.ProviderType
import com.jarvis.aiagent.ui.components.EmptyState
import com.jarvis.aiagent.ui.components.GlassCard
import com.jarvis.aiagent.ui.components.ModelCard
import com.jarvis.aiagent.ui.components.NeonButton
import com.jarvis.aiagent.ui.components.SectionHeader
import com.jarvis.aiagent.ui.components.SystemStatusIndicator
import com.jarvis.aiagent.ui.theme.JarvisIcons
import com.jarvis.aiagent.ui.theme.JarvisTheme

private fun defaultModelIdFor(provider: ProviderType): String = when (provider) {
    ProviderType.OPENAI -> "gpt-4o-mini"
    ProviderType.GROQ -> "llama-3.3-70b-versatile"
    ProviderType.GEMINI -> "gemini-2.5-flash"
    ProviderType.ANTHROPIC -> "claude-3-5-sonnet-latest"
    ProviderType.DEEPSEEK -> "deepseek-chat"
    ProviderType.OLLAMA -> "llama3.2"
    ProviderType.OPENROUTER -> "openai/gpt-4o-mini"
    ProviderType.MISTRAL -> "mistral-small-latest"
    ProviderType.CUSTOM -> "gpt-4o-mini"
}

@Composable
fun ModelsScreen(
    state: AgentUiState,
    onSelectModel: (ModelConfig) -> Unit,
    onAddModel: (label: String, provider: ProviderType, modelId: String, endpoint: String, apiKey: String) -> Unit,
    onUpdateModel: (id: String, label: String, provider: ProviderType, modelId: String, endpoint: String, apiKey: String) -> Unit,
    onDeleteModel: (String) -> Unit,
    onTestModel: (ModelConfig) -> Unit,
    onFetchOllamaModels: (modelId: String, endpoint: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = JarvisTheme.colors
    val scroll = rememberScrollState()

    var showEditor by remember { mutableStateOf(false) }
    var editingModel by remember { mutableStateOf<ModelConfig?>(null) }
    var presetProvider by remember { mutableStateOf(ProviderType.OPENAI) }

    val primaryProviders = remember {
        listOf(
            ProviderType.OPENAI,
            ProviderType.GROQ,
            ProviderType.GEMINI,
            ProviderType.ANTHROPIC,
            ProviderType.DEEPSEEK,
            ProviderType.OLLAMA
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Security reassurance header
        GlassCard(
            borderColor = colors.cyanBorder.copy(alpha = 0.4f),
            contentPadding = PaddingValues(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Encrypted Local Registry",
                        color = colors.primaryText,
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = 14.sp
                    )
                    Text(
                        text = "API keys are masked everywhere and redacted from all error logs.",
                        color = colors.secondaryText,
                        fontSize = 11.5.sp
                    )
                }
                Spacer(Modifier.width(8.dp))
                NeonButton(
                    text = "Add",
                    icon = JarvisIcons.Plus,
                    onClick = {
                        editingModel = null
                        presetProvider = ProviderType.OPENAI
                        showEditor = true
                    },
                    modifier = Modifier.height(36.dp)
                )
            }
        }

        // Quick Provider Setup Chips
        SectionHeader(title = "Supported Providers")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            primaryProviders.forEach { p ->
                val configured = state.models.any { it.provider == p }
                Surface(
                    color = if (configured) colors.cyan.copy(alpha = 0.14f) else colors.surface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (configured) colors.cyanBorder else colors.border),
                    modifier = Modifier.clickable {
                        editingModel = null
                        presetProvider = p
                        showEditor = true
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = p.label.substringBefore(" ("),
                            color = if (configured) colors.cyan else colors.primaryText,
                            style = MaterialTheme.typography.labelLarge,
                            fontSize = 12.sp
                        )
                        if (configured) {
                            SystemStatusIndicator(label = "SET", color = colors.success, compact = true)
                        }
                    }
                }
            }
        }

        // Configured Models
        SectionHeader(
            title = "Configured Models",
            trailing = {
                Text(
                    text = "${state.models.size} total",
                    color = colors.secondaryText,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
            }
        )

        if (state.models.isEmpty()) {
            GlassCard(contentPadding = PaddingValues(12.dp)) {
                EmptyState(
                    title = "No AI models configured",
                    description = "Connect OpenAI, Groq, Gemini, Claude, DeepSeek, or a local Ollama server to bring Jarvis online.",
                    icon = JarvisIcons.Database,
                    actionLabel = "Add First Model",
                    onAction = {
                        editingModel = null
                        presetProvider = ProviderType.GEMINI
                        showEditor = true
                    }
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                state.models.forEach { model ->
                    val testStatus = state.modelTestStatuses[model.id] ?: ModelTestStatus.Untested
                    val ollamaList = state.ollamaModels[model.id].orEmpty()
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ModelCard(
                            model = model,
                            isActive = state.selectedModel?.id == model.id,
                            testStatus = testStatus,
                            ollamaModels = ollamaList,
                            onSelect = { onSelectModel(model) },
                            onTest = {
                                onTestModel(model)
                                if (model.provider == ProviderType.OLLAMA) {
                                    onFetchOllamaModels(model.id, model.endpoint)
                                }
                            },
                            onEdit = {
                                editingModel = model
                                presetProvider = model.provider
                                showEditor = true
                            },
                            onDelete = { onDeleteModel(model.id) }
                        )
                    }
                }
            }
        }

        // Ollama Local Info Hint
        GlassCard(contentPadding = PaddingValues(14.dp)) {
            Text(
                text = "LOCAL OLLAMA GUIDE",
                color = colors.cyan,
                style = MaterialTheme.typography.labelSmall
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Run Ollama on your LAN machine with OLLAMA_HOST=0.0.0.0:11434 and enter your PC's local IP (e.g. http://192.168.1.100:11434). No API key required.",
                color = colors.secondaryText,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 12.sp
            )
        }

        Spacer(Modifier.height(8.dp))
    }

    if (showEditor) {
        ModelEditorDialog(
            existing = editingModel,
            initialProvider = presetProvider,
            onDismiss = { showEditor = false },
            onSave = { label, provider, modelId, endpoint, apiKey ->
                val cur = editingModel
                if (cur == null) {
                    onAddModel(label, provider, modelId, endpoint, apiKey)
                } else {
                    onUpdateModel(cur.id, label, provider, modelId, endpoint, apiKey)
                }
                showEditor = false
            }
        )
    }
}

@Composable
private fun ModelEditorDialog(
    existing: ModelConfig?,
    initialProvider: ProviderType,
    onDismiss: () -> Unit,
    onSave: (label: String, provider: ProviderType, modelId: String, endpoint: String, apiKey: String) -> Unit
) {
    val colors = JarvisTheme.colors
    var provider by remember(existing, initialProvider) {
        mutableStateOf(existing?.provider ?: initialProvider)
    }
    var label by remember(existing, initialProvider) {
        mutableStateOf(existing?.label ?: "${initialProvider.label.substringBefore(" (")} Primary")
    }
    var modelId by remember(existing, initialProvider) {
        mutableStateOf(existing?.modelId ?: defaultModelIdFor(initialProvider))
    }
    var endpoint by remember(existing, initialProvider) {
        mutableStateOf(existing?.endpoint ?: initialProvider.defaultEndpoint)
    }
    var apiKey by remember(existing) { mutableStateOf("") }
    var providerMenuOpen by remember { mutableStateOf(false) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.cyan,
        unfocusedBorderColor = colors.border,
        focusedTextColor = colors.primaryText,
        unfocusedTextColor = colors.primaryText,
        focusedLabelColor = colors.cyan,
        unfocusedLabelColor = colors.secondaryText
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Text(
                text = if (existing == null) "Add AI Model" else "Edit AI Model",
                color = colors.primaryText,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box {
                    OutlinedButton(
                        onClick = { providerMenuOpen = true },
                        border = BorderStroke(1.dp, colors.cyanBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Provider: ${provider.label}", color = colors.primaryText)
                    }
                    DropdownMenu(
                        expanded = providerMenuOpen,
                        onDismissRequest = { providerMenuOpen = false },
                        modifier = Modifier.background(colors.elevatedSurface)
                    ) {
                        ProviderType.entries.forEach { p ->
                            DropdownMenuItem(
                                text = { Text(p.label, color = colors.primaryText) },
                                onClick = {
                                    provider = p
                                    endpoint = p.defaultEndpoint
                                    if (existing == null) {
                                        modelId = defaultModelIdFor(p)
                                        label = "${p.label.substringBefore(" (")} Primary"
                                    }
                                    providerMenuOpen = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = modelId,
                    onValueChange = { modelId = it },
                    label = { Text("Model ID") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = endpoint,
                    onValueChange = { endpoint = it },
                    label = { Text("API Base URL") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = {
                        Text(
                            when {
                                existing != null && existing.apiKey.isNotBlank() -> "New API Key (leave blank to keep)"
                                provider == ProviderType.OLLAMA -> "API Key (optional)"
                                else -> "API Key"
                            }
                        )
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            NeonButton(
                text = if (existing == null) "Save Model" else "Update",
                enabled = label.isNotBlank() && modelId.isNotBlank() && endpoint.isNotBlank(),
                onClick = { onSave(label, provider, modelId, endpoint, apiKey) }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.secondaryText)
            }
        }
    )
}
