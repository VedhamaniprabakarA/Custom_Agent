package com.jarvis.aiagent.storage

import android.content.Context
import com.jarvis.aiagent.model.ModelConfig
import com.jarvis.aiagent.model.ProviderType
import org.json.JSONArray
import org.json.JSONObject

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("jarvis_mobile_settings", Context.MODE_PRIVATE)

    fun loadModels(): List<ModelConfig> {
        val raw = prefs.getString(KEY_MODELS, "[]") ?: "[]"
        val arr = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
        val list = mutableListOf<ModelConfig>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            list.add(
                ModelConfig(
                    id = obj.optString("id"),
                    label = obj.optString("label"),
                    provider = ProviderType.fromId(obj.optString("provider")),
                    modelId = obj.optString("modelId"),
                    endpoint = obj.optString("endpoint"),
                    apiKey = obj.optString("apiKey")
                )
            )
        }
        return list
    }

    fun saveModels(models: List<ModelConfig>) {
        val arr = JSONArray()
        for (m in models) {
            arr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("label", m.label)
                    put("provider", m.provider.id)
                    put("modelId", m.modelId)
                    put("endpoint", m.endpoint)
                    put("apiKey", m.apiKey)
                }
            )
        }
        prefs.edit().putString(KEY_MODELS, arr.toString()).apply()
    }

    fun getSelectedModelId(): String? = prefs.getString(KEY_SELECTED_MODEL, null)

    fun setSelectedModelId(id: String?) {
        prefs.edit().putString(KEY_SELECTED_MODEL, id).apply()
    }

    companion object {
        private const val KEY_MODELS = "models_json"
        private const val KEY_SELECTED_MODEL = "selected_model_id"
    }
}
