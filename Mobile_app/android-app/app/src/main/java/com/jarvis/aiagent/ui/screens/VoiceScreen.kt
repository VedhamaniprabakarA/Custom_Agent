package com.jarvis.aiagent.ui.screens

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.aiagent.agent.AgentUiState
import com.jarvis.aiagent.model.JarvisCoreState
import com.jarvis.aiagent.model.TranscriptItem
import com.jarvis.aiagent.ui.components.GlassCard
import com.jarvis.aiagent.ui.components.JarvisOrb
import com.jarvis.aiagent.ui.components.SectionHeader
import com.jarvis.aiagent.ui.components.SystemStatusIndicator
import com.jarvis.aiagent.ui.components.VoiceWaveform
import com.jarvis.aiagent.ui.components.jarvisStateColor
import com.jarvis.aiagent.ui.theme.JarvisIcons
import com.jarvis.aiagent.ui.theme.JarvisTheme
import com.jarvis.aiagent.voice.VoiceState

@Composable
fun VoiceScreen(
    state: AgentUiState,
    onStartVoiceCommand: () -> Unit,
    onToggleWakeWord: () -> Unit,
    onToggleMute: () -> Unit,
    onStopAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = JarvisTheme.colors
    val listState = rememberLazyListState()

    val voiceTranscript = remember(state.transcript) {
        state.transcript
            .filterIsInstance<TranscriptItem.ChatBubble>()
            .filter { it.isVoice }
            .ifEmpty {
                state.transcript
                    .filterIsInstance<TranscriptItem.ChatBubble>()
                    .takeLast(6)
            }
    }

    LaunchedEffect(voiceTranscript.size) {
        if (voiceTranscript.isNotEmpty()) {
            listState.animateScrollToItem(voiceTranscript.lastIndex)
        }
    }

    val stateAccent by animateColorAsState(
        targetValue = if (state.isMuted) colors.warning else jarvisStateColor(state.coreState),
        label = "voiceAccent"
    )

    val statusTitle = when {
        state.isMuted -> "MICROPHONE MUTED"
        state.voiceState == VoiceState.LISTENING_COMMAND -> "LISTENING FOR COMMAND"
        state.voiceState == VoiceState.LISTENING_WAKE -> "WAKE WORD STANDBY"
        state.voiceState == VoiceState.SPEAKING_GREETING -> "RESPONDING"
        state.voiceState == VoiceState.SPEAKING_RESPONSE -> "SPEAKING"
        state.coreState == JarvisCoreState.THINKING -> "THINKING"
        state.coreState == JarvisCoreState.PROCESSING -> "PROCESSING"
        state.coreState == JarvisCoreState.EXECUTING -> "EXECUTING ACTION"
        state.coreState == JarvisCoreState.ERROR -> "VOICE ERROR"
        else -> "READY TO LISTEN"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Wake word status card
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = if (state.voiceEnabled) colors.magentaBorder else colors.border,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "\"Hey Jarvis\" Wake Mode",
                        color = colors.primaryText,
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = 13.5.sp
                    )
                    Text(
                        text = if (state.voiceEnabled) "Active in background" else "Hands-free listening paused",
                        color = colors.secondaryText,
                        fontSize = 11.5.sp
                    )
                }
                Switch(
                    checked = state.voiceEnabled,
                    onCheckedChange = { onToggleWakeWord() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.background,
                        checkedTrackColor = colors.magenta,
                        uncheckedThumbColor = colors.secondaryText,
                        uncheckedTrackColor = colors.elevatedSurface
                    )
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Status readout
        SystemStatusIndicator(label = statusTitle, color = stateAccent)

        Spacer(Modifier.height(8.dp))

        // Immersive Holographic Orb
        Box(
            modifier = Modifier
                .clickable { onStartVoiceCommand() },
            contentAlignment = Alignment.Center
        ) {
            JarvisOrb(
                state = state.coreState,
                size = 215.dp,
                audioLevel = if (state.isMuted) 0f else state.voiceRms,
                reduceAnimations = state.reduceAnimations,
                showStateLabel = false
            )
        }

        Spacer(Modifier.height(6.dp))

        // Real-time audio waveform driven by SpeechRecognizer RMS
        VoiceWaveform(
            state = if (state.isMuted) JarvisCoreState.IDLE else state.coreState,
            audioLevel = if (state.isMuted) 0f else state.voiceRms,
            barCount = 32,
            height = 52.dp,
            reduceAnimations = state.reduceAnimations
        )

        Spacer(Modifier.height(6.dp))

        // Live partial speech preview
        Text(
            text = when {
                state.partialVoiceText.isNotBlank() && state.voiceState == VoiceState.LISTENING_COMMAND ->
                    "\"${state.partialVoiceText}\""
                state.voiceStatus.isNotBlank() -> state.voiceStatus
                else -> "Tap the microphone to issue a voice command"
            },
            color = if (state.partialVoiceText.isNotBlank()) colors.primaryText else colors.secondaryText,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
        )

        Spacer(Modifier.height(10.dp))

        // Control Bar: Mute | Primary Mic | Stop
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Mute Button
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(if (state.isMuted) colors.warning.copy(alpha = 0.2f) else colors.elevatedSurface)
                        .border(1.2.dp, if (state.isMuted) colors.warning else colors.border, CircleShape)
                        .clickable { onToggleMute() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (state.isMuted) JarvisIcons.VolumeOff else JarvisIcons.VolumeOn,
                        contentDescription = if (state.isMuted) "Unmute" else "Mute",
                        tint = if (state.isMuted) colors.warning else colors.primaryText,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (state.isMuted) "Muted" else "Mute",
                    color = colors.secondaryText,
                    fontSize = 11.sp
                )
            }

            // Primary Microphone Trigger
            val isListeningCmd = state.voiceState == VoiceState.LISTENING_COMMAND
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(if (isListeningCmd) colors.magenta else colors.cyan)
                    .border(3.dp, (if (isListeningCmd) colors.magenta else colors.cyan).copy(alpha = 0.35f), CircleShape)
                    .clickable(enabled = !state.busy) { onStartVoiceCommand() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (state.isMuted) JarvisIcons.MicOff else JarvisIcons.Voice,
                    contentDescription = "Speak",
                    tint = if (isListeningCmd) Color.White else colors.background,
                    modifier = Modifier.size(30.dp)
                )
            }

            // Stop Button
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(colors.elevatedSurface)
                        .border(1.2.dp, colors.error.copy(alpha = 0.6f), CircleShape)
                        .clickable { onStopAll() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = JarvisIcons.Stop,
                        contentDescription = "Stop",
                        tint = colors.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Stop",
                    color = colors.secondaryText,
                    fontSize = 11.sp
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        // Voice conversation transcript
        SectionHeader(
            title = "Voice Transcript",
            modifier = Modifier.padding(bottom = 8.dp)
        )

        Surface(
            color = colors.surface.copy(alpha = 0.7f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (voiceTranscript.isEmpty()) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Text(
                        text = "Your spoken dialogue appears here.",
                        color = colors.secondaryText,
                        fontSize = 12.5.sp
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(voiceTranscript, key = { it.id }) { bubble ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = if (bubble.isUser) "YOU" else "JRV",
                                color = if (bubble.isUser) colors.magenta else colors.cyan,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                modifier = Modifier.padding(top = 3.dp)
                            )
                            Text(
                                text = bubble.text,
                                color = if (bubble.isError) colors.error else colors.primaryText,
                                style = MaterialTheme.typography.bodyMedium,
                                fontSize = 13.sp,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}
