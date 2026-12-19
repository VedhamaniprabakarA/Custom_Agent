package com.jarvis.aiagent.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.util.Locale

enum class VoiceState {
    IDLE,
    LISTENING_WAKE,
    SPEAKING_GREETING,
    LISTENING_COMMAND,
    SPEAKING_RESPONSE
}

class VoiceAssistantManager(
    private val context: Context,
    private val onStateChanged: (VoiceState, String) -> Unit,
    private val onWakeGreeting: (String) -> Unit,
    private val onCommandRecognized: (String) -> Unit,
    private val onVoiceError: (String) -> Unit,
    private val onRmsChanged: ((Float) -> Unit)? = null,
    private val onPartialText: ((String) -> Unit)? = null
) : TextToSpeech.OnInitListener {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private var wakeModeEnabled = false
    private var muted = false
    private var ttsEnabled = true
    private var speechRate = 0.95f
    private var speechPitch = 0.84f
    private var currentState = VoiceState.IDLE

    private val wakePrefixes = listOf(
        "hey jarvis",
        "hey jaris",
        "hey jarvish",
        "hey jarvas",
        "hi jarvis",
        "hi jaris",
        "ok jarvis",
        "ok jaris",
        "okay jarvis",
        "okay jaris",
        "hello jarvis",
        "jarvis",
        "jaris"
    )

    init {
        tts = TextToSpeech(context.applicationContext, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            configureJarvisMaleVoice()
            ttsReady = true
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}

                override fun onDone(utteranceId: String?) {
                    mainHandler.post { handleTtsComplete(utteranceId) }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    mainHandler.post { handleTtsComplete(utteranceId) }
                }
            })
        }
    }

    private fun configureJarvisMaleVoice() {
        val engine = tts ?: return
        engine.language = Locale.UK
        engine.setPitch(speechPitch)
        engine.setSpeechRate(speechRate)

        val voices = runCatching { engine.voices }.getOrNull().orEmpty()
        val bestMale = selectBestMaleVoice(voices)
        if (bestMale != null) {
            runCatching { engine.voice = bestMale }
        }
    }

    fun applyVoiceSettings(enabled: Boolean, rate: Float, pitch: Float) {
        ttsEnabled = enabled
        speechRate = rate.coerceIn(0.6f, 1.5f)
        speechPitch = pitch.coerceIn(0.6f, 1.4f)
        tts?.setSpeechRate(speechRate)
        tts?.setPitch(speechPitch)
        if (!enabled) {
            tts?.stop()
        }
    }

    fun setMuted(isMuted: Boolean) {
        muted = isMuted
        if (muted) {
            tts?.stop()
            if (currentState == VoiceState.LISTENING_COMMAND) {
                stopListeningInternal()
                onRmsChanged?.invoke(0f)
                updateState(VoiceState.IDLE, "Muted")
            } else if (currentState == VoiceState.SPEAKING_RESPONSE || currentState == VoiceState.SPEAKING_GREETING) {
                updateState(VoiceState.IDLE, "Muted")
            }
        }
    }

    fun stopAll() {
        mainHandler.removeCallbacksAndMessages(null)
        stopListeningInternal()
        tts?.stop()
        onRmsChanged?.invoke(0f)
        onPartialText?.invoke("")
        if (wakeModeEnabled && !muted) {
            scheduleWakeRestart(400L)
        } else {
            updateState(VoiceState.IDLE, "Ready")
        }
    }

    private fun selectBestMaleVoice(voices: Set<Voice>): Voice? {
        val englishVoices = voices.filter { it.locale?.language.equals("en", ignoreCase = true) }
        if (englishVoices.isEmpty()) return null

        val knownMaleTokens = listOf(
            "male", "_m_", "-m-", "rjs", "gbd", "iom", "iol", "tpd",
            "daniel", "arthur", "oliver", "george", "brian", "james", "ryan", "matthew"
        )
        val knownFemaleTokens = listOf(
            "female", "_f_", "-f-", "gba", "gbc", "fis", "sfg", "tpc", "iog",
            "karen", "samantha", "victoria", "serena", "kate", "emma", "amy"
        )

        return englishVoices.maxByOrNull { v ->
            val name = v.name.lowercase(Locale.ROOT)
            val featStr = v.features?.joinToString(" ")?.lowercase(Locale.ROOT).orEmpty()
            var score = 0
            if (v.locale?.country.equals("GB", ignoreCase = true)) score += 100
            if (v.locale?.country.equals("US", ignoreCase = true)) score += 35
            if (knownMaleTokens.any { name.contains(it) || featStr.contains(it) }) score += 90
            if (knownFemaleTokens.any { name.contains(it) || featStr.contains(it) }) score -= 200
            if (!v.isNetworkConnectionRequired) score += 15
            score
        }
    }

    fun isSpeechAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun setWakeMode(enabled: Boolean) {
        wakeModeEnabled = enabled
        mainHandler.removeCallbacksAndMessages(null)
        if (!enabled) {
            stopListeningInternal()
            tts?.stop()
            onRmsChanged?.invoke(0f)
            updateState(VoiceState.IDLE, "Ready")
            return
        }
        if (!isSpeechAvailable()) {
            wakeModeEnabled = false
            onVoiceError("Speech recognition service is unavailable on this device.")
            updateState(VoiceState.IDLE, "Speech unavailable")
            return
        }
        beginListening(VoiceState.LISTENING_WAKE, "Listening for \"Hey Jarvis\"…")
    }

    fun startDirectCommand() {
        mainHandler.removeCallbacksAndMessages(null)
        if (!isSpeechAvailable()) {
            onVoiceError("Speech recognition service is unavailable on this device.")
            return
        }
        tts?.stop()
        onPartialText?.invoke("")
        beginListening(VoiceState.LISTENING_COMMAND, "Listening for your command…")
    }

    fun speakAgentReply(text: String) {
        val cleaned = text.trim()
        if (cleaned.isEmpty() || !ttsReady || !ttsEnabled || muted) {
            if (wakeModeEnabled && !muted) {
                scheduleWakeRestart(400L)
            }
            return
        }
        val spoken = if (cleaned.length > 500) cleaned.take(500) + "..." else cleaned
        stopListeningInternal()
        updateState(VoiceState.SPEAKING_RESPONSE, "Speaking reply…")
        speakInternal(spoken, UTTERANCE_REPLY)
    }

    fun release() {
        wakeModeEnabled = false
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.post {
            recognizer?.destroy()
            recognizer = null
        }
        tts?.stop()
        tts?.shutdown()
        tts = null
    }

    private fun handleTtsComplete(utteranceId: String?) {
        when (utteranceId) {
            UTTERANCE_GREETING -> {
                beginListening(VoiceState.LISTENING_COMMAND, "Listening for command…")
            }
            UTTERANCE_REPLY -> {
                if (wakeModeEnabled) {
                    beginListening(VoiceState.LISTENING_WAKE, "Listening for \"Hey Jarvis\"…")
                } else {
                    updateState(VoiceState.IDLE, "Ready")
                }
            }
        }
    }

    private fun speakInternal(message: String, utteranceId: String) {
        if (!ttsReady || tts == null) {
            handleTtsComplete(utteranceId)
            return
        }
        tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    private fun beginListening(targetState: VoiceState, label: String) {
        mainHandler.post {
            stopListeningInternal()
            updateState(targetState, label)

            val sr = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
            recognizer = sr
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    onRmsChanged?.invoke(normalized)
                }
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    onRmsChanged?.invoke(0f)
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotEmpty() && currentState == VoiceState.LISTENING_COMMAND) {
                        onPartialText?.invoke(partial)
                    }
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}

                override fun onError(error: Int) {
                    if (currentState == VoiceState.LISTENING_WAKE && wakeModeEnabled) {
                        val waitMs = when (error) {
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 1000L
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                                wakeModeEnabled = false
                                onVoiceError("Microphone permission is required for Hey Jarvis.")
                                updateState(VoiceState.IDLE, "Mic permission needed")
                                return
                            }
                            else -> 350L
                        }
                        scheduleWakeRestart(waitMs)
                    } else if (currentState == VoiceState.LISTENING_COMMAND) {
                        val hint = when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH,
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Didn't catch that."
                            SpeechRecognizer.ERROR_AUDIO -> "Microphone audio error."
                            else -> "Voice input stopped (code $error)."
                        }
                        if (wakeModeEnabled) {
                            scheduleWakeRestart(500L)
                        } else {
                            updateState(VoiceState.IDLE, hint)
                        }
                    }
                }

                override fun onResults(results: Bundle?) {
                    val matches = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        .orEmpty()
                    val spokenText = matches.firstOrNull()?.trim().orEmpty()
                    handleRecognizedSpeech(spokenText)
                }
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            }
            sr.startListening(intent)
        }
    }

    private fun handleRecognizedSpeech(spoken: String) {
        if (spoken.isEmpty()) {
            if (wakeModeEnabled) scheduleWakeRestart(300L) else updateState(VoiceState.IDLE, "Ready")
            return
        }

        if (currentState == VoiceState.LISTENING_COMMAND) {
            onRmsChanged?.invoke(0f)
            onPartialText?.invoke(spoken)
            updateState(VoiceState.IDLE, "Processing command…")
            onCommandRecognized(spoken)
            return
        }

        if (currentState == VoiceState.LISTENING_WAKE) {
            val lower = spoken.lowercase(Locale.ROOT)
            val matchedPrefix = wakePrefixes.firstOrNull { prefix ->
                lower == prefix || lower.startsWith("$prefix ") || lower.contains(" $prefix")
            }

            if (matchedPrefix == null) {
                if (wakeModeEnabled) scheduleWakeRestart(250L)
                return
            }

            val idx = lower.indexOf(matchedPrefix)
            val remainder = spoken.substring(idx + matchedPrefix.length)
                .trim(' ', ',', '.', '!', '?')

            if (remainder.isNotEmpty()) {
                updateState(VoiceState.IDLE, "Running: $remainder")
                onCommandRecognized(remainder)
            } else {
                val greeting = "Yes Boss"
                updateState(VoiceState.SPEAKING_GREETING, greeting)
                onWakeGreeting(greeting)
                speakInternal(greeting, UTTERANCE_GREETING)
            }
        }
    }

    private fun scheduleWakeRestart(delayMs: Long) {
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.postDelayed({
            if (wakeModeEnabled &&
                currentState != VoiceState.SPEAKING_GREETING &&
                currentState != VoiceState.SPEAKING_RESPONSE
            ) {
                beginListening(VoiceState.LISTENING_WAKE, "Listening for \"Hey Jarvis\"…")
            }
        }, delayMs)
    }

    private fun stopListeningInternal() {
        runCatching {
            recognizer?.cancel()
            recognizer?.destroy()
        }
        recognizer = null
    }

    private fun updateState(state: VoiceState, label: String) {
        currentState = state
        onStateChanged(state, label)
    }

    companion object {
        private const val UTTERANCE_GREETING = "jarvis_greeting"
        private const val UTTERANCE_REPLY = "jarvis_reply"
    }
}
