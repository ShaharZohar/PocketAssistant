package com.example.pocketassistant.voice

import android.content.Context
import android.content.Intent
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
import android.speech.tts.Voice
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

class VoiceManager(private val context: Context) : TextToSpeech.OnInitListener {

    private val prefs = context.getSharedPreferences("voice_prefs", Context.MODE_PRIVATE)

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var isTtsReady = false

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _spokenText = MutableStateFlow("")
    val spokenText: StateFlow<String> = _spokenText.asStateFlow()

    private val _normalizedRms = MutableStateFlow(0f)
    val normalizedRms: StateFlow<Float> = _normalizedRms.asStateFlow()

    var isContinuousModeEnabled = true

    // Voice custom persona & settings
    private val _availableVoices = MutableStateFlow<List<VoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<VoiceOption>> = _availableVoices.asStateFlow()

    private val _selectedVoiceName = MutableStateFlow(prefs.getString("selected_voice", "") ?: "")
    val selectedVoiceName: StateFlow<String> = _selectedVoiceName.asStateFlow()

    private val _speechRate = MutableStateFlow(prefs.getFloat("speech_rate", 1.08f))
    val speechRate: StateFlow<Float> = _speechRate.asStateFlow()

    private val _speechPitch = MutableStateFlow(prefs.getFloat("speech_pitch", 1.0f))
    val speechPitch: StateFlow<Float> = _speechPitch.asStateFlow()

    private val _useGoogleTts = MutableStateFlow(prefs.getBoolean("use_google_tts", true))
    val useGoogleTts: StateFlow<Boolean> = _useGoogleTts.asStateFlow()

    // Multi-chunk Continuous Speech Session (Never cuts user off mid-sentence)
    private var isSessionActive = false
    private var silenceTimerJob: Job? = null
    private val speechAccumulator = StringBuilder()
    private var interimSpeech = ""

    var onSpeechFinishedListener: ((String) -> Unit)? = null
    var onSpeechCompletedListener: (() -> Unit)? = null

    private val sentenceBuffer = StringBuilder()
    private val activeUtteranceCounter = AtomicInteger(0)
    private var lastUtteranceId: String? = null

    private val scope = CoroutineScope(Dispatchers.Main)

    init {
        initTtsEngine()
        initSpeechRecognizer()
    }

    private fun initTtsEngine() {
        val googleTtsPkg = "com.google.android.tts"
        val isGoogleAvailable = isPackageInstalled(googleTtsPkg)

        // Prioritize Google Speech Services for Neural / Human quality
        tts = if (_useGoogleTts.value && isGoogleAvailable) {
            TextToSpeech(context, this, googleTtsPkg)
        } else {
            TextToSpeech(context, this)
        }
    }

    private fun isPackageInstalled(pkgName: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(pkgName, 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.US
            isTtsReady = true
            loadAvailableVoices()
            applyVoiceSettings()
            setupTtsProgressListener()
        }
    }

    private fun loadAvailableVoices() {
        val allVoices = tts?.voices ?: emptySet()
        val englishVoices = allVoices.filter { voice ->
            voice.locale.language.equals("en", ignoreCase = true) &&
            !voice.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
        }

        val options = englishVoices.map { v ->
            val (displayName, gender) = mapVoiceDisplayName(v.name)
            val isNeural = v.quality >= Voice.QUALITY_HIGH || v.name.contains("network") || v.name.contains("neural")
            VoiceOption(
                name = v.name,
                displayName = displayName,
                genderHint = gender,
                isNeural = isNeural
            )
        }.distinctBy { it.name }
        .sortedWith(compareByDescending<VoiceOption> { it.isNeural }.thenBy { it.displayName })

        _availableVoices.value = options
    }

    private fun mapVoiceDisplayName(voiceName: String): Pair<String, String> {
        val lower = voiceName.lowercase()
        return when {
            lower.contains("sfg") -> Pair("Natural Warm Female (Neural)", "Female")
            lower.contains("tpd") -> Pair("Natural Conversational Male (Neural)", "Male")
            lower.contains("iom") -> Pair("Natural Expressive Female (Neural)", "Female")
            lower.contains("iob") -> Pair("Natural Studio Male (Neural)", "Male")
            lower.contains("iol") -> Pair("Natural Calm Female (Neural)", "Female")
            lower.contains("tpc") -> Pair("Natural Deep Male (Neural)", "Male")
            lower.contains("female") -> Pair("Natural Female", "Female")
            lower.contains("male") -> Pair("Natural Male", "Male")
            else -> {
                val clean = voiceName.replace("en-us-x-", "").replace("-local", "").replace("-network", "")
                Pair("Voice $clean", "Neutral")
            }
        }
    }

