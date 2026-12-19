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
        if (OverlayService.isRunning()) {
            ctx.stopService(Intent(ctx, OverlayService::class.java))
            coordinator.setOverlayActive(false)
            return
        }
        if (!Settings.canDrawOverlays(ctx)) return
        val intent = Intent(ctx, OverlayService::class.java)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            ctx.startForegroundService(intent)
        } else {
            ctx.startService(intent)
        }
        coordinator.setOverlayActive(true)
    }

    fun stopOverlayService() {
        val ctx = getApplication<Application>()
        ctx.stopService(Intent(ctx, OverlayService::class.java))
        coordinator.setOverlayActive(false)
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

    fun stopVoiceAndTask() = coordinator.stopVoiceAndTask()

    fun stopCurrentTask() = coordinator.stopCurrentTask()

    fun setMuted(muted: Boolean) = coordinator.setMuted(muted)

    fun setTtsEnabled(enabled: Boolean) = coordinator.setTtsEnabled(enabled)

    fun setSpeechRate(rate: Float) = coordinator.setSpeechRate(rate)

    fun setSpeechPitch(pitch: Float) = coordinator.setSpeechPitch(pitch)

    fun setDarkTheme(enabled: Boolean) = coordinator.setDarkTheme(enabled)

    fun setReduceAnimations(enabled: Boolean) = coordinator.setReduceAnimations(enabled)

    fun clearError() = coordinator.clearError()

    fun selectModel(model: ModelConfig) = coordinator.selectModel(model)

    fun addModel(
        label: String,
        provider: ProviderType,
        modelId: String,
        endpoint: String,
        apiKey: String
    ) = coordinator.addModel(label, provider, modelId, endpoint, apiKey)

    fun updateModel(
        id: String,
        label: String,
        provider: ProviderType,
        modelId: String,
        endpoint: String,
        apiKey: String
    ) = coordinator.updateModel(id, label, provider, modelId, endpoint, apiKey)

    fun removeModel(id: String) = coordinator.removeModel(id)

    fun testModelConnection(model: ModelConfig) = coordinator.testModelConnection(model)

    fun fetchOllamaModels(modelId: String, endpoint: String) =
        coordinator.fetchOllamaModels(modelId, endpoint)

    fun setAutoSafeSteps(enabled: Boolean) = coordinator.setAutoSafeSteps(enabled)

    fun newConversation() = coordinator.newConversation()

    fun regenerateLastResponse() = coordinator.regenerateLastResponse()

    fun decideAction(cardId: String, approved: Boolean) = coordinator.decideAction(cardId, approved)

    fun sendPrompt(
        prompt: String,
        spokenTurn: Boolean = false,
        attachmentName: String? = null,
        attachmentContent: String? = null
    ) = coordinator.sendPrompt(prompt, spokenTurn, attachmentName, attachmentContent)
}
