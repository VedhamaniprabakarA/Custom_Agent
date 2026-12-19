package com.jarvis.aiagent.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.aiagent.R
import com.jarvis.aiagent.agent.AgentUiState
import com.jarvis.aiagent.model.TranscriptItem
import com.jarvis.aiagent.ui.components.GlassCard
import com.jarvis.aiagent.ui.components.NeonButton
import com.jarvis.aiagent.ui.components.SectionHeader
import com.jarvis.aiagent.ui.components.SystemStatusIndicator
import com.jarvis.aiagent.ui.theme.JarvisIcons
import com.jarvis.aiagent.ui.theme.JarvisTheme
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    state: AgentUiState,
    onOpenModels: () -> Unit,
    onToggleAutoSafe: (Boolean) -> Unit,
    onToggleWakeWord: () -> Unit,
    onToggleTts: (Boolean) -> Unit,
    onSpeechRateChange: (Float) -> Unit,
    onSpeechPitchChange: (Float) -> Unit,
    onToggleOverlay: () -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit,
    onToggleReduceAnimations: (Boolean) -> Unit,
    onClearMemory: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onRequestMicPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = JarvisTheme.colors
    val scroll = rememberScrollState()
    var showClearDialog by remember { mutableStateOf(false) }

    val messageCount = remember(state.transcript) {
        state.transcript.count { it is TranscriptItem.ChatBubble }
    }
    val toolCount = remember(state.transcript) {
        state.transcript.count { it is TranscriptItem.ActionCard }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. AI Configuration
        SectionHeader(title = "AI Configuration")
        GlassCard(contentPadding = PaddingValues(0.dp)) {
            SettingsNavRow(
                icon = JarvisIcons.Database,
                title = "AI Models & Providers",
                subtitle = state.selectedModel?.let { "${it.label} (${it.provider.label})" } ?: "No active model",
                badge = "${state.models.size}",
                onClick = onOpenModels
            )
            HorizontalDivider(color = colors.border.copy(alpha = 0.6f))
            SettingsSwitchRow(
                icon = JarvisIcons.Bolt,
                title = "Auto-Execute Safe Steps",
                subtitle = "Run app open, screen read & scroll without prompting",
                checked = state.autoSafeSteps,
                onCheckedChange = onToggleAutoSafe
            )
        }

        // 2. Voice Settings
        SectionHeader(title = "Voice Settings")
        GlassCard(contentPadding = PaddingValues(0.dp)) {
            SettingsSwitchRow(
                icon = JarvisIcons.Voice,
                title = "\"Hey Jarvis\" Wake Service",
                subtitle = "Listen hands-free in background",
                checked = state.voiceEnabled,
                onCheckedChange = { onToggleWakeWord() }
            )
            HorizontalDivider(color = colors.border.copy(alpha = 0.6f))
            SettingsSwitchRow(
                icon = JarvisIcons.VolumeOn,
                title = "Spoken AI Replies (TTS)",
                subtitle = "Read responses aloud using British male voice",
                checked = state.ttsEnabled,
                onCheckedChange = onToggleTts
            )
            HorizontalDivider(color = colors.border.copy(alpha = 0.6f))
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Speech Rate", color = colors.primaryText, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "${(state.speechRate * 100).roundToInt()}%",
                        color = colors.cyan,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp
                    )
                }
                Slider(
                    value = state.speechRate,
                    onValueChange = onSpeechRateChange,
                    valueRange = 0.65f..1.45f,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.cyan,
                        activeTrackColor = colors.cyan,
                        inactiveTrackColor = colors.elevatedSurface
                    )
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Voice Pitch", color = colors.primaryText, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "${(state.speechPitch * 100).roundToInt()}%",
                        color = colors.cyan,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp
                    )
                }
                Slider(
                    value = state.speechPitch,
                    onValueChange = onSpeechPitchChange,
                    valueRange = 0.65f..1.25f,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.cyan,
                        activeTrackColor = colors.cyan,
                        inactiveTrackColor = colors.elevatedSurface
                    )
                )
            }
        }

        // 3. Automation Permissions
        SectionHeader(title = "Automation Permissions")
        GlassCard(contentPadding = PaddingValues(0.dp)) {
            PermissionRow(
                icon = JarvisIcons.Voice,
                title = "Microphone Access",
                granted = state.micGranted,
                onClick = if (state.micGranted) onOpenAppSettings else onRequestMicPermission
            )
            HorizontalDivider(color = colors.border.copy(alpha = 0.6f))
            PermissionRow(
                icon = JarvisIcons.Info,
                title = "Notifications",
                granted = state.notificationsGranted,
                onClick = onOpenAppSettings
            )
            HorizontalDivider(color = colors.border.copy(alpha = 0.6f))
            PermissionRow(
                icon = JarvisIcons.Layers,
                title = "Display Over Other Apps",
                granted = state.overlayEnabled,
                onClick = onOpenOverlaySettings
            )
        }

        // 4. Accessibility Service
        SectionHeader(title = "Accessibility Service")
        GlassCard(contentPadding = PaddingValues(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Jarvis AI Automation Service",
                        color = colors.primaryText,
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = 14.sp
                    )
                    Text(
                        text = if (state.accessibilityEnabled) "Connected and ready to control apps" else "Disabled in Android Settings",
                        color = colors.secondaryText,
                        fontSize = 11.5.sp
                    )
                }
                SystemStatusIndicator(
                    label = if (state.accessibilityEnabled) "ACTIVE" else "OFF",
                    color = if (state.accessibilityEnabled) colors.success else colors.warning,
                    compact = true
                )
            }
            Spacer(Modifier.height(10.dp))
            NeonButton(
                text = "Open Accessibility Settings",
                onClick = onOpenAccessibilitySettings,
                filled = !state.accessibilityEnabled,
                accent = if (state.accessibilityEnabled) colors.cyan else colors.warning,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // 5. Floating Overlay
        SectionHeader(title = "Floating Overlay")
        GlassCard(contentPadding = PaddingValues(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Holographic Quick Bubble",
                        color = colors.primaryText,
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = 14.sp
                    )
                    Text(
                        text = when {
                            !state.overlayEnabled -> "Grant overlay permission to enable"
                            state.overlayActive -> "Running above other apps"
                            else -> "Ready to launch"
                        },
                        color = colors.secondaryText,
                        fontSize = 11.5.sp
                    )
                }
                SystemStatusIndicator(
                    label = if (state.overlayActive) "LIVE" else if (state.overlayEnabled) "READY" else "LOCKED",
                    color = if (state.overlayActive) colors.success else if (state.overlayEnabled) colors.cyan else colors.warning,
                    compact = true
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (state.overlayEnabled) {
                    NeonButton(
                        text = if (state.overlayActive) "Stop Overlay" else "Launch Bubble",
                        onClick = onToggleOverlay,
                        accent = if (state.overlayActive) colors.error else colors.cyan,
                        filled = !state.overlayActive,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    NeonButton(
                        text = "Grant Overlay Permission",
                        onClick = onOpenOverlaySettings,
                        accent = colors.cyan,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 6. Appearance
        SectionHeader(title = "Appearance")
        GlassCard(contentPadding = PaddingValues(0.dp)) {
            SettingsSwitchRow(
                icon = JarvisIcons.Eye,
                title = "Dark Holographic Theme",
                subtitle = "Recommended high-contrast sci-fi dashboard",
                checked = state.darkTheme,
                onCheckedChange = onToggleDarkTheme
            )
            HorizontalDivider(color = colors.border.copy(alpha = 0.6f))
            SettingsSwitchRow(
                icon = JarvisIcons.Sparkle,
                title = "Reduce Animations",
                subtitle = "Minimize orb & waveform motion to save battery",
                checked = state.reduceAnimations,
                onCheckedChange = onToggleReduceAnimations
            )
        }

        // 7. Memory
        SectionHeader(title = "Memory")
        GlassCard(contentPadding = PaddingValues(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Active Session Context",
                        color = colors.primaryText,
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = 14.sp
                    )
                    Text(
                        text = "$messageCount messages · $toolCount tool actions",
                        color = colors.secondaryText,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp
                    )
                }
                NeonButton(
                    text = "Clear",
                    icon = JarvisIcons.Trash,
                    filled = false,
                    accent = colors.error,
                    onClick = { showClearDialog = true },
                    modifier = Modifier.height(34.dp)
                )
            }
        }

        // 8. Privacy and Security
        SectionHeader(title = "Privacy & Security")
        GlassCard(contentPadding = PaddingValues(14.dp)) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(JarvisIcons.Lock, contentDescription = null, tint = colors.success, modifier = Modifier.size(18.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Local-First Control",
                        color = colors.primaryText,
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = 13.5.sp
                    )
                    Text(
                        text = "• API keys are stored only on this device and masked in UI.\n• Keys are automatically redacted from error responses.\n• Sensitive actions require explicit approval when auto-safe is on.\n• Jarvis never sends your data anywhere except your selected AI provider.",
                        color = colors.secondaryText,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                }
            }
        }

        // 9. About JARVIS
        SectionHeader(title = "About JARVIS")
        GlassCard(contentPadding = PaddingValues(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.jarvis_logo),
                    contentDescription = "Jarvis Logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, colors.cyanBorder, CircleShape)
                )
                Column {
                    Text(
                        text = "JARVIS AI Agent",
                        color = colors.primaryText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Version 1.0.0 · Native Kotlin + Compose",
                        color = colors.cyan,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                    Text(
                        text = "OpenAI · Groq · Gemini · Claude · DeepSeek · Ollama",
                        color = colors.secondaryText,
                        fontSize = 11.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = colors.surface,
            title = { Text("Clear Conversation Memory?", color = colors.primaryText) },
            text = {
                Text(
                    "All current chat messages and tool execution logs in this session will be removed.",
                    color = colors.secondaryText
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        onClearMemory()
                    }
                ) {
                    Text("Clear Memory", color = colors.error, fontWeight = FontWeight.Bold)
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

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badge: String? = null,
    onClick: () -> Unit
) {
    val colors = JarvisTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(colors.elevatedSurface),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = colors.cyan, modifier = Modifier.size(17.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = colors.primaryText, style = MaterialTheme.typography.titleMedium, fontSize = 13.5.sp)
            Text(subtitle, color = colors.secondaryText, fontSize = 11.5.sp)
        }
        if (badge != null) {
            SystemStatusIndicator(label = badge, color = colors.cyan, compact = true)
        }
        Icon(JarvisIcons.ChevronRight, contentDescription = null, tint = colors.secondaryText, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = JarvisTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(colors.elevatedSurface),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = colors.cyan, modifier = Modifier.size(17.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = colors.primaryText, style = MaterialTheme.typography.titleMedium, fontSize = 13.5.sp)
            Text(subtitle, color = colors.secondaryText, fontSize = 11.5.sp)
        }
        Spacer(Modifier.width(6.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.background,
                checkedTrackColor = colors.cyan,
                uncheckedThumbColor = colors.secondaryText,
                uncheckedTrackColor = colors.elevatedSurface
            )
        )
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    val colors = JarvisTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(colors.elevatedSurface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (granted) colors.success else colors.warning,
                modifier = Modifier.size(17.dp)
            )
        }
        Text(
            text = title,
            color = colors.primaryText,
            style = MaterialTheme.typography.titleMedium,
            fontSize = 13.5.sp,
            modifier = Modifier.weight(1f)
        )
        SystemStatusIndicator(
            label = if (granted) "GRANTED" else "GRANT",
            color = if (granted) colors.success else colors.warning,
            compact = true
        )
    }
}
