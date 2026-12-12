package com.jarvis.aiagent.agent

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.jarvis.aiagent.automation.DeviceController
import com.jarvis.aiagent.automation.JarvisAccessibilityService
import com.jarvis.aiagent.llm.LlmClient
import com.jarvis.aiagent.model.ActionStatus
import com.jarvis.aiagent.model.ConversationMessage
import com.jarvis.aiagent.model.ModelConfig
import com.jarvis.aiagent.model.ProviderType
import com.jarvis.aiagent.model.TranscriptItem
import com.jarvis.aiagent.storage.SettingsStore
import com.jarvis.aiagent.voice.VoiceAssistantManager
import com.jarvis.aiagent.voice.VoiceState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.util.UUID

data class AgentUiState(
    val models: List<ModelConfig> = emptyList(),
    val selectedModel: ModelConfig? = null,
    val transcript: List<TranscriptItem> = emptyList(),
    val busy: Boolean = false,
    val statusText: String = "Ready",
    val autoSafeSteps: Boolean = true,
    val accessibilityEnabled: Boolean = false,
    val overlayEnabled: Boolean = false,
    val micGranted: Boolean = false,
    val voiceEnabled: Boolean = false,
    val voiceState: VoiceState = VoiceState.IDLE,
    val voiceStatus: String = ""
)

