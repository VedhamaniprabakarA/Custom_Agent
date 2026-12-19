package com.jarvis.aiagent.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.aiagent.agent.AgentUiState
import com.jarvis.aiagent.model.ActionStatus
import com.jarvis.aiagent.model.JarvisCoreState
import com.jarvis.aiagent.model.TranscriptItem
import com.jarvis.aiagent.ui.components.AgentStatusCard
import com.jarvis.aiagent.ui.components.ErrorState
import com.jarvis.aiagent.ui.components.GlassCard
import com.jarvis.aiagent.ui.components.JarvisOrb
import com.jarvis.aiagent.ui.components.NeonButton
import com.jarvis.aiagent.ui.components.QuickActionButton
import com.jarvis.aiagent.ui.components.SectionHeader
import com.jarvis.aiagent.ui.components.SystemStatusIndicator
import com.jarvis.aiagent.ui.components.jarvisStateColor
import com.jarvis.aiagent.ui.theme.JarvisIcons
import com.jarvis.aiagent.ui.theme.JarvisTheme
import java.util.Calendar

@Composable
fun HomeScreen(
    state: AgentUiState,
    onQuickCommand: (String) -> Unit,
    onVoiceActivate: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenVoice: () -> Unit,
    onOpenAgents: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = JarvisTheme.colors
    val scroll = rememberScrollState()
    var quickInput by remember { mutableStateOf("") }

    val greeting = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when (hour) {
            in 5..11 -> "Good Morning, Sir."
            in 12..16 -> "Good Afternoon, Sir."
            else -> "Good Evening, Sir."
        }
    }

    val recentActivity = remember(state.transcript) {
        state.transcript.takeLast(4).reversed()
    }

    val submitQuick: () -> Unit = {
        val text = quickInput.trim()
        if (text.isNotEmpty()) {
            quickInput = ""
            onQuickCommand(text)
            onOpenChat()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Greeting & live telemetry line
        Column {
            Text(
                text = greeting,
                color = colors.primaryText,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = state.voiceStatus.ifBlank { state.statusText },
                color = jarvisStateColor(state.coreState),
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp
            )
        }

        if (!state.lastError.isNullOrBlank()) {
            ErrorState(
                message = state.lastError,
                onDismiss = onDismissError
            )
        }

        // Center Holographic AI Core
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = jarvisStateColor(state.coreState).copy(alpha = 0.28f),
            contentPadding = PaddingValues(vertical = 20.dp, horizontal = 16.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier.clickable { onOpenVoice() },
                    contentAlignment = Alignment.Center
                ) {
                    JarvisOrb(
                        state = state.coreState,
                        size = 190.dp,
                        audioLevel = state.voiceRms,
                        reduceAnimations = state.reduceAnimations,
                        showStateLabel = true
                    )
                }

                Spacer(Modifier.height(14.dp))

                // State indicator chips showing active core state
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val primaryStates = listOf(
                        JarvisCoreState.IDLE,
                        JarvisCoreState.LISTENING,
                        JarvisCoreState.THINKING,
                        JarvisCoreState.EXECUTING
                    )
                    primaryStates.forEach { s ->
                        val active = state.coreState == s ||
                            (s == JarvisCoreState.THINKING && state.coreState == JarvisCoreState.PROCESSING)
                        val c = jarvisStateColor(s)
                        Surface(
                            color = if (active) c.copy(alpha = 0.16f) else colors.background.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, if (active) c else colors.border)
                        ) {
                            Text(
                                text = s.label,
                                color = if (active) c else colors.secondaryText.copy(alpha = 0.65f),
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 8.5.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    NeonButton(
                        text = if (state.coreState == JarvisCoreState.LISTENING) "Listening…" else "Activate Voice",
                        onClick = onVoiceActivate,
                        icon = JarvisIcons.Voice,
                        accent = if (state.coreState == JarvisCoreState.LISTENING) colors.magenta else colors.cyan,
                        modifier = Modifier.weight(1f)
                    )
                    NeonButton(
                        text = "Open Chat",
                        onClick = onOpenChat,
                        icon = JarvisIcons.Chat,
                        filled = false,
                        accent = colors.blue,
                        modifier = Modifier.weight(0.8f)
                    )
                }
            }
        }

        // Quick Command Input
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = colors.cyanBorder.copy(alpha = 0.45f),
            cornerRadius = 14.dp,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    JarvisIcons.Terminal,
                    contentDescription = null,
                    tint = colors.cyan,
                    modifier = Modifier.size(18.dp)
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (quickInput.isEmpty()) {
                        Text(
                            text = "Quick command (e.g. Open Maps to Airport)…",
                            color = colors.secondaryText,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = quickInput,
                        onValueChange = { quickInput = it },
                        singleLine = true,
                        textStyle = TextStyle(color = colors.primaryText, fontSize = 13.5.sp),
                        cursorBrush = SolidColor(colors.cyan),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { submitQuick() }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(if (quickInput.isNotBlank()) colors.cyan else colors.elevatedSurface)
                        .clickable(enabled = quickInput.isNotBlank()) { submitQuick() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        JarvisIcons.Send,
                        contentDescription = "Send command",
                        tint = if (quickInput.isNotBlank()) colors.background else colors.secondaryText,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Quick Action Shortcuts
        SectionHeader(title = "Quick Actions")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            QuickActionButton(
                label = "Maps Route",
                subtitle = "Navigate fast",
                icon = JarvisIcons.MapPin,
                accent = colors.cyan,
                modifier = Modifier.weight(1f),
                onClick = {
                    onQuickCommand("Open Google Maps and start driving directions to the nearest airport")
                    onOpenChat()
                }
            )
            QuickActionButton(
                label = "Latest Gmail",
                subtitle = "Read inbox",
                icon = JarvisIcons.Mail,
                accent = colors.magenta,
                modifier = Modifier.weight(1f),
                onClick = {
                    onQuickCommand("Open Gmail application and read the latest email")
                    onOpenChat()
                }
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            QuickActionButton(
                label = "Read Screen",
                subtitle = "Inspect UI tree",
                icon = JarvisIcons.Scan,
                accent = colors.blue,
                modifier = Modifier.weight(1f),
                onClick = {
                    onQuickCommand("Read what is currently on my screen")
                    onOpenChat()
                }
            )
            QuickActionButton(
                label = "Installed Apps",
                subtitle = if (state.installedAppsCount > 0) "${state.installedAppsCount} detected" else "Scan device",
                icon = JarvisIcons.Grid,
                accent = colors.success,
                modifier = Modifier.weight(1f),
                onClick = {
                    onQuickCommand("List installed apps on my phone")
                    onOpenChat()
                }
            )
        }

        // Connected AI Model & System Automation Status
        SectionHeader(
            title = "System Telemetry",
            trailing = {
                Text(
                    text = "Manage Models",
                    color = colors.cyan,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable { onOpenModels() }
                )
            }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GlassCard(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(14.dp),
                borderColor = if (state.selectedModel != null) colors.cyanBorder else colors.warning.copy(alpha = 0.5f),
                onClick = onOpenModels
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(JarvisIcons.Database, contentDescription = null, tint = colors.cyan, modifier = Modifier.size(16.dp))
                    SystemStatusIndicator(
                        label = if (state.selectedModel != null) "CONNECTED" else "SETUP",
                        color = if (state.selectedModel != null) colors.success else colors.warning,
                        compact = true
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = state.selectedModel?.label ?: "No Model Selected",
                    color = colors.primaryText,
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 13.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = state.selectedModel?.let { "${it.provider.label} · ${it.modelId}" } ?: "Tap to configure API",
                    color = colors.secondaryText,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            GlassCard(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(14.dp),
                borderColor = if (state.accessibilityEnabled) colors.success.copy(alpha = 0.45f) else colors.warning.copy(alpha = 0.45f),
                onClick = { if (state.accessibilityEnabled) onOpenAgents() else onOpenAccessibilitySettings() }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        JarvisIcons.Shield,
                        contentDescription = null,
                        tint = if (state.accessibilityEnabled) colors.success else colors.warning,
                        modifier = Modifier.size(16.dp)
                    )
                    SystemStatusIndicator(
                        label = if (state.accessibilityEnabled) "READY" else "OFF",
                        color = if (state.accessibilityEnabled) colors.success else colors.warning,
                        compact = true
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Automation Engine",
                    color = colors.primaryText,
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 13.5.sp,
                    maxLines = 1
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (state.accessibilityEnabled) "Accessibility active" else "Tap to enable service",
                    color = colors.secondaryText,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Recent AI Activity
        SectionHeader(
            title = "Recent Activity",
            trailing = {
                Text(
                    text = "View All",
                    color = colors.cyan,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable { onOpenAgents() }
                )
            }
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            recentActivity.forEach { item ->
                when (item) {
                    is TranscriptItem.ActionCard -> {
                        val statusLabel = when (item.status) {
                            ActionStatus.PENDING_APPROVAL -> "WAITING"
                            ActionStatus.RUNNING -> "RUNNING"
                            ActionStatus.COMPLETED -> "COMPLETED"
                            ActionStatus.FAILED -> "FAILED"
                            ActionStatus.DECLINED -> "FAILED"
                        }
                        AgentStatusCard(
                            title = item.call.name,
                            subtitle = item.result?.take(90) ?: "Automation tool invocation",
                            statusLabel = statusLabel,
                            icon = JarvisIcons.Bolt,
                            onClick = onOpenAgents
                        )
                    }
                    is TranscriptItem.ChatBubble -> {
                        GlassCard(
                            contentPadding = PaddingValues(12.dp),
                            borderColor = if (item.isError) colors.error.copy(alpha = 0.45f) else colors.border,
                            onClick = onOpenChat
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                item.isError -> colors.error
                                                item.isUser -> colors.magenta
                                                else -> colors.cyan
                                            }
                                        )
                                )
                                Text(
                                    text = item.text,
                                    color = colors.primaryText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}