    fun applyVoiceSettings() {
        if (!isTtsReady) return
        val targetName = _selectedVoiceName.value
        val allVoices = tts?.voices ?: emptySet()

        if (targetName.isNotBlank()) {
            val matching = allVoices.find { it.name == targetName }
            if (matching != null) {
                tts?.voice = matching
            }
        } else {
            selectDefaultNeuralVoice(allVoices)
        }

        tts?.setSpeechRate(_speechRate.value)
        tts?.setPitch(_speechPitch.value)
    }

    private fun selectDefaultNeuralVoice(allVoices: Set<Voice>) {
        val englishVoices = allVoices.filter {
            it.locale.language.equals("en", ignoreCase = true) &&
            !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
        }

        val preferred = listOf("sfg", "tpd", "iom", "iob", "network")
        var chosen: Voice? = null
        for (pref in preferred) {
            chosen = englishVoices.find { it.name.contains(pref, ignoreCase = true) }
            if (chosen != null) break
        }

        if (chosen == null) {
            chosen = englishVoices.firstOrNull { it.quality >= Voice.QUALITY_HIGH }
                ?: englishVoices.firstOrNull()
        }

        if (chosen != null) {
            tts?.voice = chosen
            _selectedVoiceName.value = chosen.name
            prefs.edit().putString("selected_voice", chosen.name).apply()
        }
    }

    fun setVoice(voiceName: String) {
        _selectedVoiceName.value = voiceName
        prefs.edit().putString("selected_voice", voiceName).apply()
        applyVoiceSettings()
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

    fun previewVoice(sampleText: String = "Hello! I am your AI assistant. This is my natural voice.") {
        stopSpeaking()
        applyVoiceSettings()
        val cleaned = cleanTextForSpeech(sampleText)
        val id = "preview_${System.currentTimeMillis()}"
        tts?.speak(cleaned, TextToSpeech.QUEUE_FLUSH, null, id)
    }

    /**
     * Cleans markdown and technical symbols so speech sounds human, fluid, and non-robotic.
     */
    fun cleanTextForSpeech(raw: String): String {
        var text = raw
        text = text.replace(Regex("```[\\s\\S]*?```"), " Here is the code. ")
        text = text.replace(Regex("`([^`]+)`"), "$1")
        text = text.replace(Regex("^#{1,6}\\s*", RegexOption.MULTILINE), "")
        text = text.replace(Regex("\\*\\*([^*]+)\\*\\*"), "$1")
        text = text.replace(Regex("\\*([^*]+)\\*"), "$1")
        text = text.replace(Regex("https?://\\S+"), " web link ")
        text = text.replace(Regex("^[\\s]*[-*•]\\s*", RegexOption.MULTILINE), "")
        text = text.replace(Regex("\\[\\d+\\]"), "")
        text = text.replace(Regex("[\\p{So}\\p{Cn}]"), "")
        return text.replace(Regex("\\s+"), " ").trim()
    }

    private fun setupTtsProgressListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _isSpeaking.value = true
            }

