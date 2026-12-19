package com.jarvis.aiagent.model

import org.json.JSONArray
import org.json.JSONObject

enum class ProviderType(val id: String, val label: String, val defaultEndpoint: String) {
    OPENAI("openai", "OpenAI", "https://api.openai.com/v1"),
    GROQ("groq", "Groq", "https://api.groq.com/openai/v1"),
    DEEPSEEK("deepseek", "DeepSeek", "https://api.deepseek.com"),
    OPENROUTER("openrouter", "OpenRouter", "https://openrouter.ai/api/v1"),
    MISTRAL("mistral", "Mistral", "https://api.mistral.ai/v1"),
    ANTHROPIC("anthropic", "Anthropic (Claude)", "https://api.anthropic.com/v1"),
    GEMINI("gemini", "Google (Gemini)", "https://generativelanguage.googleapis.com/v1beta"),
    OLLAMA("ollama", "Ollama (LAN/Local)", "http://192.168.1.100:11434"),
    CUSTOM("custom", "Custom OpenAI-compatible", "https://your-provider.example/v1");

    companion object {
        fun fromId(id: String): ProviderType =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: OPENAI
    }
}

data class ModelConfig(
    val id: String,
    val label: String,
    val provider: ProviderType,
    val modelId: String,
    val endpoint: String,
    val apiKey: String
)

data class ToolCall(
    val id: String,
    val name: String,
    val arguments: JSONObject
)

data class LlmResponse(
    val text: String,
    val calls: List<ToolCall>,
    val rawAssistantPayload: Any?
)

data class UiNodeInfo(
    val index: Int,
    val text: String,
    val contentDesc: String,
    val resourceId: String,
    val className: String,
    val clickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val centerX: Int get() = (left + right) / 2
    val centerY: Int get() = (top + bottom) / 2
}

data class InstalledAppInfo(
    val label: String,
    val packageName: String
)

enum class JarvisCoreState(val label: String) {
    IDLE("IDLE"),
    LISTENING("LISTENING"),
    THINKING("THINKING"),
    PROCESSING("PROCESSING"),
    SPEAKING("SPEAKING"),
    EXECUTING("EXECUTING"),
    ERROR("ERROR")
}

sealed class ModelTestStatus {
    data object Untested : ModelTestStatus()
    data object Testing : ModelTestStatus()
    data class Success(val latencyMs: Long, val detail: String) : ModelTestStatus()
    data class Failure(val reason: String) : ModelTestStatus()
}

sealed class TranscriptItem(val id: String) {
    data class ChatBubble(
        val itemId: String,
        val isUser: Boolean,
        val text: String,
        val timestampMs: Long = System.currentTimeMillis(),
        val isError: Boolean = false,
        val isVoice: Boolean = false,
        val attachmentName: String? = null
    ) : TranscriptItem(itemId)

    data class ActionCard(
        val itemId: String,
        val call: ToolCall,
        val autoExecuted: Boolean,
        val status: ActionStatus,
        val result: String? = null,
        val timestampMs: Long = System.currentTimeMillis()
    ) : TranscriptItem(itemId)
}

enum class ActionStatus {
    PENDING_APPROVAL,
    RUNNING,
    COMPLETED,
    FAILED,
    DECLINED
}

data class ConversationMessage(
    val role: String,
    val content: String = "",
    val toolCallsJson: JSONArray? = null,
    val toolCallId: String? = null,
    val toolName: String? = null,
    val rawParts: Any? = null
)
