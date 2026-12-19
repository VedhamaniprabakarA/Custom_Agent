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

    fun isDarkTheme(): Boolean = prefs.getBoolean(KEY_DARK_THEME, true)

    fun setDarkTheme(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_THEME, enabled).apply()
    }

    fun isReduceAnimations(): Boolean = prefs.getBoolean(KEY_REDUCE_ANIM, false)

    fun setReduceAnimations(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REDUCE_ANIM, enabled).apply()
    }

    fun isTtsEnabled(): Boolean = prefs.getBoolean(KEY_TTS_ENABLED, true)

    fun setTtsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_TTS_ENABLED, enabled).apply()
    }

    fun getSpeechRate(): Float = prefs.getFloat(KEY_SPEECH_RATE, 0.95f).coerceIn(0.6f, 1.5f)

    fun setSpeechRate(rate: Float) {
        prefs.edit().putFloat(KEY_SPEECH_RATE, rate.coerceIn(0.6f, 1.5f)).apply()
    }

    fun getSpeechPitch(): Float = prefs.getFloat(KEY_SPEECH_PITCH, 0.84f).coerceIn(0.6f, 1.4f)

    fun setSpeechPitch(pitch: Float) {
        prefs.edit().putFloat(KEY_SPEECH_PITCH, pitch.coerceIn(0.6f, 1.4f)).apply()
    }

    fun isAutoSafeSteps(): Boolean = prefs.getBoolean(KEY_AUTO_SAFE, true)

    fun setAutoSafeSteps(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SAFE, enabled).apply()
    }

    companion object {
        private const val KEY_MODELS = "models_json"
        private const val KEY_SELECTED_MODEL = "selected_model_id"
        private const val KEY_DARK_THEME = "dark_theme"
        private const val KEY_REDUCE_ANIM = "reduce_animations"
        private const val KEY_TTS_ENABLED = "tts_enabled"
        private const val KEY_SPEECH_RATE = "speech_rate"
        private const val KEY_SPEECH_PITCH = "speech_pitch"
        private const val KEY_AUTO_SAFE = "auto_safe_steps"
    }
}
