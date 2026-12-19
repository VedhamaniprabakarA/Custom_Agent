package com.jarvis.aiagent.ui

import android.Manifest
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jarvis.aiagent.ui.navigation.JarvisBottomBar
import com.jarvis.aiagent.ui.navigation.JarvisRoute
import com.jarvis.aiagent.ui.navigation.JarvisTopBar
import com.jarvis.aiagent.ui.screens.AgentsScreen
import com.jarvis.aiagent.ui.screens.ChatScreen
import com.jarvis.aiagent.ui.screens.HomeScreen
import com.jarvis.aiagent.ui.screens.ModelsScreen
import com.jarvis.aiagent.ui.screens.SettingsScreen
import com.jarvis.aiagent.ui.screens.VoiceScreen
import com.jarvis.aiagent.ui.theme.JarvisTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.parseColor("#050812")),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.parseColor("#0C1424"))
        )
        super.onCreate(savedInstanceState)
        setContent {
            val vm: AgentViewModel = viewModel()
            val state by vm.uiState.collectAsState()
            JarvisTheme(darkTheme = state.darkTheme) {
                JarvisAppShell(vm = vm)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val vm = runCatching { ViewModelProvider(this)[AgentViewModel::class.java] }.getOrNull()
        vm?.refreshPermissions()
    }
}

@Composable
private fun JarvisAppShell(vm: AgentViewModel) {
    val state by vm.uiState.collectAsState()
    val colors = JarvisTheme.colors
    val ctx = LocalContext.current

    var currentRoute by remember { mutableStateOf(JarvisRoute.HOME) }
    var previousRoute by remember { mutableStateOf(JarvisRoute.HOME) }
    var pendingMicAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        vm.refreshPermissions()
        if (results[Manifest.permission.RECORD_AUDIO] == true) {
            pendingMicAction?.invoke()
        }
        pendingMicAction = null
    }

    fun withMicPermission(action: () -> Unit) {
        if (state.micGranted) {
            action()
        } else {
            pendingMicAction = action
            val perms = buildList {
                add(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }.toTypedArray()
            permissionLauncher.launch(perms)
        }
    }

    fun openModels() {
        if (currentRoute != JarvisRoute.MODELS) {
            previousRoute = currentRoute
            currentRoute = JarvisRoute.MODELS
        }
    }

    fun openAccessibilitySettings() {
        ctx.startActivity(
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun openOverlaySettings() {
        ctx.startActivity(
            Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${ctx.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun openAppSettings() {
        ctx.startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${ctx.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        JarvisTopBar(
            currentRoute = currentRoute,
            coreState = state.coreState,
            isOnline = state.selectedModel != null,
            onBack = if (currentRoute == JarvisRoute.MODELS) {
                { currentRoute = previousRoute }
            } else null
        )

        Box(modifier = Modifier.weight(1f)) {
            AnimatedContent(
                targetState = currentRoute,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "screenTransition"
            ) { route ->
                when (route) {
                    JarvisRoute.HOME -> HomeScreen(
                        state = state,
                        onQuickCommand = { cmd -> vm.sendPrompt(cmd) },
                        onVoiceActivate = {
                            withMicPermission {
                                currentRoute = JarvisRoute.VOICE
                                vm.startSingleVoiceCommand()
                            }
                        },
                        onOpenChat = { currentRoute = JarvisRoute.CHAT },
                        onOpenVoice = { currentRoute = JarvisRoute.VOICE },
                        onOpenAgents = { currentRoute = JarvisRoute.AGENTS },
                        onOpenModels = { openModels() },
                        onOpenAccessibilitySettings = { openAccessibilitySettings() },
                        onDismissError = { vm.clearError() }
                    )

                    JarvisRoute.CHAT -> ChatScreen(
                        state = state,
                        onSendPrompt = { text, attachName, attachContent ->
                            vm.sendPrompt(
                                prompt = text,
                                spokenTurn = false,
                                attachmentName = attachName,
                                attachmentContent = attachContent
                            )
                        },
                        onVoiceClick = { withMicPermission { vm.startSingleVoiceCommand() } },
                        onStopTask = { vm.stopCurrentTask() },
                        onRegenerateLast = { vm.regenerateLastResponse() },
                        onNewConversation = { vm.newConversation() },
                        onSelectModel = { vm.selectModel(it) },
                        onOpenModels = { openModels() },
                        onDecideAction = { id, approved -> vm.decideAction(id, approved) }
                    )

                    JarvisRoute.VOICE -> VoiceScreen(
                        state = state,
                        onStartVoiceCommand = { withMicPermission { vm.startSingleVoiceCommand() } },
                        onToggleWakeWord = { withMicPermission { vm.toggleVoiceMode() } },
                        onToggleMute = { vm.setMuted(!state.isMuted) },
                        onStopAll = { vm.stopVoiceAndTask() }
                    )

                    JarvisRoute.AGENTS -> AgentsScreen(
                        state = state,
                        onRunShortcut = { prompt ->
                            vm.sendPrompt(prompt)
                            currentRoute = JarvisRoute.CHAT
                        },
                        onStopTask = { vm.stopCurrentTask() },
                        onToggleAutoSafe = { vm.setAutoSafeSteps(it) },
                        onDecideAction = { id, approved -> vm.decideAction(id, approved) },
                        onOpenAccessibilitySettings = { openAccessibilitySettings() }
                    )

                    JarvisRoute.SETTINGS -> SettingsScreen(
                        state = state,
                        onOpenModels = { openModels() },
                        onToggleAutoSafe = { vm.setAutoSafeSteps(it) },
                        onToggleWakeWord = { withMicPermission { vm.toggleVoiceMode() } },
                        onToggleTts = { vm.setTtsEnabled(it) },
                        onSpeechRateChange = { vm.setSpeechRate(it) },
                        onSpeechPitchChange = { vm.setSpeechPitch(it) },
                        onToggleOverlay = {
                            if (state.overlayEnabled) vm.toggleOverlayService() else openOverlaySettings()
                        },
                        onToggleDarkTheme = { vm.setDarkTheme(it) },
                        onToggleReduceAnimations = { vm.setReduceAnimations(it) },
                        onClearMemory = { vm.newConversation() },
                        onOpenAccessibilitySettings = { openAccessibilitySettings() },
                        onOpenOverlaySettings = { openOverlaySettings() },
                        onOpenAppSettings = { openAppSettings() },
                        onRequestMicPermission = { withMicPermission {} }
                    )

                    JarvisRoute.MODELS -> ModelsScreen(
                        state = state,
                        onSelectModel = { vm.selectModel(it) },
                        onAddModel = { label, provider, modelId, endpoint, apiKey ->
                            vm.addModel(label, provider, modelId, endpoint, apiKey)
                        },
                        onUpdateModel = { id, label, provider, modelId, endpoint, apiKey ->
                            vm.updateModel(id, label, provider, modelId, endpoint, apiKey)
                        },
                        onDeleteModel = { vm.removeModel(it) },
                        onTestModel = { vm.testModelConnection(it) },
                        onFetchOllamaModels = { id, endpoint -> vm.fetchOllamaModels(id, endpoint) }
                    )
                }
            }
        }

        if (currentRoute != JarvisRoute.MODELS) {
            JarvisBottomBar(
                currentRoute = currentRoute,
                onSelect = { currentRoute = it }
            )
        }
    }
}
