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
import com.jarvis.aiagent.model.JarvisCoreState
import com.jarvis.aiagent.model.ModelConfig
import com.jarvis.aiagent.model.ModelTestStatus
import com.jarvis.aiagent.model.ProviderType
import com.jarvis.aiagent.model.TranscriptItem
import com.jarvis.aiagent.storage.SettingsStore
import com.jarvis.aiagent.voice.VoiceAssistantManager
import com.jarvis.aiagent.voice.VoiceState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
    val coreState: JarvisCoreState = JarvisCoreState.IDLE,
    val activeToolName: String? = null,
    val autoSafeSteps: Boolean = true,
    val accessibilityEnabled: Boolean = false,
    val overlayEnabled: Boolean = false,
    val overlayActive: Boolean = false,
    val micGranted: Boolean = false,
    val notificationsGranted: Boolean = true,
    val voiceEnabled: Boolean = false,
    val voiceState: VoiceState = VoiceState.IDLE,
    val voiceStatus: String = "",
    val voiceRms: Float = 0f,
    val partialVoiceText: String = "",
    val isMuted: Boolean = false,
    val ttsEnabled: Boolean = true,
    val speechRate: Float = 0.95f,
    val speechPitch: Float = 0.84f,
    val darkTheme: Boolean = true,
    val reduceAnimations: Boolean = false,
    val lastError: String? = null,
    val modelTestStatuses: Map<String, ModelTestStatus> = emptyMap(),
    val ollamaModels: Map<String, List<String>> = emptyMap(),
    val installedAppsCount: Int = 0
)

