package com.jarvis.aiagent.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.aiagent.agent.AgentUiState
import com.jarvis.aiagent.model.ActionStatus
import com.jarvis.aiagent.model.TranscriptItem
import com.jarvis.aiagent.ui.components.AgentStatusCard
import com.jarvis.aiagent.ui.components.EmptyState
import com.jarvis.aiagent.ui.components.GlassCard
import com.jarvis.aiagent.ui.components.LoadingIndicator
import com.jarvis.aiagent.ui.components.NeonButton
import com.jarvis.aiagent.ui.components.QuickActionButton
import com.jarvis.aiagent.ui.components.SectionHeader
import com.jarvis.aiagent.ui.components.SystemStatusIndicator
import com.jarvis.aiagent.ui.theme.JarvisIcons
import com.jarvis.aiagent.ui.theme.JarvisTheme

private data class AgentDescriptor(
    val title: String,
    val subtitle: String,
    val toolKey: String,
    val icon: ImageVector,
    val prompt: String,
    val needsAccessibility: Boolean
)

@Composable
fun AgentsScreen(
    state: AgentUiState,
    onRunShortcut: (String) -> Unit,
    onStopTask: () -> Unit,
    onToggleAutoSafe: (Boolean) -> Unit,
    onDecideAction: (String, Boolean) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = JarvisTheme.colors
    val scroll = rememberScrollState()

    val actionHistory = remember(state.transcript) {
        state.transcript.filterIsInstance<TranscriptItem.ActionCard>().reversed()
    }
    val completedCount = remember(actionHistory) { actionHistory.count { it.status == ActionStatus.COMPLETED } }
    val failedCount = remember(actionHistory) {
        actionHistory.count { it.status == ActionStatus.FAILED || it.status == ActionStatus.DECLINED }
    }
    val waitingCard = remember(actionHistory) {
        actionHistory.firstOrNull { it.status == ActionStatus.PENDING_APPROVAL }
    }

    val agents = remember {
        listOf(
            AgentDescriptor(
                title = "Maps Navigator",
                subtitle = "Launch turn-by-turn routes & transit",
                toolKey = "maps_directions",
                icon = JarvisIcons.MapPin,
                prompt = "Open Google Maps and start driving directions to the nearest airport",
                needsAccessibility = false
            ),
            AgentDescriptor(
                title = "Gmail Reader",
                subtitle = "Open Gmail, inspect & summarize mail",
                toolKey = "open_app",
                icon = JarvisIcons.Mail,
                prompt = "Open Gmail application and read the latest email",
                needsAccessibility = true
            ),
            AgentDescriptor(
                title = "Screen Inspector",
                subtitle = "Read live UI hierarchy & active app",
                toolKey = "read_screen",
                icon = JarvisIcons.Scan,
                prompt = "Read what is currently on my screen",
                needsAccessibility = true
            ),
            AgentDescriptor(
                title = "App Launcher",
                subtitle = "Discover & open installed Android apps",
                toolKey = "list_apps",
                icon = JarvisIcons.Grid,
                prompt = "List installed apps on my phone",
                needsAccessibility = false
            ),
            AgentDescriptor(
                title = "Gesture Controller",
                subtitle = "Automated tap, type & swipe engine",
                toolKey = "tap",
                icon = JarvisIcons.Bolt,
                prompt = "Read what is currently on my screen and tell me what buttons are available",
                needsAccessibility = true
            ),
            AgentDescriptor(
                title = "Web Controller",
                subtitle = "Open HTTP(S) links & web dashboards",
                toolKey = "open_url",
                icon = JarvisIcons.Globe,
                prompt = "Open https://news.google.com in the browser",
                needsAccessibility = false
            )
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Accessibility Readiness Banner
        if (!state.accessibilityEnabled) {
            GlassCard(
                borderColor = colors.warning.copy(alpha = 0.55f),
                contentPadding = PaddingValues(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(JarvisIcons.Warning, contentDescription = null, tint = colors.warning, modifier = Modifier.size(20.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Accessibility Service Disabled",
                            color = colors.primaryText,
                            style = MaterialTheme.typography.titleMedium,
                            fontSize = 13.5.sp
                        )
                        Text(
                            text = "Required for reading screens, tapping, typing & scrolling across apps.",
                            color = colors.secondaryText,
                            fontSize = 11.5.sp
                        )
                    }
                    NeonButton(
                        text = "Enable",
                        onClick = onOpenAccessibilitySettings,
                        accent = colors.warning,
                        modifier = Modifier.height(34.dp)
                    )
                }
            }
        }

        // Current Running Task Card
        if (state.busy || waitingCard != null) {
            GlassCard(
                elevated = true,
                borderColor = if (waitingCard != null) colors.warning.copy(alpha = 0.7f) else colors.cyan.copy(alpha = 0.7f),
                contentPadding = PaddingValues(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        LoadingIndicator(
                            size = 20.dp,
                            color = if (waitingCard != null) colors.warning else colors.cyan,
                            strokeWidth = 2.dp
                        )
                        Column {
                            Text(
                                text = if (waitingCard != null) "Approval Required" else "Active Execution",
                                color = colors.primaryText,
                                style = MaterialTheme.typography.titleMedium,
                                fontSize = 13.5.sp
                            )
                            Text(
                                text = state.activeToolName?.let { "Tool: $it · ${state.statusText}" } ?: state.statusText,
                                color = colors.secondaryText,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp
                            )
                        }
                    }
                    NeonButton(
                        text = "Stop",
                        onClick = onStopTask,
                        filled = false,
                        accent = colors.error,
                        modifier = Modifier.height(32.dp)
                    )
                }
            }
        }

        // Stats Summary Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricTile(
                label = "ENGINE",
                value = if (state.accessibilityEnabled) "READY" else "LIMITED",
                color = if (state.accessibilityEnabled) colors.success else colors.warning,
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "COMPLETED",
                value = completedCount.toString(),
                color = colors.cyan,
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "FAILED",
                value = failedCount.toString(),
                color = if (failedCount > 0) colors.error else colors.secondaryText,
                modifier = Modifier.weight(1f)
            )
        }

        // Auto-Safe Execution Toggle
        GlassCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto-Run Safe Actions",
                        color = colors.primaryText,
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = 13.5.sp
                    )
                    Text(
                        text = "Automatically execute open_app, read_screen, maps, swipe & wait steps.",
                        color = colors.secondaryText,
                        fontSize = 11.5.sp
                    )
                }
                Switch(
                    checked = state.autoSafeSteps,
                    onCheckedChange = onToggleAutoSafe,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.background,
                        checkedTrackColor = colors.cyan,
                        uncheckedThumbColor = colors.secondaryText,
                        uncheckedTrackColor = colors.elevatedSurface
                    )
                )
            }
        }

        // App Automation Shortcuts
        SectionHeader(title = "Automation Shortcuts")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            QuickActionButton(
                label = "YouTube",
                subtitle = "Launch app",
                icon = JarvisIcons.Bolt,
                accent = colors.magenta,
                modifier = Modifier.weight(1f),
                onClick = { onRunShortcut("Open YouTube") }
            )
            QuickActionButton(
                label = "Settings",
                subtitle = "System app",
                icon = JarvisIcons.Settings,
                accent = colors.blue,
                modifier = Modifier.weight(1f),
                onClick = { onRunShortcut("Open Android Settings") }
            )
            QuickActionButton(
                label = "WhatsApp",
                subtitle = "Messaging",
                icon = JarvisIcons.Chat,
                accent = colors.success,
                modifier = Modifier.weight(1f),
                onClick = { onRunShortcut("Open WhatsApp") }
            )
        }

        // Available AI Agents
        SectionHeader(title = "Available Agents")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            agents.forEach { agent ->
                val isRunning = state.busy && state.activeToolName == agent.toolKey
                val statusLabel = when {
                    isRunning -> "RUNNING"
                    agent.needsAccessibility && !state.accessibilityEnabled -> "WAITING"
                    else -> "READY"
                }
                AgentStatusCard(
                    title = agent.title,
                    subtitle = agent.subtitle,
                    statusLabel = statusLabel,
                    icon = agent.icon,
                    onClick = {
                        if (agent.needsAccessibility && !state.accessibilityEnabled) {
                            onOpenAccessibilitySettings()
                        } else {
                            onRunShortcut(agent.prompt)
                        }
                    }
                )
            }
        }

        // Execution History
        SectionHeader(
            title = "Execution History",
            trailing = {
                SystemStatusIndicator(
                    label = "${actionHistory.size} TOOLS",
                    color = colors.cyan,
                    compact = true
                )
            }
        )
        if (actionHistory.isEmpty()) {
            GlassCard(contentPadding = PaddingValues(10.dp)) {
                EmptyState(
                    title = "No tool executions yet",
                    description = "Run any automation shortcut or ask Jarvis to operate an app to see live tool traces here.",
                    icon = JarvisIcons.Terminal
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                actionHistory.forEach { card ->
                    val statusLabel = when (card.status) {
                        ActionStatus.PENDING_APPROVAL -> "WAITING"
                        ActionStatus.RUNNING -> "RUNNING"
                        ActionStatus.COMPLETED -> "COMPLETED"
                        ActionStatus.FAILED -> "FAILED"
                        ActionStatus.DECLINED -> "FAILED"
                    }
                    val detail = buildString {
                        append("args: ")
                        append(card.call.arguments.toString(2))
                        if (!card.result.isNullOrBlank()) {
                            append("\nresult: ")
                            append(card.result)
                        }
                    }
                    AgentStatusCard(
                        title = card.call.name,
                        subtitle = if (card.autoExecuted) "Autonomous execution" else "User-verified execution",
                        statusLabel = statusLabel,
                        icon = JarvisIcons.Terminal,
                        detail = detail,
                        trailingActions = if (card.status == ActionStatus.PENDING_APPROVAL) {
                            {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    NeonButton(
                                        text = "Approve & Run",
                                        onClick = { onDecideAction(card.itemId, true) },
                                        accent = colors.cyan,
                                        modifier = Modifier.height(32.dp)
                                    )
                                    NeonButton(
                                        text = "Decline",
                                        onClick = { onDecideAction(card.itemId, false) },
                                        filled = false,
                                        accent = colors.error,
                                        modifier = Modifier.height(32.dp)
                                    )
                                }
                            }
                        } else null
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    val colors = JarvisTheme.colors
    GlassCard(
        modifier = modifier,
        contentPadding = PaddingValues(12.dp)
    ) {
        Text(
            text = label,
            color = colors.secondaryText,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 9.sp
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            color = color,
            style = MaterialTheme.typography.titleMedium,
            fontFamily = FontFamily.Monospace,
            fontSize = 14.sp
        )
    }
}