            override fun onDone(utteranceId: String?) {
                val remaining = activeUtteranceCounter.decrementAndGet()
                if (remaining <= 0 || utteranceId == lastUtteranceId) {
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

            override fun onError(utteranceId: String?) {
                _isSpeaking.value = false
                activeUtteranceCounter.set(0)
            }
        })
    }

    private fun initSpeechRecognizer() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) return

        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    if (isSessionActive) {
                        _isListening.value = true
                    }
                }

                override fun onBeginningOfSpeech() {
                    stopSpeaking()
                    silenceTimerJob?.cancel()
                }

                override fun onRmsChanged(rmsdB: Float) {
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    _normalizedRms.value = normalized
                    if (normalized > 0.2f) {
                        resetSilenceTimer()
                    }
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    // Audio chunk ended - DO NOT cancel session!
                    // Keep listening active and allow continuous talk across pauses
                    _normalizedRms.value = 0f
                    resetSilenceTimer()
                }

                override fun onError(error: Int) {
                    _normalizedRms.value = 0f
                    if (isSessionActive) {
                        if (speechAccumulator.isNotEmpty()) {
                            resetSilenceTimer()
                        }
                        // Immediately re-launch the recognizer so pauses don't cut off user!
                        scope.launch {
                            delay(150)
                            if (isSessionActive && !_isSpeaking.value) {
                                launchRecognizerCycle()
                            }
                        }
                    } else {
                        _isListening.value = false
                    }
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val finalChunk = matches?.firstOrNull()?.trim() ?: ""
                    if (finalChunk.isNotBlank()) {
                        if (speechAccumulator.isNotEmpty()) {
                            speechAccumulator.append(" ")
                        }
                        speechAccumulator.append(finalChunk)
                        interimSpeech = ""
                        updateFullSpokenText()
                    }

                    resetSilenceTimer()

                    // Immediately restart recognizer loop while session is active
                    if (isSessionActive) {
                        scope.launch {
                            delay(100)
                            if (isSessionActive && !_isSpeaking.value) {
                                launchRecognizerCycle()
                            }
                        }
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val partial = matches?.firstOrNull()?.trim() ?: ""
                    if (partial.isNotBlank()) {
                        interimSpeech = partial
                        updateFullSpokenText()
                        resetSilenceTimer()
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
    }

    private fun updateFullSpokenText() {
        val full = if (interimSpeech.isNotBlank()) {
            if (speechAccumulator.isNotEmpty()) "${speechAccumulator} $interimSpeech" else interimSpeech
        } else {
            speechAccumulator.toString()
        }
        _spokenText.value = full.trim()
    }

    private fun resetSilenceTimer() {
        silenceTimerJob?.cancel()
        // Wait 3.5 seconds of sustained silence before auto-finalizing
        if (speechAccumulator.isNotBlank() || interimSpeech.isNotBlank()) {
            silenceTimerJob = scope.launch {
                delay(3500)
                if (isSessionActive) {
                    finishListeningSession()
                }
            }
        }
    }

    fun startListening() {
        stopSpeaking()
        isSessionActive = true
        speechAccumulator.clear()
        interimSpeech = ""
        _spokenText.value = ""
        _isListening.value = true
        silenceTimerJob?.cancel()
        triggerHapticFeedback()
        launchRecognizerCycle()
    }

    private fun launchRecognizerCycle() {
        if (!isSessionActive) return
        try {
            speechRecognizer?.cancel()
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
            speechRecognizer?.startListening(intent)
            _isListening.value = true
        } catch (_: Exception) {
            scope.launch {
                delay(300)
                if (isSessionActive) launchRecognizerCycle()
            }
        }
    }

    /**
     * Completes and finalizes the continuous speech session, submitting the accumulated text.
     */
    fun finishListeningSession() {
        silenceTimerJob?.cancel()
        isSessionActive = false
        _isListening.value = false
        _normalizedRms.value = 0f
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.cancel()
        } catch (_: Exception) {}

        val fullText = _spokenText.value.trim()
        if (fullText.isNotBlank()) {
            onSpeechFinishedListener?.invoke(fullText)
        }
    }

    /**
     * Cancels active recording without submitting.
     */
    fun stopListening() {
        silenceTimerJob?.cancel()
        isSessionActive = false
        _isListening.value = false
        _normalizedRms.value = 0f
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.cancel()
        } catch (_: Exception) {}
    }

    fun feedTokenToSpeech(token: String) {
        if (!isTtsReady) return
        sentenceBuffer.append(token)

        val text = sentenceBuffer.toString()
        val sentencePunctuation = listOf(".", "?", "!", "\n")
        val cutIndex = sentencePunctuation.map { text.indexOf(it) }.filter { it != -1 }.minOrNull()

        if (cutIndex != null) {
            val sentenceToSpeak = text.substring(0, cutIndex + 1).trim()
            sentenceBuffer.delete(0, cutIndex + 1)
            val cleaned = cleanTextForSpeech(sentenceToSpeak)
            if (cleaned.isNotBlank()) {
                val id = "utt_${System.currentTimeMillis()}_${activeUtteranceCounter.incrementAndGet()}"
                tts?.speak(cleaned, TextToSpeech.QUEUE_ADD, null, id)
            }
        }
    }

    fun flushRemainingSpeech() {
        if (!isTtsReady) return
        val remaining = sentenceBuffer.toString().trim()
        sentenceBuffer.clear()
        val id = "final_${System.currentTimeMillis()}"
        lastUtteranceId = id

        val cleaned = cleanTextForSpeech(remaining)
        if (cleaned.isNotBlank()) {
            activeUtteranceCounter.incrementAndGet()
            tts?.speak(cleaned, TextToSpeech.QUEUE_ADD, null, id)
        } else if (activeUtteranceCounter.get() == 0) {
            if (isContinuousModeEnabled) {
                scope.launch {
                    delay(300)
                    onSpeechCompletedListener?.invoke()
                }
            }
        }
    }

    fun stopSpeaking() {
        sentenceBuffer.clear()
        activeUtteranceCounter.set(0)
        lastUtteranceId = null
        tts?.stop()
        _isSpeaking.value = false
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
        silenceTimerJob?.cancel()
        speechRecognizer?.destroy()
        tts?.stop()
        tts?.shutdown()
    }
}
