package com.jarvis.aiagent.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.aiagent.agent.AgentUiState
import com.jarvis.aiagent.model.ActionStatus
import com.jarvis.aiagent.model.ModelConfig
import com.jarvis.aiagent.model.TranscriptItem
import com.jarvis.aiagent.ui.components.AgentStatusCard
import com.jarvis.aiagent.ui.components.ChatBubble
import com.jarvis.aiagent.ui.components.EmptyState
import com.jarvis.aiagent.ui.components.LoadingIndicator
import com.jarvis.aiagent.ui.components.MessageComposer
import com.jarvis.aiagent.ui.components.NeonButton
import com.jarvis.aiagent.ui.theme.JarvisIcons
import com.jarvis.aiagent.ui.theme.JarvisTheme
import com.jarvis.aiagent.voice.VoiceState

@Composable
fun ChatScreen(
    state: AgentUiState,
    onSendPrompt: (text: String, attachmentName: String?, attachmentContent: String?) -> Unit,
    onVoiceClick: () -> Unit,
    onStopTask: () -> Unit,
    onRegenerateLast: () -> Unit,
    onNewConversation: () -> Unit,
    onSelectModel: (ModelConfig) -> Unit,
    onOpenModels: () -> Unit,
    onDecideAction: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = JarvisTheme.colors
    val context = LocalContext.current
    val listState = rememberLazyListState()

    var input by remember { mutableStateOf("") }
    var modelMenuExpanded by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    var attachmentName by remember { mutableStateOf<String?>(null) }
    var attachmentContent by remember { mutableStateOf<String?>(null) }
    var attachmentNotice by remember { mutableStateOf<String?>(null) }

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val resolver = context.contentResolver
            var displayName = "attachment.txt"
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    displayName = c.getString(0) ?: displayName
                }
            }
            val text = resolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                val buf = CharArray(8192)
                val read = reader.read(buf)
                if (read > 0) String(buf, 0, read) else ""
            }.orEmpty()
            if (text.isBlank()) {
                attachmentNotice = "Selected file is empty or unreadable as text."
            } else {
                attachmentName = displayName
                attachmentContent = text
                attachmentNotice = null
            }
        }.onFailure {
            attachmentNotice = "Could not read file. Choose a text, code, JSON, or markdown file."
        }
    }

    val lastAssistantBubbleIndex = remember(state.transcript) {
        state.transcript.indexOfLast { it is TranscriptItem.ChatBubble && !it.isUser }
    }
    val hasUserMessage = remember(state.transcript) {
        state.transcript.any { it is TranscriptItem.ChatBubble && it.isUser }
    }

    LaunchedEffect(state.transcript.size, state.busy) {
        if (state.transcript.isNotEmpty()) {
            listState.animateScrollToItem(state.transcript.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
    ) {
        // Model selector & session bar
        Surface(
            color = colors.surface.copy(alpha = 0.88f),
            border = BorderStroke(0.5.dp, colors.border)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box {
                    Surface(
                        color = colors.elevatedSurface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (state.selectedModel != null) colors.cyanBorder else colors.warning.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                if (state.models.isEmpty()) onOpenModels() else modelMenuExpanded = true
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(JarvisIcons.Sparkle, contentDescription = null, tint = colors.cyan, modifier = Modifier.size(14.dp))
                            Text(
                                text = state.selectedModel?.label ?: "Configure Model",
                                color = colors.primaryText,
                                style = MaterialTheme.typography.labelLarge,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = modelMenuExpanded,
                        onDismissRequest = { modelMenuExpanded = false },
                        modifier = Modifier.background(colors.elevatedSurface)
                    ) {
                        state.models.forEach { model ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(
                                            text = model.label,
                                            color = if (model.id == state.selectedModel?.id) colors.cyan else colors.primaryText,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp
                                        )
                                        Text(
                                            text = "${model.provider.label} · ${model.modelId}",
                                            color = colors.secondaryText,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.5.sp
                                        )
                                    }
                                },
                                onClick = {
                                    onSelectModel(model)
                                    modelMenuExpanded = false
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "+ Manage models",
                                    color = colors.cyan,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.5.sp
                                )
                            },
                            onClick = {
                                modelMenuExpanded = false
                                onOpenModels()
                            }
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = { showClearDialog = true },
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.elevatedSurface)
                            .border(1.dp, colors.border, RoundedCornerShape(8.dp))
                    ) {
                        Icon(
                            JarvisIcons.Trash,
                            contentDescription = "New session",
                            tint = colors.secondaryText,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = !attachmentNotice.isNullOrBlank()) {
            Surface(
                color = colors.warning.copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = attachmentNotice.orEmpty(),
                        color = colors.warning,
                        fontSize = 11.5.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Dismiss",
                        color = colors.warning,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        modifier = Modifier.clickable { attachmentNotice = null }
                    )
                }
            }
        }

        // Conversation list
        if (state.transcript.isEmpty()) {
            EmptyState(
                title = "Ready for commands",
                description = "Ask Jarvis to answer questions, write code, navigate Maps, read Gmail, or inspect your screen.",
                icon = JarvisIcons.Chat,
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(state.transcript, key = { _, item -> item.id }) { index, item ->
                    when (item) {
                        is TranscriptItem.ChatBubble -> {
                            ChatBubble(
                                item = item,
                                canRegenerate = !state.busy && hasUserMessage && index == lastAssistantBubbleIndex,
                                onRegenerate = onRegenerateLast
                            )
                        }
                        is TranscriptItem.ActionCard -> {
                            val statusLabel = when (item.status) {
                                ActionStatus.PENDING_APPROVAL -> "WAITING"
                                ActionStatus.RUNNING -> "RUNNING"
                                ActionStatus.COMPLETED -> "COMPLETED"
                                ActionStatus.FAILED -> "FAILED"
                                ActionStatus.DECLINED -> "FAILED"
                            }
                            val detailText = buildString {
                                append(item.call.arguments.toString(2))
                                if (!item.result.isNullOrBlank()) {
                                    append("\n\n→ ")
                                    append(item.result)
                                }
                            }
                            AgentStatusCard(
                                title = "Tool · ${item.call.name}",
                                subtitle = if (item.autoExecuted) "Auto-executed safe action" else "Requires approval",
                                statusLabel = statusLabel,
                                icon = JarvisIcons.Bolt,
                                detail = detailText,
                                trailingActions = if (item.status == ActionStatus.PENDING_APPROVAL) {
                                    {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            NeonButton(
                                                text = "Approve & Run",
                                                onClick = { onDecideAction(item.itemId, true) },
                                                icon = JarvisIcons.Check,
                                                accent = colors.cyan,
                                                modifier = Modifier.height(34.dp)
                                            )
                                            NeonButton(
                                                text = "Decline",
                                                onClick = { onDecideAction(item.itemId, false) },
                                                filled = false,
                                                accent = colors.error,
                                                modifier = Modifier.height(34.dp)
                                            )
                                        }
                                    }
                                } else null
                            )
                        }
                    }
                }

                if (state.busy) {
                    item(key = "streaming_indicator") {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.surface)
                                .border(1.dp, colors.cyanBorder, RoundedCornerShape(14.dp))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            LoadingIndicator(size = 18.dp, color = colors.cyan, strokeWidth = 2.dp)
                            Column {
                                Text(
                                    text = "JARVIS",
                                    color = colors.cyan,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 9.sp
                                )
                                Text(
                                    text = state.statusText.ifBlank { "Thinking…" },
                                    color = colors.secondaryText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontSize = 12.5.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        // Fixed bottom composer
        MessageComposer(
            value = input,
            onValueChange = { input = it },
            onSend = {
                val text = input
                val aName = attachmentName
                val aContent = attachmentContent
                input = ""
                attachmentName = null
                attachmentContent = null
                onSendPrompt(text, aName, aContent)
            },
            onVoiceClick = onVoiceClick,
            onAttachClick = {
                docPicker.launch(arrayOf("text/*", "application/json", "application/xml"))
            },
            busy = state.busy,
            isListening = state.voiceState == VoiceState.LISTENING_COMMAND,
            onStopClick = onStopTask,
            attachmentName = attachmentName,
            onClearAttachment = {
                attachmentName = null
                attachmentContent = null
            },
            placeholder = "Ask Jarvis to open Maps, read Gmail, or code…"
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = colors.surface,
            title = { Text("Start New Conversation?", color = colors.primaryText) },
            text = {
                Text(
                    "This clears the current session transcript and short-term conversation memory.",
                    color = colors.secondaryText
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        onNewConversation()
                    }
                ) {
                    Text("Clear & Start New", color = colors.cyan, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel", color = colors.secondaryText)
                }
            }
        )
    }
}
