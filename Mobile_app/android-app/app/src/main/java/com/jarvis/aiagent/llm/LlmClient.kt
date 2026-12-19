package com.jarvis.aiagent.llm

import com.jarvis.aiagent.model.ConversationMessage
import com.jarvis.aiagent.model.LlmResponse
import com.jarvis.aiagent.model.ModelConfig
import com.jarvis.aiagent.model.ProviderType
import com.jarvis.aiagent.model.ToolCall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.ceil

object LlmClient {

    private const val MAX_RATE_LIMIT_RETRIES = 3
    private const val MAX_PARSE_RETRIES = 2
    private val RETRY_IN_REGEX = Regex("""try again in\s+(\d+(?:\.\d+)?)\s*(ms|s)\b""", RegexOption.IGNORE_CASE)
    private val TPM_LIMIT_REGEX = Regex("""Limit\s+(\d+).*?Requested\s+(\d+)""", RegexOption.IGNORE_CASE)

    private const val SYSTEM_PROMPT =
        "You are Jarvis, an Android AI agent controlling apps on the user's phone.\n" +
            "- Maps or directions: use maps_directions, then wait and read the screen if needed.\n" +
            "- Gmail or email: open gmail with open_app, wait briefly, use read_screen, tap the latest email index, wait, read_screen again, and summarize.\n" +
            "- Other apps: use list_apps or open_app, then read_screen, tap, type_text, swipe, or global_action.\n" +
            "- Never tap, swipe, or read Jarvis Mobile itself; open the target app first. If an app shows a lock/authentication screen, ask the user to unlock it.\n" +
            "- Call one tool at a time using valid tool arguments. Never write raw tool syntax in text.\n" +
            "- Confirm before sending emails, purchasing, or deleting."

    private fun openAiToolsJson(): JSONArray {
        val tools = JSONArray()
        fun addTool(name: String, desc: String, props: JSONObject, required: List<String> = emptyList()) {
            tools.put(
                JSONObject().apply {
                    put("type", "function")
                    put(
                        "function",
                        JSONObject().apply {
                            put("name", name)
                            put("description", desc)
                            put(
                                "parameters",
                                JSONObject().apply {
                                    put("type", "object")
                                    put("properties", props)
                                    if (required.isNotEmpty()) {
                                        put("required", JSONArray(required))
                                    }
                                }
                            )
                        }
                    )
                }
            )
        }

        addTool(
            "list_apps",
            "List installed apps.",
            JSONObject().put("filter", JSONObject().put("type", "string"))
        )
        addTool(
            "open_app",
            "Open app by name or package.",
            JSONObject().put("app", JSONObject().put("type", "string")),
            listOf("app")
        )
        addTool(
            "maps_directions",
            "Open Google Maps directions/navigation.",
            JSONObject().apply {
                put("destination", JSONObject().put("type", "string"))
                put(
                    "mode",
                    JSONObject().put("type", "string").put(
                        "enum",
                        JSONArray(listOf("driving", "walking", "bicycling", "transit"))
                    )
                )
                put("start_navigation", JSONObject().put("type", "boolean"))
            },
            listOf("destination")
        )
        addTool(
            "open_url",
            "Open http(s) URL.",
            JSONObject().put("url", JSONObject().put("type", "string")),
            listOf("url")
        )
        addTool(
            "read_screen",
            "Read visible UI elements and indexes.",
            JSONObject()
        )
        addTool(
            "tap",
            "Tap element index or x/y.",
            JSONObject().apply {
                put("index", JSONObject().put("type", "integer"))
                put("x", JSONObject().put("type", "number"))
                put("y", JSONObject().put("type", "number"))
            }
        )
        addTool(
            "type_text",
            "Type text into editable element index.",
            JSONObject().apply {
                put("text", JSONObject().put("type", "string"))
                put("index", JSONObject().put("type", "integer"))
                put("submit", JSONObject().put("type", "boolean"))
            },
            listOf("text")
        )
        addTool(
            "swipe",
            "Swipe/scroll screen.",
            JSONObject().put(
                "direction",
                JSONObject().put("type", "string").put(
                    "enum",
                    JSONArray(listOf("up", "down", "left", "right"))
                )
            )
        )
        addTool(
            "global_action",
            "System action: BACK, HOME, RECENTS, NOTIFICATIONS.",
            JSONObject().put("action", JSONObject().put("type", "string")),
            listOf("action")
        )
        addTool(
            "wait_seconds",
            "Wait 0.2-10s for screen load.",
            JSONObject().put("seconds", JSONObject().put("type", "number")),
            listOf("seconds")
        )
        return tools
    }