class AgentCoordinator private constructor(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val store = SettingsStore(appContext)
    private val history = mutableListOf<ConversationMessage>()
    private val pendingApprovals = mutableMapOf<String, CompletableDeferred<Boolean>>()

    private val _uiState = MutableStateFlow(AgentUiState())
    val uiState: StateFlow<AgentUiState> = _uiState.asStateFlow()

    private val voiceManager = VoiceAssistantManager(
        context = appContext,
        onStateChanged = { vState, label ->
            _uiState.value = _uiState.value.copy(
                voiceState = vState,
                voiceStatus = if (vState == VoiceState.IDLE) "" else label,
                statusText = if (_uiState.value.busy) _uiState.value.statusText else label
            )
        },
        onWakeGreeting = { greeting ->
            appendBubble(true, "Hey Jarvis")
            appendBubble(false, greeting)
        },
        onCommandRecognized = { spokenCmd ->
            sendPrompt(spokenCmd, spokenTurn = true)
        },
        onVoiceError = { err ->
            appendBubble(false, err)
            _uiState.value = _uiState.value.copy(voiceEnabled = false)
        }
    )

    init {
        loadModels()
        refreshPermissions()
        appendBubble(
            isUser = false,
            text = "Jarvis Mobile AI Agent ready. Enable Accessibility & Hey Jarvis Background Voice to wake Jarvis from your Home screen or any app."
        )
    }

    fun refreshPermissions() {
        val mic = ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        _uiState.value = _uiState.value.copy(
            accessibilityEnabled = JarvisAccessibilityService.isEnabled(),
            overlayEnabled = Settings.canDrawOverlays(appContext),
            micGranted = mic
        )
    }

    fun loadModels() {
        val list = store.loadModels()
        val selectedId = store.getSelectedModelId()
        val selected = list.firstOrNull { it.id == selectedId } ?: list.firstOrNull()
        _uiState.value = _uiState.value.copy(models = list, selectedModel = selected)
    }

    fun selectModel(model: ModelConfig) {
        store.setSelectedModelId(model.id)
        _uiState.value = _uiState.value.copy(selectedModel = model)
    }

    fun addModel(label: String, provider: ProviderType, modelId: String, endpoint: String, apiKey: String) {
        val item = ModelConfig(
            id = "model:${UUID.randomUUID()}",
            label = label.trim(),
            provider = provider,
            modelId = modelId.trim(),
            endpoint = endpoint.trim().trimEnd('/'),
            apiKey = apiKey.trim()
        )
        val updated = _uiState.value.models + item
        store.saveModels(updated)
        store.setSelectedModelId(item.id)
        _uiState.value = _uiState.value.copy(models = updated, selectedModel = item)
    }

    fun removeModel(id: String) {
        val updated = _uiState.value.models.filterNot { it.id == id }
        store.saveModels(updated)
        val next = updated.firstOrNull()
        store.setSelectedModelId(next?.id)
        _uiState.value = _uiState.value.copy(models = updated, selectedModel = next)
    }

    fun setAutoSafeSteps(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(autoSafeSteps = enabled)
    }

    fun setWakeVoiceActive(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(voiceEnabled = enabled)
        voiceManager.setWakeMode(enabled)
    }

    fun startSingleVoiceCommand() {
        if (_uiState.value.busy) return
        voiceManager.startDirectCommand()
    }

    fun newConversation() {
        if (_uiState.value.busy) return
        history.clear()
        _uiState.value = _uiState.value.copy(
            transcript = listOf(
                TranscriptItem.ChatBubble(
                    itemId = UUID.randomUUID().toString(),
                    isUser = false,
                    text = "New conversation started."
                )
            ),
            statusText = "Ready"
        )
    }

    fun decideAction(cardId: String, approved: Boolean) {
        pendingApprovals.remove(cardId)?.complete(approved)
    }

    fun sendPrompt(prompt: String, spokenTurn: Boolean = false) {
        val clean = prompt.trim()
        if (clean.isEmpty() || _uiState.value.busy) return
        val model = _uiState.value.selectedModel
        if (model == null) {
            val msg = "Please add and select an AI model first."
            appendBubble(false, msg)
            if (spokenTurn || _uiState.value.voiceEnabled) {
                voiceManager.speakAgentReply(msg)
            }
            return
        }

        appendBubble(true, clean)
        history.add(ConversationMessage(role = "user", content = clean))

        scope.launch {
            _uiState.value = _uiState.value.copy(busy = true, statusText = "Thinking…")
            var finalReply = ""
            try {
                finalReply = runAgentLoop(model, spokenTurn)
                _uiState.value = _uiState.value.copy(statusText = "Ready")
            } catch (err: Exception) {
                finalReply = "Error: ${err.message ?: err}"
                appendBubble(false, finalReply)
                _uiState.value = _uiState.value.copy(statusText = "Error")
            } finally {
                _uiState.value = _uiState.value.copy(busy = false)
                if (spokenTurn || _uiState.value.voiceEnabled) {
                    voiceManager.speakAgentReply(finalReply.ifBlank { "Done, Boss." })
                }
            }
        }
    }

    private suspend fun runAgentLoop(model: ModelConfig, spokenTurn: Boolean, step: Int = 0): String {
        if (step > 12) {
            val msg = "Stopped after 12 steps."
            appendBubble(false, msg)
            return msg
        }

        val response = LlmClient.complete(model, history)
        history.add(
            ConversationMessage(
                role = "assistant",
                content = response.text,
                toolCallsJson = response.rawAssistantPayload as? JSONArray,
                rawParts = response.rawAssistantPayload
            )
        )

        if (response.text.isNotBlank()) {
            appendBubble(false, response.text)
        }
        if (response.calls.isEmpty()) return response.text

        for (call in response.calls) {
            val allowTapHandsFree = spokenTurn && call.name == "tap"
            val autoRun = _uiState.value.autoSafeSteps &&
                (call.name in AUTO_SAFE_TOOLS || allowTapHandsFree)
            val cardId = UUID.randomUUID().toString()
            appendCard(
                TranscriptItem.ActionCard(
                    itemId = cardId,
                    call = call,
                    autoExecuted = autoRun,
                    status = if (autoRun) ActionStatus.RUNNING else ActionStatus.PENDING_APPROVAL
                )
            )

            val approved = if (autoRun) {
                true
            } else {
                _uiState.value = _uiState.value.copy(statusText = "Waiting for approval…")
                val deferred = CompletableDeferred<Boolean>()
                pendingApprovals[cardId] = deferred
                deferred.await()
            }

            val resultText = if (approved) {
                updateCard(cardId, ActionStatus.RUNNING, null)
                _uiState.value = _uiState.value.copy(statusText = "Running ${call.name}…")
                val out = runCatching { DeviceController.executeTool(appContext, call.name, call.arguments) }
                    .getOrElse { "Action failed: ${it.message}" }
                updateCard(cardId, ActionStatus.COMPLETED, out)
                out
            } else {
                val declined = "Action declined by the user."
                updateCard(cardId, ActionStatus.DECLINED, declined)
                declined
            }

            history.add(
                ConversationMessage(
                    role = "tool",
                    content = resultText,
                    toolCallId = call.id,
                    toolName = call.name
                )
            )
        }

        return runAgentLoop(model, spokenTurn, step + 1)
    }

    private fun appendBubble(isUser: Boolean, text: String) {
        val item = TranscriptItem.ChatBubble(UUID.randomUUID().toString(), isUser, text)
        _uiState.value = _uiState.value.copy(transcript = _uiState.value.transcript + item)
    }

    private fun appendCard(card: TranscriptItem.ActionCard) {
        _uiState.value = _uiState.value.copy(transcript = _uiState.value.transcript + card)
    }

    private fun updateCard(cardId: String, status: ActionStatus, result: String?) {
        val updated = _uiState.value.transcript.map { item ->
            if (item is TranscriptItem.ActionCard && item.itemId == cardId) {
                item.copy(status = status, result = result)
            } else {
                item
            }
        }
        _uiState.value = _uiState.value.copy(transcript = updated)
    }

    companion object {
        @Volatile
        private var instance: AgentCoordinator? = null

        fun get(context: Context): AgentCoordinator =
            instance ?: synchronized(this) {
                instance ?: AgentCoordinator(context.applicationContext).also { instance = it }
            }

        private val AUTO_SAFE_TOOLS = setOf(
            "list_apps",
            "open_app",
            "maps_directions",
            "open_url",
            "read_screen",
            "swipe",
            "global_action",
            "wait_seconds"
        )
    }
}
