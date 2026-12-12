package com.jarvis.aiagent.llm

import com.jarvis.aiagent.model.ConversationMessage
import com.jarvis.aiagent.model.LlmResponse
import com.jarvis.aiagent.model.ModelConfig
import com.jarvis.aiagent.model.ProviderType
import com.jarvis.aiagent.model.ToolCall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object LlmClient {

    private const val SYSTEM_PROMPT =
        "You are Jarvis Mobile AI Agent, an Android assistant capable of accessing and automating all apps on the user's phone.\n" +
            "- For Maps & Directions requests (e.g. 'open map location to somewhere and start directions'), call maps_directions(destination=..., mode='driving'|'walking'|'bicycling'|'transit', start_navigation=true|false), then wait_seconds and read_screen if further taps are needed.\n" +
            "- For Gmail / Email requests (e.g. 'open gmail application and read the latest mail'), call open_app(app='gmail'), wait_seconds(2), read_screen(), tap the latest email element index, wait_seconds(1), read_screen(), and summarize the email.\n" +
            "- For any other app, use list_apps or open_app, then read_screen, tap, type_text, swipe, or global_action.\n" +
            "- Never send emails, submit purchases, or delete items without asking the user first."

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
            "List launchable installed Android apps on this phone.",
            JSONObject().put("filter", JSONObject().put("type", "string"))
        )
        addTool(
            "open_app",
            "Open any installed app by name (e.g. 'gmail', 'maps', 'whatsapp', 'youtube') or package name.",
            JSONObject().put("app", JSONObject().put("type", "string")),
            listOf("app")
        )
        addTool(
            "maps_directions",
            "Open Google Maps for directions or turn-by-turn navigation.",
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
            "Open an http or https URL.",
            JSONObject().put("url", JSONObject().put("type", "string")),
            listOf("url")
        )
        addTool(
            "read_screen",
            "Read visible UI elements, text, and clickable indexes from the current screen.",
            JSONObject()
        )
        addTool(
            "tap",
            "Tap a UI element by index from read_screen, or by x/y coordinates.",
            JSONObject().apply {
                put("index", JSONObject().put("type", "integer"))
                put("x", JSONObject().put("type", "number"))
                put("y", JSONObject().put("type", "number"))
            }
        )
        addTool(
            "type_text",
            "Enter text into an editable field index from read_screen.",
            JSONObject().apply {
                put("text", JSONObject().put("type", "string"))
                put("index", JSONObject().put("type", "integer"))
                put("submit", JSONObject().put("type", "boolean"))
            },
            listOf("text")
        )
        addTool(
            "swipe",
            "Scroll or swipe the screen: up, down, left, or right.",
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
            "Perform system navigation: BACK, HOME, RECENTS, NOTIFICATIONS.",
            JSONObject().put("action", JSONObject().put("type", "string")),
            listOf("action")
        )
        addTool(
            "wait_seconds",
            "Wait 0.2 to 10 seconds for an app screen to finish loading.",
            JSONObject().put("seconds", JSONObject().put("type", "number")),
            listOf("seconds")
        )
        return tools
    }

    suspend fun complete(model: ModelConfig, history: List<ConversationMessage>): LlmResponse =
        withContext(Dispatchers.IO) {
            when (model.provider) {
                ProviderType.ANTHROPIC -> completeAnthropic(model, history)
                ProviderType.GEMINI -> completeGemini(model, history)
                ProviderType.OLLAMA -> completeOllama(model, history)
                else -> completeOpenAi(model, history)
            }
        }

    private fun completeOpenAi(model: ModelConfig, history: List<ConversationMessage>): LlmResponse {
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
        }
        val headers = buildMap {
            put("Content-Type", "application/json")
            if (model.apiKey.isNotBlank()) put("Authorization", "Bearer ${model.apiKey}")
        }
        val res = postJson(endpoint, headers, payload)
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

    private fun completeOllama(model: ModelConfig, history: List<ConversationMessage>): LlmResponse {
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
        val res = postJson(endpoint, mapOf("Content-Type" to "application/json"), payload)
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

    private fun completeAnthropic(model: ModelConfig, history: List<ConversationMessage>): LlmResponse {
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
        val res = postJson(endpoint, headers, payload)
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

    private fun completeGemini(model: ModelConfig, history: List<ConversationMessage>): LlmResponse {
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

        val res = postJson(endpoint, mapOf("Content-Type" to "application/json"), payload)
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

    private fun postJson(urlStr: String, headers: Map<String, String>, body: JSONObject): JSONObject {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20000
            readTimeout = 90000
            doOutput = true
            for ((k, v) in headers) setRequestProperty(k, v)
        }
        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
            writer.write(body.toString())
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = BufferedReader(InputStreamReader(stream ?: conn.inputStream, Charsets.UTF_8)).use {
            it.readText()
        }
        val json = runCatching { JSONObject(text) }.getOrElse {
            throw RuntimeException("HTTP $code: $text")
        }
        if (code !in 200..299) {
            val errMsg = json.optJSONObject("error")?.optString("message")
                ?: json.optString("error")
                ?: "HTTP $code"
            throw RuntimeException(errMsg)
        }
        return json
    }
}
