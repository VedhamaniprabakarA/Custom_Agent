package com.jarvis.aiagent.ui

import android.app.Application
import android.content.Intent
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import com.jarvis.aiagent.agent.AgentCoordinator
import com.jarvis.aiagent.agent.AgentUiState
import com.jarvis.aiagent.automation.OverlayService
import com.jarvis.aiagent.model.ModelConfig
import com.jarvis.aiagent.model.ProviderType
import com.jarvis.aiagent.voice.JarvisVoiceService
import kotlinx.coroutines.flow.StateFlow

class AgentViewModel(application: Application) : AndroidViewModel(application) {

    private val coordinator = AgentCoordinator.get(application)
    val uiState: StateFlow<AgentUiState> = coordinator.uiState

    fun refreshPermissions() = coordinator.refreshPermissions()

    fun toggleOverlayService() {
        val ctx = getApplication<Application>()
        if (!Settings.canDrawOverlays(ctx)) return
        val intent = Intent(ctx, OverlayService::class.java)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            ctx.startForegroundService(intent)
        } else {
            ctx.startService(intent)
        }
    }

    fun toggleVoiceMode() {
        val ctx = getApplication<Application>()
        if (uiState.value.voiceEnabled) {
            JarvisVoiceService.stop(ctx)
        } else {
            JarvisVoiceService.start(ctx)
        }
    }

    fun startSingleVoiceCommand() = coordinator.startSingleVoiceCommand()

    fun selectModel(model: ModelConfig) = coordinator.selectModel(model)

    fun addModel(
        label: String,
        provider: ProviderType,
        modelId: String,
        endpoint: String,
        apiKey: String
    ) = coordinator.addModel(label, provider, modelId, endpoint, apiKey)

    fun removeModel(id: String) = coordinator.removeModel(id)

    fun setAutoSafeSteps(enabled: Boolean) = coordinator.setAutoSafeSteps(enabled)

    fun newConversation() = coordinator.newConversation()

    fun decideAction(cardId: String, approved: Boolean) = coordinator.decideAction(cardId, approved)

    fun sendPrompt(prompt: String, spokenTurn: Boolean = false) =
        coordinator.sendPrompt(prompt, spokenTurn)
}
