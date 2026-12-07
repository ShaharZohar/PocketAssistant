package com.example.pocketassistant.voice

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

data class VoiceOption(
    val name: String,
    val displayName: String,
    val genderHint: String,
    val isNeural: Boolean
)

/**
 * VoiceManager - Central Audio & Speech Coordinator for Pocket Assistant.
 * Integrates:
 *   - Ultra-natural Neural Male TTS (Hebrew: Avri, English: Guy / Christopher) via RelayAudioPlayer
 *   - Neural TTS Streaming via Mac Relay Server (Primary)
 *   - Offline on-device fallback TTS via Android TextToSpeech
 *   - Native Android STT (Google Speech Services / Samsung Voice)
 */
class VoiceManager(private val context: Context) : TextToSpeech.OnInitListener {

    companion object {
        private const val TAG = "VoiceManager"
        const val STT_AUTO = "auto"
        const val VOICE_AUTO = "auto"

        // Neural Male Voices
        const val VOICE_HEBREW_AVRI = "he-IL-AvriNeural"
        const val VOICE_ENGLISH_GUY = "en-US-GuyNeural"
        const val VOICE_ENGLISH_CHRISTOPHER = "en-US-ChristopherNeural"
        const val VOICE_SYSTEM_FALLBACK = "system_offline"

        const val STT_LANG_HEBREW = "he"
        const val STT_LANG_ENGLISH = "en"
        const val STT_LANG_AUTO = "auto"

        fun containsHebrew(text: String): Boolean {
            return text.any { it in '\u0590'..'\u05FF' }
        }
    }

    private val prefs = context.getSharedPreferences("voice_prefs", Context.MODE_PRIVATE)

    // Native Speech Recognizer
    private var speechRecognizer: SpeechRecognizer? = null
    private var isNativeListening = false

    // TTS Engines: Neural Relay Streaming (Primary) & Local TextToSpeech (Fallback)
    val relayAudioPlayer = RelayAudioPlayer(
        context = context,
        relayHost = prefs.getString("relay_host", if (
            Build.FINGERPRINT.contains("generic") ||
            Build.MODEL.contains("sdk") ||
            Build.HARDWARE.contains("ranchu") ||
            Build.HARDWARE.contains("goldfish")
        ) "10.0.2.2" else "192.168.68.105") ?: "192.168.68.105",
        authToken = prefs.getString("relay_auth_token", "") ?: ""
    )

    private var tts: TextToSpeech? = null
    private var isTtsReady = false

    // Reactive State Flows
    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _spokenText = MutableStateFlow("")
    val spokenText: StateFlow<String> = _spokenText.asStateFlow()

    private val _normalizedRms = MutableStateFlow(0f)
    val normalizedRms: StateFlow<Float> = _normalizedRms.asStateFlow()

    private val _isContinuousMode = MutableStateFlow(true)
    val isContinuousMode: StateFlow<Boolean> = _isContinuousMode.asStateFlow()
    var isContinuousModeEnabled: Boolean
        get() = _isContinuousMode.value
        set(value) { _isContinuousMode.value = value }

    // STT Language: Always Auto (bilingual/system default)
    private val _sttLanguage = MutableStateFlow(STT_LANG_AUTO)
    val sttLanguage: StateFlow<String> = _sttLanguage.asStateFlow()

    // STT Engine: Native Android Speech Services
    private val _sttEngine = MutableStateFlow(STT_AUTO)
    val sttEngine: StateFlow<String> = _sttEngine.asStateFlow()

    // Neural Male Voice Personas
    private val _availableVoices = MutableStateFlow<List<VoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<VoiceOption>> = _availableVoices.asStateFlow()

    private val _selectedVoiceName = MutableStateFlow(
        prefs.getString("selected_voice", VOICE_AUTO)?.let { saved ->
            if (saved.contains("-local") || saved.contains("-network") || saved.startsWith("en-us-x-") || saved.startsWith("he-il-x-")) {
                prefs.edit().putString("selected_voice", VOICE_AUTO).apply()
                VOICE_AUTO
            } else {
                saved
            }
        } ?: VOICE_AUTO
    )
    val selectedVoiceName: StateFlow<String> = _selectedVoiceName.asStateFlow()