class AgentCoordinator private constructor(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val store = SettingsStore(appContext)
    private val history = mutableListOf<ConversationMessage>()
    private val pendingApprovals = mutableMapOf<String, CompletableDeferred<Boolean>>()
    private var activeTaskJob: Job? = null
    private var lastUserPrompt: String? = null

    private val _uiState = MutableStateFlow(AgentUiState())
    val uiState: StateFlow<AgentUiState> = _uiState.asStateFlow()

    private val voiceManager = VoiceAssistantManager(
        context = appContext,
        onStateChanged = { vState, label ->
            val current = _uiState.value
            val nextCore = computeCoreState(
                busy = current.busy,
                voiceState = vState,
                activeTool = current.activeToolName,
                statusText = if (current.busy) current.statusText else label,
                hasError = current.lastError != null
            )
            _uiState.value = current.copy(
                voiceState = vState,
                voiceStatus = if (vState == VoiceState.IDLE) "" else label,
                statusText = if (current.busy) current.statusText else label,
                coreState = nextCore
            )
        },
        onWakeGreeting = { greeting ->
            appendBubble(true, "Hey Jarvis", isVoice = true)
            appendBubble(false, greeting, isVoice = true)
        },
        onCommandRecognized = { spokenCmd ->
            sendPrompt(spokenCmd, spokenTurn = true)
        },
        onVoiceError = { err ->
            appendBubble(false, err, isError = true, isVoice = true)
            _uiState.value = _uiState.value.copy(
                voiceEnabled = false,
                lastError = err,
                coreState = JarvisCoreState.ERROR
            )
        },
        onRmsChanged = { rms ->
            _uiState.value = _uiState.value.copy(voiceRms = rms)
        },
        onPartialText = { partial ->
            _uiState.value = _uiState.value.copy(partialVoiceText = partial)
        }
    )

    init {
        loadPreferences()
        loadModels()
        refreshPermissions()
        refreshInstalledAppsCount()
        appendBubble(
            isUser = false,
            text = "Systems online. Enable Accessibility & Hey Jarvis Background Voice to command your device hands-free."
        )
    }

    private fun loadPreferences() {
        val tts = store.isTtsEnabled()
        val rate = store.getSpeechRate()
        val pitch = store.getSpeechPitch()
        val autoSafe = store.isAutoSafeSteps()
        val dark = store.isDarkTheme()
        val reduceAnim = store.isReduceAnimations()
        voiceManager.applyVoiceSettings(tts, rate, pitch)
        _uiState.value = _uiState.value.copy(
            ttsEnabled = tts,
            speechRate = rate,
            speechPitch = pitch,
            autoSafeSteps = autoSafe,
            darkTheme = dark,
            reduceAnimations = reduceAnim
        )
    }

    private fun refreshInstalledAppsCount() {
        scope.launch(Dispatchers.IO) {
            val count = runCatching { DeviceController.listInstalledApps(appContext).size }.getOrDefault(0)
            _uiState.value = _uiState.value.copy(installedAppsCount = count)
        }
    }

    fun refreshPermissions() {
        val mic = ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        val notif = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        _uiState.value = _uiState.value.copy(
            accessibilityEnabled = JarvisAccessibilityService.isEnabled(),
            overlayEnabled = Settings.canDrawOverlays(appContext),
            overlayActive = com.jarvis.aiagent.automation.OverlayService.isRunning(),
            micGranted = mic,
            notificationsGranted = notif
        )
    }

    fun setOverlayActive(active: Boolean) {
        _uiState.value = _uiState.value.copy(overlayActive = active)
    }

    fun clearError() {
        val cur = _uiState.value
        _uiState.value = cur.copy(
            lastError = null,
            coreState = computeCoreState(cur.busy, cur.voiceState, cur.activeToolName, cur.statusText, false)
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

    fun updateModel(
        id: String,
        label: String,
        provider: ProviderType,
        modelId: String,
        endpoint: String,
        apiKey: String
    ) {
        val updated = _uiState.value.models.map { existing ->
            if (existing.id == id) {
                existing.copy(
                    label = label.trim(),
                    provider = provider,
                    modelId = modelId.trim(),
                    endpoint = endpoint.trim().trimEnd('/'),
                    apiKey = if (apiKey.isBlank() && existing.apiKey.isNotBlank() && provider == existing.provider) {
                        existing.apiKey
                    } else {
                        apiKey.trim()
                    }
                )
            } else {
                existing
            }
        }
        store.saveModels(updated)
        val selected = updated.firstOrNull { it.id == _uiState.value.selectedModel?.id } ?: updated.firstOrNull()
        _uiState.value = _uiState.value.copy(
            models = updated,
            selectedModel = selected,
            modelTestStatuses = _uiState.value.modelTestStatuses - id
        )
    }

    fun removeModel(id: String) {
        val updated = _uiState.value.models.filterNot { it.id == id }
        store.saveModels(updated)
        val next = updated.firstOrNull()
        store.setSelectedModelId(next?.id)
        _uiState.value = _uiState.value.copy(
            models = updated,
            selectedModel = next,
            modelTestStatuses = _uiState.value.modelTestStatuses - id
        )
    }

    fun testModelConnection(model: ModelConfig) {
        _uiState.value = _uiState.value.copy(
            modelTestStatuses = _uiState.value.modelTestStatuses + (model.id to ModelTestStatus.Testing)
        )
        scope.launch {
            val result = runCatching { LlmClient.testConnection(model) }
            val status = result.fold(
                onSuccess = { (ms, detail) -> ModelTestStatus.Success(ms, detail) },
                onFailure = { err -> ModelTestStatus.Failure(err.message ?: "Connection failed") }
            )
            _uiState.value = _uiState.value.copy(
                modelTestStatuses = _uiState.value.modelTestStatuses + (model.id to status)
            )
        }
    }

    fun fetchOllamaModels(modelId: String, endpoint: String) {
        scope.launch {
            val found = runCatching { LlmClient.fetchOllamaModels(endpoint) }.getOrDefault(emptyList())
            _uiState.value = _uiState.value.copy(
                ollamaModels = _uiState.value.ollamaModels + (modelId to found)
            )
        }
    }

    fun setAutoSafeSteps(enabled: Boolean) {
        store.setAutoSafeSteps(enabled)
        _uiState.value = _uiState.value.copy(autoSafeSteps = enabled)
    }

    fun setDarkTheme(enabled: Boolean) {
        store.setDarkTheme(enabled)
        _uiState.value = _uiState.value.copy(darkTheme = enabled)
    }

    fun setReduceAnimations(enabled: Boolean) {
        store.setReduceAnimations(enabled)
        _uiState.value = _uiState.value.copy(reduceAnimations = enabled)
    }

    fun setTtsEnabled(enabled: Boolean) {
        store.setTtsEnabled(enabled)
        voiceManager.applyVoiceSettings(enabled, _uiState.value.speechRate, _uiState.value.speechPitch)
        _uiState.value = _uiState.value.copy(ttsEnabled = enabled)
    }

    fun setSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.6f, 1.5f)
        store.setSpeechRate(clamped)
        voiceManager.applyVoiceSettings(_uiState.value.ttsEnabled, clamped, _uiState.value.speechPitch)
        _uiState.value = _uiState.value.copy(speechRate = clamped)
    }

    fun setSpeechPitch(pitch: Float) {
        val clamped = pitch.coerceIn(0.6f, 1.4f)
        store.setSpeechPitch(clamped)
        voiceManager.applyVoiceSettings(_uiState.value.ttsEnabled, _uiState.value.speechRate, clamped)
        _uiState.value = _uiState.value.copy(speechPitch = clamped)
    }

    fun setMuted(muted: Boolean) {
        voiceManager.setMuted(muted)
        _uiState.value = _uiState.value.copy(isMuted = muted)
    }

    fun setWakeVoiceActive(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(voiceEnabled = enabled)
        voiceManager.setWakeMode(enabled)
    }

    fun startSingleVoiceCommand() {
        if (_uiState.value.busy) return
        if (_uiState.value.isMuted) {
            setMuted(false)
        }
        voiceManager.startDirectCommand()
    }

    fun stopVoiceAndTask() {
        stopCurrentTask()
        voiceManager.stopAll()
    }

    fun stopCurrentTask() {
        activeTaskJob?.cancel()
        activeTaskJob = null
        pendingApprovals.values.forEach { it.complete(false) }
        pendingApprovals.clear()
        val updated = _uiState.value.transcript.map { item ->
            if (item is TranscriptItem.ActionCard &&
                (item.status == ActionStatus.RUNNING || item.status == ActionStatus.PENDING_APPROVAL)
            ) {
                item.copy(status = ActionStatus.DECLINED, result = "Cancelled by user.")
            } else {
                item
            }
        }
        _uiState.value = _uiState.value.copy(
            transcript = updated,
            busy = false,
            activeToolName = null,
            statusText = "Ready",
            coreState = computeCoreState(false, _uiState.value.voiceState, null, "Ready", false)
        )
    }

    fun newConversation() {
        if (_uiState.value.busy) {
            stopCurrentTask()
        }
        history.clear()
        lastUserPrompt = null
        _uiState.value = _uiState.value.copy(
            transcript = listOf(
                TranscriptItem.ChatBubble(
                    itemId = UUID.randomUUID().toString(),
                    isUser = false,
                    text = "New session initialized. Standing by for your command, Sir."
                )
            ),
            statusText = "Ready",
            lastError = null,
            activeToolName = null,
            coreState = JarvisCoreState.IDLE
        )
    }

    fun regenerateLastResponse() {
        if (_uiState.value.busy) return
        val prompt = lastUserPrompt ?: _uiState.value.transcript
            .filterIsInstance<TranscriptItem.ChatBubble>()
            .lastOrNull { it.isUser }?.text
            ?: return

        // Trim trailing assistant message from history & transcript so we regenerate cleanly
        while (history.isNotEmpty() && history.last().role != "user") {
            history.removeAt(history.lastIndex)
        }
        if (history.isNotEmpty() && history.last().role == "user") {
            history.removeAt(history.lastIndex)
        }
        val list = _uiState.value.transcript.toMutableList()
        while (list.isNotEmpty()) {
            val tail = list.last()
            if (tail is TranscriptItem.ChatBubble && tail.isUser) {
                list.removeAt(list.lastIndex)
                break
            }
            list.removeAt(list.lastIndex)
        }
        _uiState.value = _uiState.value.copy(transcript = list)
        sendPrompt(prompt, spokenTurn = false)
    }

    fun decideAction(cardId: String, approved: Boolean) {
        pendingApprovals.remove(cardId)?.complete(approved)
    }

    fun sendPrompt(
        prompt: String,
        spokenTurn: Boolean = false,
        attachmentName: String? = null,
        attachmentContent: String? = null
    ) {
        val clean = prompt.trim()
        if ((clean.isEmpty() && attachmentContent.isNullOrBlank()) || _uiState.value.busy) return
        val displayPrompt = if (clean.isNotEmpty()) clean else "Analyze attached file: ${attachmentName ?: "attachment"}"
        val fullPrompt = if (!attachmentContent.isNullOrBlank()) {
            "$displayPrompt\n\n[Attached File: ${attachmentName ?: "file"}]\n${attachmentContent.take(8000)}"
        } else {
            displayPrompt
        }

        val model = _uiState.value.selectedModel
        if (model == null) {
            val msg = "Please add and select an AI model first in Models."
            appendBubble(false, msg, isError = true, isVoice = spokenTurn)
            _uiState.value = _uiState.value.copy(lastError = msg, coreState = JarvisCoreState.ERROR)
            if (spokenTurn || _uiState.value.voiceEnabled) {
                voiceManager.speakAgentReply(msg)
            }
            return
        }

        lastUserPrompt = displayPrompt
        appendBubble(
            isUser = true,
            text = displayPrompt,
            isVoice = spokenTurn,
            attachmentName = attachmentName
        )
        history.add(ConversationMessage(role = "user", content = fullPrompt))

        activeTaskJob = scope.launch {
            _uiState.value = _uiState.value.copy(
                busy = true,
                lastError = null,
                activeToolName = null,
                statusText = "Thinking…",
                coreState = JarvisCoreState.THINKING
            )
            var finalReply = ""
            try {
                finalReply = runAgentLoop(model, spokenTurn)
                _uiState.value = _uiState.value.copy(
                    statusText = "Ready",
                    activeToolName = null,
                    coreState = JarvisCoreState.IDLE
                )
            } catch (_: CancellationException) {
                _uiState.value = _uiState.value.copy(
                    statusText = "Cancelled",
                    activeToolName = null,
                    coreState = JarvisCoreState.IDLE
                )
                return@launch
            } catch (err: Exception) {
                finalReply = "Error: ${err.message ?: err}"
                appendBubble(false, finalReply, isError = true, isVoice = spokenTurn)
                _uiState.value = _uiState.value.copy(
                    statusText = "Error",
                    lastError = err.message ?: "Request failed",
                    activeToolName = null,
                    coreState = JarvisCoreState.ERROR
                )
            } finally {
                _uiState.value = _uiState.value.copy(busy = false, activeToolName = null)
                activeTaskJob = null
                if ((spokenTurn || _uiState.value.voiceEnabled) && finalReply.isNotBlank()) {
                    voiceManager.speakAgentReply(finalReply.ifBlank { "Done, Sir." })
                }
            }
        }
    }

    private suspend fun runAgentLoop(model: ModelConfig, spokenTurn: Boolean, step: Int = 0): String {
        if (step > 12) {
            val msg = "Stopped after 12 automation steps."
            appendBubble(false, msg, isVoice = spokenTurn)
            return msg
        }

        _uiState.value = _uiState.value.copy(
            statusText = if (step == 0) "Thinking…" else "Processing step ${step + 1}…",
            coreState = if (step == 0) JarvisCoreState.THINKING else JarvisCoreState.PROCESSING
        )
        val response = LlmClient.complete(model, history) { status ->
            _uiState.value = _uiState.value.copy(
                statusText = status,
                coreState = JarvisCoreState.PROCESSING
            )
        }
        _uiState.value = _uiState.value.copy(
            statusText = "Processing…",
            coreState = JarvisCoreState.PROCESSING
        )
        history.add(
            ConversationMessage(
                role = "assistant",
                content = response.text,
                toolCallsJson = response.rawAssistantPayload as? JSONArray,
                rawParts = response.rawAssistantPayload
            )
        )

        if (response.text.isNotBlank()) {
            appendBubble(false, response.text, isVoice = spokenTurn)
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
                _uiState.value = _uiState.value.copy(
                    statusText = "Waiting for approval…",
                    activeToolName = call.name,
                    coreState = JarvisCoreState.PROCESSING
                )
                val deferred = CompletableDeferred<Boolean>()
                pendingApprovals[cardId] = deferred
                deferred.await()
            }

            val resultText = if (approved) {
                updateCard(cardId, ActionStatus.RUNNING, null)
                _uiState.value = _uiState.value.copy(
                    statusText = "Executing ${call.name}…",
                    activeToolName = call.name,
                    coreState = JarvisCoreState.EXECUTING
                )
                var failed = false
                val out = runCatching { DeviceController.executeTool(appContext, call.name, call.arguments) }
                    .getOrElse {
                        failed = true
                        "Action failed: ${it.message}"
                    }
                val isToolFailure = failed ||
                    out.startsWith("Failed", ignoreCase = true) ||
                    out.startsWith("Action failed", ignoreCase = true) ||
                    out.startsWith("Accessibility Service is not enabled", ignoreCase = true) ||
                    out.startsWith("Enable Jarvis Accessibility", ignoreCase = true) ||
                    out.startsWith("Could not ", ignoreCase = true) ||
                    out.startsWith("Unsupported tool", ignoreCase = true)
                updateCard(cardId, if (isToolFailure) ActionStatus.FAILED else ActionStatus.COMPLETED, out)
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

        _uiState.value = _uiState.value.copy(activeToolName = null)
        return runAgentLoop(model, spokenTurn, step + 1)
    }

    private fun computeCoreState(
        busy: Boolean,
        voiceState: VoiceState,
        activeTool: String?,
        statusText: String,
        hasError: Boolean
    ): JarvisCoreState = when {
        activeTool != null && busy -> JarvisCoreState.EXECUTING
        voiceState == VoiceState.LISTENING_COMMAND -> JarvisCoreState.LISTENING
        voiceState == VoiceState.SPEAKING_GREETING || voiceState == VoiceState.SPEAKING_RESPONSE -> JarvisCoreState.SPEAKING
        busy && statusText.startsWith("Thinking", ignoreCase = true) -> JarvisCoreState.THINKING
        busy -> JarvisCoreState.PROCESSING
        hasError -> JarvisCoreState.ERROR
        voiceState == VoiceState.LISTENING_WAKE -> JarvisCoreState.LISTENING
        else -> JarvisCoreState.IDLE
    }

    private fun appendBubble(
        isUser: Boolean,
        text: String,
        isError: Boolean = false,
        isVoice: Boolean = false,
        attachmentName: String? = null
    ) {
        val item = TranscriptItem.ChatBubble(
            itemId = UUID.randomUUID().toString(),
            isUser = isUser,
            text = text,
            timestampMs = System.currentTimeMillis(),
            isError = isError,
            isVoice = isVoice,
            attachmentName = attachmentName
        )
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