    suspend fun complete(
        model: ModelConfig,
        history: List<ConversationMessage>,
        onStatus: ((String) -> Unit)? = null
    ): LlmResponse =
        withContext(Dispatchers.IO) {
            val trimmed = compactHistory(history, model)
            try {
                when (model.provider) {
                    ProviderType.ANTHROPIC -> completeAnthropic(model, trimmed, onStatus)
                    ProviderType.GEMINI -> completeGemini(model, trimmed, onStatus)
                    ProviderType.OLLAMA -> completeOllama(model, trimmed, onStatus)
                    else -> completeOpenAi(model, trimmed, onStatus)
                }
            } catch (e: Exception) {
                throw RuntimeException(redactSecret(e.message ?: e.toString(), model.apiKey))
            }
        }

    suspend fun testConnection(model: ModelConfig): Pair<Long, String> =
        withContext(Dispatchers.IO) {
            val start = System.currentTimeMillis()
            val detail = try {
                when (model.provider) {
                    ProviderType.OLLAMA -> {
                        val url = "${model.endpoint.trimEnd('/')}/api/tags"
                        val body = getJson(url, mapOf("Accept" to "application/json"))
                        val count = body.optJSONArray("models")?.length() ?: 0
                        "Ollama online · $count local model(s)"
                    }
                    ProviderType.GEMINI -> {
                        val baseUrl = model.endpoint.trimEnd('/')
                        val encodedModel = URLEncoder.encode(model.modelId, "UTF-8")
                        val encodedKey = URLEncoder.encode(model.apiKey, "UTF-8")
                        val url = "$baseUrl/models/$encodedModel:generateContent?key=$encodedKey"
                        val payload = JSONObject().put(
                            "contents",
                            JSONArray().put(
                                JSONObject().put("role", "user").put(
                                    "parts",
                                    JSONArray().put(JSONObject().put("text", "Reply OK"))
                                )
                            )
                        )
                        postJson(url, mapOf("Content-Type" to "application/json"), payload)
                        "Gemini endpoint verified"
                    }
                    ProviderType.ANTHROPIC -> {
                        val url = "${model.endpoint.trimEnd('/')}/messages"
                        val payload = JSONObject().apply {
                            put("model", model.modelId)
                            put("max_tokens", 16)
                            put(
                                "messages",
                                JSONArray().put(
                                    JSONObject().put("role", "user").put("content", "Reply OK")
                                )
                            )
                        }
                        val headers = mapOf(
                            "Content-Type" to "application/json",
                            "x-api-key" to model.apiKey,
                            "anthropic-version" to "2023-06-01"
                        )
                        postJson(url, headers, payload)
                        "Anthropic endpoint verified"
                    }
                    else -> {
                        val url = "${model.endpoint.trimEnd('/')}/chat/completions"
                        val payload = JSONObject().apply {
                            put("model", model.modelId)
                            put("max_tokens", 16)
                            put(
                                "messages",
                                JSONArray().put(
                                    JSONObject().put("role", "user").put("content", "Reply OK")
                                )
                            )
                        }
                        val headers = buildMap {
                            put("Content-Type", "application/json")
                            if (model.apiKey.isNotBlank()) put("Authorization", "Bearer ${model.apiKey}")
                        }
                        postJson(url, headers, payload)
                        "${model.provider.label} endpoint verified"
                    }
                }
            } catch (e: Exception) {
                throw RuntimeException(redactSecret(e.message ?: "Connection failed", model.apiKey))
            }
            val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            elapsed to detail
        }