    private val _speechRate = MutableStateFlow(prefs.getFloat("speech_rate", 1.0f))
    val speechRate: StateFlow<Float> = _speechRate.asStateFlow()

    private val _speechPitch = MutableStateFlow(prefs.getFloat("speech_pitch", 1.0f))
    val speechPitch: StateFlow<Float> = _speechPitch.asStateFlow()

    private var inactivityTimerJob: Job? = null
    private var toneGenerator: ToneGenerator? = null

    var onSpeechFinishedListener: ((String) -> Unit)? = null
    var onSpeechCompletedListener: (() -> Unit)? = null

    private val sentenceBuffer = StringBuilder()
    private val activeUtteranceCounter = AtomicInteger(0)
    private var lastUtteranceId: String? = null

    private val scope = CoroutineScope(Dispatchers.Main)

    init {
        try {
            toneGenerator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70)
        } catch (_: Exception) {}

        loadAvailableVoices()
        setupRelayAudioListeners()
        initLocalTtsFallback()
        initSpeechRecognizer()
    }

    private fun setupRelayAudioListeners() {
        relayAudioPlayer.onPlaybackStartedListener = {
            _isSpeaking.value = true
        }

        relayAudioPlayer.onPlaybackFinishedListener = {
            if (activeUtteranceCounter.get() <= 0) {
                _isSpeaking.value = false
                if (isContinuousModeEnabled && sentenceBuffer.isEmpty()) {
                    scope.launch {
                        delay(400)
                        onSpeechCompletedListener?.invoke()
                    }
                }
            }
        }

        relayAudioPlayer.onPlaybackErrorListener = { text, error ->
            Log.w(TAG, "Relay neural TTS failed, falling back to local TTS for: '$text'", error)
            speakLocalFallback(text)
        }

        scope.launch {
            relayAudioPlayer.isSpeaking.collect { speaking ->
                if (speaking) {
                    _isSpeaking.value = true
                } else if (activeUtteranceCounter.get() <= 0) {
                    _isSpeaking.value = false
                }
            }
        }
    }

    private fun initLocalTtsFallback() {
        tts = TextToSpeech(context, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.US
            isTtsReady = true
            setupTtsProgressListener()
        }
    }

    private fun loadAvailableVoices() {
        _availableVoices.value = listOf(
            VoiceOption(
                name = VOICE_AUTO,
                displayName = "✨ Auto-Detect (Avri / Guy Male)",
                genderHint = "Male",
                isNeural = true
            ),
            VoiceOption(
                name = VOICE_HEBREW_AVRI,
                displayName = "🇮🇱 עברית - אברי (Avri Male)",
                genderHint = "Male",
                isNeural = true
            ),
            VoiceOption(
                name = VOICE_ENGLISH_GUY,
                displayName = "🇺🇸 English - Guy (Natural Male)",
                genderHint = "Male",
                isNeural = true
            ),
            VoiceOption(
                name = VOICE_ENGLISH_CHRISTOPHER,
                displayName = "🇺🇸 English - Christopher (Studio Male)",
                genderHint = "Male",
                isNeural = true
            ),
            VoiceOption(
                name = VOICE_SYSTEM_FALLBACK,
                displayName = "📱 Local System Fallback (Offline)",
                genderHint = "Neutral",
                isNeural = false
            )
        )
    }

    fun setRelayHost(ip: String) {
        relayAudioPlayer.relayHost = ip
        prefs.edit().putString("relay_host", ip).apply()
    }

    fun setRelayAuthToken(token: String) {
        val trimmed = token.trim()
        relayAudioPlayer.authToken = trimmed
        prefs.edit().putString("relay_auth_token", trimmed).apply()
    }

    fun setSttEngine(engine: String) {
        _sttEngine.value = engine
        prefs.edit().putString("stt_engine", engine).apply()
    }

    fun setSttLanguage(lang: String) {
        _sttLanguage.value = STT_LANG_AUTO
        prefs.edit().putString("stt_lang", STT_LANG_AUTO).apply()
    }

    fun setVoice(voiceName: String) {
        _selectedVoiceName.value = voiceName
        prefs.edit().putString("selected_voice", voiceName).apply()
    }

    fun setSpeechRate(rate: Float) {
        _speechRate.value = rate
        prefs.edit().putFloat("speech_rate", rate).apply()
        tts?.setSpeechRate(rate)
    }

    fun setSpeechPitch(pitch: Float) {
        _speechPitch.value = pitch
        prefs.edit().putFloat("speech_pitch", pitch).apply()
        tts?.setPitch(pitch)
    }

    fun previewVoice(sampleText: String? = null) {
        stopSpeaking()

        val textToSpeak = sampleText ?: run {
            val isHebrew = _selectedVoiceName.value == VOICE_HEBREW_AVRI ||
                    (_selectedVoiceName.value == VOICE_AUTO && _sttLanguage.value == STT_LANG_HEBREW)
            if (isHebrew) {
                "שלום! אני העוזר האישי שלך. הקול שלי עכשיו טבעי, ברור ופחות רובוטי."
            } else {
                "Hello! I am your AI assistant. My voice is now natural, human, and conversational."
            }
        }

        val cleaned = cleanTextForSpeech(textToSpeak)
        if (_selectedVoiceName.value == VOICE_SYSTEM_FALLBACK) {
            speakLocalFallback(cleaned)
        } else {
            relayAudioPlayer.enqueue(cleaned, _selectedVoiceName.value, _speechRate.value)
        }
    }

    /**
     * Cleans markdown, URLs, technical symbols, and emojis so speech sounds natural and non-robotic.
     */
    fun cleanTextForSpeech(raw: String): String {
        var text = raw
        text = text.replace(Regex("```[\\s\\S]*?```"), " Here is the code. ")
        text = text.replace(Regex("`([^`]+)`"), "$1")
        text = text.replace(Regex("^#{1,6}\\s*", RegexOption.MULTILINE), "")
        text = text.replace(Regex("\\[([^]]+)]\\([^)]+\\)"), "$1")
        text = text.replace(Regex("\\*\\*([^*]+)\\*\\*"), "$1")
        text = text.replace(Regex("\\*([^*]+)\\*"), "$1")
        text = text.replace(Regex("__([^_]+)__"), "$1")
        text = text.replace(Regex("_([^_]+)_"), "$1")
        text = text.replace(Regex("https?://\\S+"), " web link ")
        text = text.replace(Regex("^[\\s]*[-*•]\\s*", RegexOption.MULTILINE), "")
        text = text.replace(Regex("\\[\\d+]"), "")
        // Remove emoji and non-speech symbols
        text = text.replace(Regex("[\\p{So}\\p{Sk}\\p{Cn}]"), "")
        return text.replace(Regex("\\s+"), " ").trim()
    }

    /**
     * Streams an incoming token to speech synthesis.
     * Cuts tokens into natural sentences at punctuation marks (. ? ! \n).
     */
    fun feedTokenToSpeech(token: String) {
        sentenceBuffer.append(token)

        val text = sentenceBuffer.toString()
        val sentencePunctuation = listOf(".", "?", "!", "\n")
        val cutIndex = sentencePunctuation.map { text.indexOf(it) }.filter { it != -1 }.minOrNull()

        if (cutIndex != null) {
            val sentenceToSpeak = text.substring(0, cutIndex + 1).trim()
            sentenceBuffer.delete(0, cutIndex + 1)
            val cleaned = cleanTextForSpeech(sentenceToSpeak)

            if (cleaned.isNotBlank()) {
                if (_selectedVoiceName.value == VOICE_SYSTEM_FALLBACK) {
                    speakLocalFallback(cleaned)
                } else {
                    relayAudioPlayer.enqueue(cleaned, _selectedVoiceName.value, _speechRate.value)
                }
            }
        }
    }

    /**
     * Flushes any remaining sentence in the buffer when the LLM finishes streaming.
     */
    fun flushRemainingSpeech() {
        val remaining = sentenceBuffer.toString().trim()
        sentenceBuffer.clear()

        val cleaned = cleanTextForSpeech(remaining)
        if (cleaned.isNotBlank()) {
            if (_selectedVoiceName.value == VOICE_SYSTEM_FALLBACK) {
                speakLocalFallback(cleaned)
            } else {
                relayAudioPlayer.enqueue(cleaned, _selectedVoiceName.value, _speechRate.value)
            }
        } else if (!relayAudioPlayer.isSpeaking.value && activeUtteranceCounter.get() == 0) {
            if (isContinuousModeEnabled) {
                scope.launch {
                    delay(300)
                    onSpeechCompletedListener?.invoke()
                }
            }
        }
    }

    /**
     * Fallback to Android local TTS if relay server is offline or unreachable.
     */
    private fun speakLocalFallback(text: String) {
        if (!isTtsReady) return
        val isHebrew = containsHebrew(text)
        if (isHebrew) {
            tts?.language = Locale("he", "IL")
        } else {
            tts?.language = Locale.US
        }
        val id = "local_${System.currentTimeMillis()}_${activeUtteranceCounter.incrementAndGet()}"
        lastUtteranceId = id
        tts?.speak(text, TextToSpeech.QUEUE_ADD, null, id)
    }

    fun stopSpeaking() {
        sentenceBuffer.clear()
        relayAudioPlayer.stop()
        tts?.stop()
        activeUtteranceCounter.set(0)
        lastUtteranceId = null
        _isSpeaking.value = false
    }

    private fun setupTtsProgressListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _isSpeaking.value = true
            }

            override fun onDone(utteranceId: String?) {
                val remaining = activeUtteranceCounter.decrementAndGet()
                if (remaining <= 0 || utteranceId == lastUtteranceId) {
                    if (!relayAudioPlayer.isSpeaking.value) {
                        _isSpeaking.value = false
                        activeUtteranceCounter.set(0)
                        if (isContinuousModeEnabled) {
                            scope.launch {
                                delay(400)
                                onSpeechCompletedListener?.invoke()
                            }
                        }
                    }
                }
            }

            override fun onError(utteranceId: String?) {
                activeUtteranceCounter.set(0)
                if (!relayAudioPlayer.isSpeaking.value) {
                    _isSpeaking.value = false
                }
            }
        })
    }

    @Synchronized
    private fun initSpeechRecognizer(forceRecreate: Boolean = false) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            Log.w(TAG, "Speech recognition is not available on this device")
            return
        }

        if (speechRecognizer != null && !forceRecreate) return

        try {
            speechRecognizer?.setRecognitionListener(null)
            speechRecognizer?.destroy()
        } catch (_: Exception) {}
        speechRecognizer = null

        speechRecognizer = try {
            SpeechRecognizer.createSpeechRecognizer(context)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create SpeechRecognizer", e)
            null
        }

        speechRecognizer?.setRecognitionListener(createRecognitionListener())
        isNativeListening = false
    }

    private fun createRecognitionListener() = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            isNativeListening = true
            _isListening.value = true
        }

        override fun onBeginningOfSpeech() {
            stopSpeaking()
            inactivityTimerJob?.cancel()
        }

        override fun onRmsChanged(rmsdB: Float) {
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            _normalizedRms.value = normalized
            if (normalized > 0.25f) {
                inactivityTimerJob?.cancel()
            }
        }

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            _normalizedRms.value = 0f
        }

        override fun onError(error: Int) {
            inactivityTimerJob?.cancel()
            _normalizedRms.value = 0f
            _isListening.value = false
            isNativeListening = false

            if (error == SpeechRecognizer.ERROR_CLIENT ||
                error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                error == SpeechRecognizer.ERROR_SERVER_DISCONNECTED) {
                initSpeechRecognizer(forceRecreate = true)
            }

            val textSoFar = _spokenText.value.trim()
            if (textSoFar.isNotBlank() && (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)) {
                triggerHapticFeedback()
                onSpeechFinishedListener?.invoke(textSoFar)
            }
        }

        override fun onResults(results: Bundle?) {
            inactivityTimerJob?.cancel()
            _normalizedRms.value = 0f
            _isListening.value = false
            isNativeListening = false

            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val recognizedText = matches?.firstOrNull()?.trim() ?: _spokenText.value.trim()
            if (recognizedText.isNotBlank()) {
                _spokenText.value = recognizedText
                triggerHapticFeedback()
                onSpeechFinishedListener?.invoke(recognizedText)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val partial = matches?.firstOrNull()?.trim() ?: ""
            if (partial.isNotBlank()) {
                _spokenText.value = partial
                inactivityTimerJob?.cancel()
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    fun startListening(inactivityTimeoutMillis: Long = 8000L) {
        stopSpeaking()
        _spokenText.value = ""
        _normalizedRms.value = 0f
        startNativeListening(inactivityTimeoutMillis)
    }

    private fun startNativeListening(inactivityTimeoutMillis: Long) {
        initSpeechRecognizer()
        if (speechRecognizer == null) {
            _isListening.value = false
            return
        }

        inactivityTimerJob?.cancel()
        inactivityTimerJob = scope.launch {
            delay(inactivityTimeoutMillis)
            if (_isListening.value && _spokenText.value.isBlank()) {
                stopListening()
            }
        }

        try {
            val targetLangTag = Locale.getDefault().toLanguageTag()

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, targetLangTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, targetLangTag)
                putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, targetLangTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 3000L)
            }
            speechRecognizer?.startListening(intent)
            isNativeListening = true
        } catch (e: Exception) {
            Log.e(TAG, "Error starting native speech recognizer", e)
            _isListening.value = false
            isNativeListening = false
            initSpeechRecognizer(forceRecreate = true)
        }
    }

    fun finishListeningSession() {
        inactivityTimerJob?.cancel()
        _isListening.value = false
        _normalizedRms.value = 0f

        if (isNativeListening) {
            try {
                speechRecognizer?.stopListening()
            } catch (_: Exception) {}
            isNativeListening = false
        }

        val fullText = _spokenText.value.trim()
        if (fullText.isNotBlank()) {
            triggerHapticFeedback()
            onSpeechFinishedListener?.invoke(fullText)
        }
    }

    fun stopListening() {
        inactivityTimerJob?.cancel()
        _isListening.value = false
        _normalizedRms.value = 0f

        if (isNativeListening) {
            try {
                speechRecognizer?.cancel()
            } catch (_: Exception) {}
            isNativeListening = false
        }
    }

    fun resetListeningState() {
        stopListening()
        _spokenText.value = ""
        _normalizedRms.value = 0f
    }

    fun playListeningStartTone() {
        try {
            toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 100)
        } catch (_: Exception) {}
    }

    fun playSuccessChime() {
        try {
            toneGenerator?.startTone(ToneGenerator.TONE_PROP_ACK, 180)
        } catch (_: Exception) {}
    }

    fun playErrorTone() {
        try {
            toneGenerator?.startTone(ToneGenerator.TONE_PROP_NACK, 220)
        } catch (_: Exception) {}
    }

    fun triggerSuccessFeedback() {
        playSuccessChime()
        triggerDoublePulseHaptic()
    }

    fun triggerErrorFeedback() {
        playErrorTone()
        triggerLongHaptic()
    }

    fun triggerDoublePulseHaptic() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                val timings = longArrayOf(0, 40, 60, 40)
                val amplitudes = intArrayOf(0, 180, 0, 220)
                vibrator?.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                triggerHapticFeedback()
            }
        } catch (_: Exception) {
            triggerHapticFeedback()
        }
    }

    fun triggerLongHaptic() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                vibrator?.vibrate(VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                triggerHapticFeedback()
            }
        } catch (_: Exception) {
            triggerHapticFeedback()
        }
    }

    private fun triggerHapticFeedback() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vibratorManager?.defaultVibrator?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(VibrationEffect.createOneShot(30, VibrationEffect.DEFAULT_AMPLITUDE))
                }
            }
        } catch (_: Exception) {}
    }

    fun destroy() {
        inactivityTimerJob?.cancel()
        relayAudioPlayer.release()
        try {
            speechRecognizer?.setRecognitionListener(null)
            speechRecognizer?.destroy()
        } catch (_: Exception) {}
        speechRecognizer = null
        isNativeListening = false
        tts?.stop()
        tts?.shutdown()
        try {
            toneGenerator?.release()
            toneGenerator = null
        } catch (_: Exception) {}
    }
}