    suspend fun fetchOllamaModels(endpoint: String): List<String> =
        withContext(Dispatchers.IO) {
            val url = "${endpoint.trimEnd('/')}/api/tags"
            val body = getJson(url, mapOf("Accept" to "application/json"))
            val arr = body.optJSONArray("models") ?: return@withContext emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val name = arr.optJSONObject(i)?.optString("name")?.trim().orEmpty()
                    if (name.isNotEmpty()) add(name)
                }
            }
        }

    private fun redactSecret(message: String, secret: String): String {
        val trimmed = secret.trim()
        return if (trimmed.length >= 4) {
            message.replace(trimmed, "••••")
        } else {
            message
        }
    }

    private fun getJson(urlStr: String, headers: Map<String, String>): JSONObject {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 15000
            for ((k, v) in headers) setRequestProperty(k, v)
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = BufferedReader(InputStreamReader(stream ?: conn.inputStream, Charsets.UTF_8)).use {
                it.readText()
            }
            if (code in 200..299) {
                runCatching { JSONObject(text) }.getOrDefault(JSONObject())
            } else {
                throw RuntimeException("HTTP $code: $text")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun compactHistory(
        history: List<ConversationMessage>,
        model: ModelConfig
    ): List<ConversationMessage> {
        val isTightBudget = model.provider == ProviderType.GROQ
        val maxHistoryChars = if (isTightBudget) 6000 else 16000
        val maxSingleToolChars = if (isTightBudget) 2900 else 6000

        val lastReadScreenIdx = history.indexOfLast { it.role == "tool" && it.toolName == "read_screen" }
        val lastListAppsIdx = history.indexOfLast { it.role == "tool" && it.toolName == "list_apps" }

        val compacted = history.mapIndexed { idx, m ->
            if (m.role != "tool") {
                m
            } else {
                val content = when {
                    m.toolName == "read_screen" && idx != lastReadScreenIdx ->
                        "[Earlier screen snapshot omitted]"
                    m.toolName == "list_apps" && idx != lastListAppsIdx ->
                        "[Earlier app list omitted]"
                    m.content.length > maxSingleToolChars ->
                        m.content.take(maxSingleToolChars) + "\n... [truncated]"
                    else -> m.content
                }
                if (content === m.content) m else m.copy(content = content)
            }
        }

        // Group assistant messages with their following tool results so tool pairing stays valid.
        val groups = mutableListOf<List<ConversationMessage>>()
        var i = 0
        while (i < compacted.size) {
            val m = compacted[i]
            if (m.role == "assistant") {
                val group = mutableListOf(m)
                var j = i + 1
                while (j < compacted.size && compacted[j].role == "tool") {
                    group.add(compacted[j])
                    j++
                }
                groups.add(group)
                i = j
            } else {
                groups.add(listOf(m))
                i++
            }
        }

        fun groupChars(group: List<ConversationMessage>): Int =
            group.sumOf { it.content.length + (it.toolCallsJson?.toString()?.length ?: 0) + 24 }

        val keptIndices = mutableListOf<Int>()
        var totalChars = 0
        for (idx in groups.indices.reversed()) {
            val size = groupChars(groups[idx])
            if (keptIndices.isNotEmpty() && totalChars + size > maxHistoryChars) {
                break
            }
            keptIndices.add(idx)
            totalChars += size
        }
        keptIndices.reverse()

        // Ensure the active user goal is preserved when trimming drops earlier turns.
        if (keptIndices.isNotEmpty()) {
            val firstIdx = keptIndices.first()
            if (groups[firstIdx].first().role == "assistant" && firstIdx > 0) {
                val lastUserBefore = (firstIdx - 1 downTo 0)
                    .firstOrNull { groups[it].size == 1 && groups[it].first().role == "user" }
                if (lastUserBefore != null) {
                    keptIndices.add(0, lastUserBefore)
                }
            }
        }

        val result = keptIndices.flatMap { groups[it] }
        return result.dropWhile { it.role == "tool" }
    }

    private suspend fun completeOpenAi(
        model: ModelConfig,
        history: List<ConversationMessage>,
        onStatus: ((String) -> Unit)?
    ): LlmResponse {
        val endpoint = "${model.endpoint.trimEnd('/')}/chat/completions"
        val msgs = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
            for (m in history) {
                val obj = JSONObject().put("role", m.role)
                if (m.role == "tool") {
                    obj.put("tool_call_id", m.toolCallId ?: "")
                    obj.put("name", m.toolName ?: "")
                    obj.put("content", m.content)
                } else {
                    obj.put("content", m.content)
                    if (m.toolCallsJson != null) {
                        obj.put("tool_calls", m.toolCallsJson)
                    }
                }
                put(obj)
            }
        }
        val payload = JSONObject().apply {
            put("model", model.modelId)
            put("messages", msgs)
            put("tools", openAiToolsJson())
            put("tool_choice", "auto")
            if (model.provider == ProviderType.GROQ) {
                put("temperature", 0.1)
                put("parallel_tool_calls", false)
            }
        }
        val headers = buildMap {
            put("Content-Type", "application/json")
            if (model.apiKey.isNotBlank()) put("Authorization", "Bearer ${model.apiKey}")
        }
        val res = postJson(endpoint, headers, payload, onStatus)
        val msg = res.getJSONArray("choices").getJSONObject(0).getJSONObject("message")
        val text = if (msg.isNull("content")) "" else msg.optString("content", "")
        val tcArray = msg.optJSONArray("tool_calls")
        val calls = mutableListOf<ToolCall>()
        if (tcArray != null) {
            for (i in 0 until tcArray.length()) {
                val tc = tcArray.getJSONObject(i)
                val fn = tc.getJSONObject("function")
                val rawArgs = fn.opt("arguments")
                val argsObj = when (rawArgs) {
                    is JSONObject -> rawArgs
                    is String -> runCatching { JSONObject(rawArgs) }.getOrDefault(JSONObject())
                    else -> JSONObject()
                }
                calls.add(ToolCall(tc.optString("id", "call_$i"), fn.getString("name"), argsObj))
            }
        }
        return LlmResponse(text, calls, tcArray)
    }

    private suspend fun completeOllama(
        model: ModelConfig,
        history: List<ConversationMessage>,
        onStatus: ((String) -> Unit)?
    ): LlmResponse {
        val endpoint = "${model.endpoint.trimEnd('/')}/api/chat"
        val msgs = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
            for (m in history) {
                val obj = JSONObject().put("role", m.role).put("content", m.content)
                if (m.toolCallsJson != null) obj.put("tool_calls", m.toolCallsJson)
                put(obj)
            }
        }
        val payload = JSONObject().apply {
            put("model", model.modelId)
            put("stream", false)
            put("messages", msgs)
            put("tools", openAiToolsJson())
        }
        val res = postJson(endpoint, mapOf("Content-Type" to "application/json"), payload, onStatus)
        val msg = res.getJSONObject("message")
        val text = msg.optString("content", "")
        val tcArray = msg.optJSONArray("tool_calls")
        val calls = mutableListOf<ToolCall>()
        if (tcArray != null) {
            for (i in 0 until tcArray.length()) {
                val tc = tcArray.getJSONObject(i)
                val fn = tc.getJSONObject("function")
                val argsObj = fn.optJSONObject("arguments") ?: JSONObject()
                calls.add(ToolCall("ollama_$i", fn.getString("name"), argsObj))
            }
        }
        return LlmResponse(text, calls, tcArray)
    }

    private suspend fun completeAnthropic(
        model: ModelConfig,
        history: List<ConversationMessage>,
        onStatus: ((String) -> Unit)?
    ): LlmResponse {
        val endpoint = "${model.endpoint.trimEnd('/')}/messages"
        val tools = JSONArray()
        val base = openAiToolsJson()
        for (i in 0 until base.length()) {
            val fn = base.getJSONObject(i).getJSONObject("function")
            tools.put(
                JSONObject().apply {
                    put("name", fn.getString("name"))
                    put("description", fn.getString("description"))
                    put("input_schema", fn.getJSONObject("parameters"))
                }
            )
        }
        val msgs = JSONArray()
        for (m in history) {
            val contentValue: Any = when {
                m.rawParts is JSONArray -> m.rawParts
                m.role == "tool" -> JSONArray().put(
                    JSONObject().apply {
                        put("type", "tool_result")
                        put("tool_use_id", m.toolCallId ?: "")
                        put("content", m.content)
                    }
                )
                else -> m.content
            }
            val role = if (m.role == "tool") "user" else m.role
            msgs.put(JSONObject().put("role", role).put("content", contentValue))
        }
        val payload = JSONObject().apply {
            put("model", model.modelId)
            put("max_tokens", 2048)
            put("system", SYSTEM_PROMPT)
            put("messages", msgs)
            put("tools", tools)
        }
        val headers = mapOf(
            "Content-Type" to "application/json",
            "x-api-key" to model.apiKey,
            "anthropic-version" to "2023-06-01"
        )
        val res = postJson(endpoint, headers, payload, onStatus)
        val blocks = res.optJSONArray("content") ?: JSONArray()
        val textParts = mutableListOf<String>()
        val calls = mutableListOf<ToolCall>()
        for (i in 0 until blocks.length()) {
            val b = blocks.getJSONObject(i)
            when (b.optString("type")) {
                "text" -> textParts.add(b.optString("text"))
                "tool_use" -> calls.add(
                    ToolCall(
                        id = b.optString("id"),
                        name = b.optString("name"),
                        arguments = b.optJSONObject("input") ?: JSONObject()
                    )
                )
            }
        }
        return LlmResponse(textParts.joinToString("\n"), calls, blocks)
    }

    private suspend fun completeGemini(
        model: ModelConfig,
        history: List<ConversationMessage>,
        onStatus: ((String) -> Unit)?
    ): LlmResponse {
        val baseUrl = model.endpoint.trimEnd('/')
        val encodedModel = URLEncoder.encode(model.modelId, "UTF-8")
        val encodedKey = URLEncoder.encode(model.apiKey, "UTF-8")
        val endpoint = "$baseUrl/models/$encodedModel:generateContent?key=$encodedKey"

        val declarations = JSONArray()
        val base = openAiToolsJson()
        for (i in 0 until base.length()) {
            declarations.put(base.getJSONObject(i).getJSONObject("function"))
        }

        val contents = JSONArray()
        for (m in history) {
            val role = if (m.role == "assistant") "model" else "user"
            val parts = when {
                m.rawParts is JSONArray -> m.rawParts
                m.role == "tool" -> JSONArray().put(
                    JSONObject().put(
                        "functionResponse",
                        JSONObject().apply {
                            put("name", m.toolName ?: "")
                            put("response", JSONObject().put("result", m.content))
                        }
                    )
                )
                else -> JSONArray().put(JSONObject().put("text", m.content))
            }
            contents.put(JSONObject().put("role", role).put("parts", parts))
        }

        val payload = JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", SYSTEM_PROMPT)))
            )
            put("contents", contents)
            put("tools", JSONArray().put(JSONObject().put("functionDeclarations", declarations)))
        }

        val res = postJson(endpoint, mapOf("Content-Type" to "application/json"), payload, onStatus)
        val parts = res.getJSONArray("candidates")
            .getJSONObject(0)
            .getJSONObject("content")
            .optJSONArray("parts") ?: JSONArray()

        val textParts = mutableListOf<String>()
        val calls = mutableListOf<ToolCall>()
        for (i in 0 until parts.length()) {
            val p = parts.getJSONObject(i)
            if (p.has("text")) textParts.add(p.getString("text"))
            if (p.has("functionCall")) {
                val fc = p.getJSONObject("functionCall")
                calls.add(
                    ToolCall(
                        id = "gemini_$i",
                        name = fc.getString("name"),
                        arguments = fc.optJSONObject("args") ?: JSONObject()
                    )
                )
            }
        }
        return LlmResponse(textParts.joinToString("\n"), calls, parts)
    }

    private suspend fun postJson(
        urlStr: String,
        headers: Map<String, String>,
        body: JSONObject,
        onStatus: ((String) -> Unit)? = null
    ): JSONObject {
        var rateLimitAttempt = 0
        var parseAttempt = 0
        while (true) {
            val payloadBytes = body.toString().toByteArray(Charsets.UTF_8)
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 20000
                readTimeout = 90000
                doOutput = true
                for ((k, v) in headers) setRequestProperty(k, v)
            }
            val code: Int
            val text: String
            val retryAfterHeader: String?
            try {
                conn.outputStream.use { out ->
                    out.write(payloadBytes)
                }
                code = conn.responseCode
                retryAfterHeader = conn.getHeaderField("Retry-After")
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                text = BufferedReader(InputStreamReader(stream ?: conn.inputStream, Charsets.UTF_8)).use {
                    it.readText()
                }
            } finally {
                conn.disconnect()
            }

            val json = runCatching { JSONObject(text) }.getOrNull()
            if (code in 200..299) {
                return json ?: throw RuntimeException("HTTP $code: $text")
            }

            val errObj = json?.optJSONObject("error")
            val errCode = errObj?.optString("code").orEmpty()
            val errMsg = errObj?.optString("message")?.takeIf { it.isNotBlank() }
                ?: json?.optString("error")?.takeIf { it.isNotBlank() }
                ?: "HTTP $code: $text"
            val failedGen = errObj?.optString("failed_generation").orEmpty()

            if (code == 429) {
                val limitMatch = TPM_LIMIT_REGEX.find(errMsg)
                if (limitMatch != null) {
                    val limit = limitMatch.groupValues[1].toIntOrNull()
                    val requested = limitMatch.groupValues[2].toIntOrNull()
                    if (limit != null && requested != null && requested > limit) {
                        throw RuntimeException(
                            "Single request ($requested tokens) exceeds the model's $limit TPM limit. " +
                                "Tap 'New' to clear chat or switch to a higher-limit model.\n\n$errMsg"
                        )
                    }
                }
                if (rateLimitAttempt < MAX_RATE_LIMIT_RETRIES) {
                    val waitMs = parseRetryDelayMs(retryAfterHeader, errMsg, rateLimitAttempt)
                    val waitSec = ceil(waitMs / 1000.0).toInt()
                    rateLimitAttempt++
                    onStatus?.invoke("Rate limited — retrying in ${waitSec}s ($rateLimitAttempt/$MAX_RATE_LIMIT_RETRIES)…")
                    delay(waitMs)
                    continue
                }
                throw RuntimeException(
                    "Rate limit persisted after $MAX_RATE_LIMIT_RETRIES retries. Wait a few seconds or switch models.\n\n$errMsg"
                )
            }

            val isParseError = code == 400 && (
                errCode.equals("tool_use_failed", ignoreCase = true) ||
                    errCode.equals("json_validate_failed", ignoreCase = true) ||
                    errMsg.contains("Parsing failed", ignoreCase = true) ||
                    errMsg.contains("Failed to call a function", ignoreCase = true) ||
                    failedGen.isNotBlank()
                )
            if (isParseError) {
                if (parseAttempt < MAX_PARSE_RETRIES) {
                    parseAttempt++
                    if (body.has("temperature")) {
                        body.put("temperature", if (parseAttempt == 1) 0.0 else 0.3)
                    }
                    onStatus?.invoke("Model output glitch — retrying ($parseAttempt/$MAX_PARSE_RETRIES)…")
                    delay(700L)
                    continue
                }
                val detail = if (failedGen.isNotBlank()) {
                    "\nOutput snippet: ${failedGen.replace(Regex("\\s+"), " ").take(160)}"
                } else {
                    ""
                }
                throw RuntimeException("$errMsg$detail")
            }

            throw RuntimeException(errMsg)
        }
    }

    private fun parseRetryDelayMs(retryAfterHeader: String?, errMsg: String, attempt: Int): Long {
        val headerSeconds = retryAfterHeader?.trim()?.toDoubleOrNull()
        val parsedMs = if (headerSeconds != null && headerSeconds > 0) {
            (headerSeconds * 1000.0).toLong()
        } else {
            val match = RETRY_IN_REGEX.find(errMsg)
            if (match != null) {
                val value = match.groupValues[1].toDoubleOrNull() ?: 3.0
                val unit = match.groupValues[2].lowercase()
                if (unit == "ms") value.toLong() else (value * 1000.0).toLong()
            } else {
                3_000L * (attempt + 1)
            }
        }
        return (parsedMs + 500L).coerceIn(1_000L, 35_000L)
    }
}
