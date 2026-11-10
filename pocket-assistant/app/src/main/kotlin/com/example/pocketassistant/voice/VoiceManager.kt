package com.example.pocketassistant.voice

import android.content.ComponentName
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
import android.speech.tts.Voice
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

class VoiceManager(private val context: Context) : TextToSpeech.OnInitListener {

    companion object {
        private const val TAG = "VoiceManager"
        const val STT_AUTO = "auto"
        const val STT_IVRIT_ONNX = "ivrit_onnx"
        const val VOICE_AUTO = "auto"

        const val STT_LANG_HEBREW = "he"
        const val STT_LANG_ENGLISH = "en"
        const val STT_LANG_AUTO = "auto"
    }

    private val prefs = context.getSharedPreferences("voice_prefs", Context.MODE_PRIVATE)

    val sherpaRecognizer = SherpaHebrewRecognizer(context)

    private var speechRecognizer: SpeechRecognizer? = null
    private var isNativeListening = false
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

    private val _isContinuousMode = MutableStateFlow(true)
    val isContinuousMode: StateFlow<Boolean> = _isContinuousMode.asStateFlow()
    var isContinuousModeEnabled: Boolean
        get() = _isContinuousMode.value
        set(value) { _isContinuousMode.value = value }

    // STT Language: Hebrew ("he", default), English ("en"), or Auto ("auto")
    private val _sttLanguage = MutableStateFlow(prefs.getString("stt_lang", STT_LANG_HEBREW) ?: STT_LANG_HEBREW)
    val sttLanguage: StateFlow<String> = _sttLanguage.asStateFlow()

    // STT Engine choice: "auto" (Native) vs "ivrit_onnx" (Sherpa-ONNX on-device)
    private val _sttEngine = MutableStateFlow(prefs.getString("stt_engine", STT_AUTO) ?: STT_AUTO)
    val sttEngine: StateFlow<String> = _sttEngine.asStateFlow()

    // Voice custom persona & settings
    private val _availableVoices = MutableStateFlow<List<VoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<VoiceOption>> = _availableVoices.asStateFlow()

    private val _selectedVoiceName = MutableStateFlow(prefs.getString("selected_voice", VOICE_AUTO) ?: VOICE_AUTO)
    val selectedVoiceName: StateFlow<String> = _selectedVoiceName.asStateFlow()

    private val _speechRate = MutableStateFlow(prefs.getFloat("speech_rate", 1.05f))
    val speechRate: StateFlow<Float> = _speechRate.asStateFlow()

    private val _speechPitch = MutableStateFlow(prefs.getFloat("speech_pitch", 1.0f))
    val speechPitch: StateFlow<Float> = _speechPitch.asStateFlow()

    private val _useGoogleTts = MutableStateFlow(prefs.getBoolean("use_google_tts", true))
    val useGoogleTts: StateFlow<Boolean> = _useGoogleTts.asStateFlow()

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
        initTtsEngine()
        initSpeechRecognizer()
        setupSherpaListeners()
    }

    private fun setupSherpaListeners() {
        sherpaRecognizer.onSpeechFinishedListener = { text ->
            if (_sttEngine.value == STT_IVRIT_ONNX) {
                _isListening.value = false
                sherpaRecognizer.stopListening()
                _spokenText.value = text
                triggerHapticFeedback()
                onSpeechFinishedListener?.invoke(text)
            }
        }

        // Bridge Sherpa state flows to VoiceManager state flows when in ivrit_onnx mode
        scope.launch {
            sherpaRecognizer.isRecording.collect { recording ->
                if (_sttEngine.value == STT_IVRIT_ONNX) {
                    _isListening.value = recording
                }
            }
        }
        scope.launch {
            sherpaRecognizer.spokenText.collect { text ->
                if (_sttEngine.value == STT_IVRIT_ONNX && text.isNotBlank()) {
                    _spokenText.value = text
                }
            }
        }
        scope.launch {
            sherpaRecognizer.normalizedRms.collect { rms ->
                if (_sttEngine.value == STT_IVRIT_ONNX) {
                    _normalizedRms.value = rms
                }
            }
        }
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

    fun setSttEngine(engine: String) {
        _sttEngine.value = engine
        prefs.edit().putString("stt_engine", engine).apply()
    }

    fun setSttLanguage(lang: String) {
        _sttLanguage.value = lang
        prefs.edit().putString("stt_lang", lang).apply()
    }

    /**
     * Loads, categorizes, and strictly deduplicates voices.
     * Combines high-fidelity Hebrew (עברית) and English personas.
     */
    private fun loadAvailableVoices() {
        val allVoices = tts?.voices ?: emptySet()
        val installedVoices = allVoices.filter { voice ->
            val lang = voice.locale.language.lowercase()
            (lang == "en" || lang == "he" || lang == "iw") &&
            !voice.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
        }

        val mapped = installedVoices.map { v ->
            val (displayName, gender) = mapVoiceDisplayName(v)
            val isNeural = v.quality >= Voice.QUALITY_HIGH || v.name.contains("network") || v.name.contains("neural")
            VoiceOption(
                name = v.name,
                displayName = displayName,
                genderHint = gender,
                isNeural = isNeural
            )
        }

        // Deduplicate strictly by displayName and select the best neural option per persona
        val distinctPersonas = mapped
            .groupBy { it.displayName }
            .map { (_, group) ->
                group.maxWithOrNull(
                    compareBy<VoiceOption> { it.isNeural }
                        .thenBy { it.name.contains("network") }
                ) ?: group.first()
            }
            .sortedWith(
                compareBy<VoiceOption> {
                    when {
                        it.displayName.startsWith("🇮🇱") -> 0
                        it.displayName.startsWith("🇺🇸") -> 1
                        else -> 2
                    }
                }.thenByDescending { it.isNeural }
                 .thenBy { it.displayName }
            )

        // Include the bilingual auto-detect persona at top
        val autoOption = VoiceOption(
            name = VOICE_AUTO,
            displayName = "✨ Auto-Detect Language (Bilingual AI)",
            genderHint = "Auto",
            isNeural = true
        )

        _availableVoices.value = listOf(autoOption) + distinctPersonas
    }

    private fun mapVoiceDisplayName(voice: Voice): Pair<String, String> {
        val lang = voice.locale.language.lowercase()
        val lower = voice.name.lowercase()

        if (lang == "he" || lang == "iw") {
            return when {
                lower.contains("male") || lower.contains("tpd") || lower.contains("iob") || lower.contains("heb-m") ->
                    Pair("🇮🇱 עברית - קול גברי טבעי (Natural Male)", "Male")
                else ->
                    Pair("🇮🇱 עברית - קול נשי טבעי (Natural Female)", "Female")
            }
        }

        return when {
            lower.contains("sfg") -> Pair("🇺🇸 English - Warm Natural Female", "Female")
            lower.contains("tpd") -> Pair("🇺🇸 English - Conversational Male", "Male")
            lower.contains("iom") -> Pair("🇺🇸 English - Expressive Female", "Female")
            lower.contains("iob") -> Pair("🇺🇸 English - Studio Deep Male", "Male")
            lower.contains("iol") -> Pair("🇺🇸 English - Calm Natural Female", "Female")
            lower.contains("tpc") -> Pair("🇺🇸 English - Deep Natural Male", "Male")
            lower.contains("female") -> Pair("🇺🇸 English - Natural Female", "Female")
            lower.contains("male") -> Pair("🇺🇸 English - Natural Male", "Male")
            else -> {
                val clean = voice.name.replace("en-us-x-", "").replace("he-il-x-", "").replace("-local", "").replace("-network", "")
                val flag = if (lang == "he" || lang == "iw") "🇮🇱 " else "🇺🇸 "
                Pair("$flag Voice $clean", "Neutral")
            }
        }
    }

    fun applyVoiceSettings() {
        if (!isTtsReady) return
        val targetName = _selectedVoiceName.value
        val allVoices = tts?.voices ?: emptySet()

        if (targetName.isNotBlank() && targetName != VOICE_AUTO) {
            val matching = allVoices.find { it.name == targetName }
            if (matching != null) {
                tts?.voice = matching
                tts?.language = matching.locale
            }
        } else {
            selectDefaultNeuralVoice(allVoices)
        }

        tts?.setSpeechRate(_speechRate.value)
        tts?.setPitch(_speechPitch.value)
    }

    private fun selectDefaultNeuralVoice(allVoices: Set<Voice>) {
        val defaultLocale = Locale.getDefault()
        val isDefaultHebrew = defaultLocale.language.equals("he", ignoreCase = true) || defaultLocale.language.equals("iw", ignoreCase = true)

        val candidateVoices = allVoices.filter {
            val lang = it.locale.language.lowercase()
            val matchesLang = if (isDefaultHebrew) (lang == "he" || lang == "iw") else lang == "en"
            matchesLang && !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
        }

        val preferred = listOf("sfg", "tpd", "iom", "network", "he-il")
        var chosen: Voice? = null
        for (pref in preferred) {
            chosen = candidateVoices.find { it.name.contains(pref, ignoreCase = true) }
            if (chosen != null) break
        }

        if (chosen == null) {
            chosen = candidateVoices.firstOrNull { it.quality >= Voice.QUALITY_HIGH }
                ?: candidateVoices.firstOrNull()
                ?: allVoices.firstOrNull { !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) }
        }

        if (chosen != null) {
            tts?.voice = chosen
            tts?.language = chosen.locale
        }
    }

    /**
     * Ensures the TTS engine is configured for the language of the upcoming text.
     * When speaking Hebrew text, it dynamically switches to a Hebrew neural voice.
     * When speaking English text, it restores the preferred English voice.
     */
    private fun adjustVoiceForText(text: String) {
        val isHebrew = HebrewDiacritizerService.containsHebrew(text)
        val allVoices = tts?.voices ?: emptySet()
        val currentLang = tts?.voice?.locale?.language?.lowercase() ?: ""
        val currentIsHebrew = currentLang == "he" || currentLang == "iw"

        if (isHebrew && !currentIsHebrew) {
            val hebrewVoice = allVoices.find {
                (it.locale.language.lowercase() == "he" || it.locale.language.lowercase() == "iw") &&
                !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
            }
            if (hebrewVoice != null) {
                tts?.voice = hebrewVoice
                tts?.language = hebrewVoice.locale
            } else {
                tts?.language = Locale("he", "IL")
            }
        } else if (!isHebrew && currentIsHebrew) {
            val targetName = _selectedVoiceName.value
            val userVoice = if (targetName != VOICE_AUTO && targetName.isNotBlank()) {
                allVoices.find { it.name == targetName }
            } else null

            val englishVoice = userVoice ?: allVoices.find {
                it.locale.language.lowercase() == "en" &&
                (it.name.contains("sfg") || it.name.contains("tpd") || it.name.contains("network")) &&
                !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
            } ?: allVoices.find { it.locale.language.lowercase() == "en" }

            if (englishVoice != null) {
                tts?.voice = englishVoice
                tts?.language = englishVoice.locale
            } else {
                tts?.language = Locale.US
            }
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

    fun previewVoice(sampleText: String? = null) {
        stopSpeaking()
        applyVoiceSettings()

        val textToSpeak = sampleText ?: run {
            val isHebrewPersona = _selectedVoiceName.value.contains("he-il", ignoreCase = true) ||
                                  _selectedVoiceName.value.contains("iw", ignoreCase = true) ||
                                  _selectedVoiceName.value == VOICE_AUTO
            if (isHebrewPersona) {
                "שלום! אני העוזר האישי שלך. איך אני יכול לעזור לך היום?"
            } else {
                "Hello! I am your AI assistant. This is my natural voice."
            }
        }

        Log.i(TAG, "previewVoice triggered with text: '$textToSpeak'")

        scope.launch {
            val cleaned = cleanTextForSpeech(textToSpeak)
            val vocalized = if (HebrewDiacritizerService.containsHebrew(cleaned)) {
                HebrewDiacritizerService.vocalizeWithNikud(cleaned)
            } else {
                cleaned
            }
            adjustVoiceForText(vocalized)
            val id = "preview_${System.currentTimeMillis()}"
            val res = tts?.speak(vocalized, TextToSpeech.QUEUE_FLUSH, null, id)
            Log.i(TAG, "previewVoice speak called with: '$vocalized', result code: $res")
        }
    }

    /**
     * Cleans markdown, emojis, and technical symbols so speech sounds human, fluid, and non-robotic.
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
        // Remove emoji and unassigned unicode symbols that cause robotic pauses
        text = text.replace(Regex("[\\p{So}\\p{Sk}\\p{Cn}]"), "")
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

    @Synchronized
    private fun initSpeechRecognizer(forceRecreate: Boolean = false) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            Log.w(TAG, "Speech recognition is not available on this device")
            return
        }

        if (speechRecognizer != null && !forceRecreate) {
            return
        }

        try {
            speechRecognizer?.setRecognitionListener(null)
            speechRecognizer?.destroy()
        } catch (e: Exception) {
            Log.w(TAG, "Error cleaning up old speech recognizer", e)
        }
        speechRecognizer = null

        speechRecognizer = try {
            SpeechRecognizer.createSpeechRecognizer(context)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create SpeechRecognizer", e)
            null
        }

        speechRecognizer?.setRecognitionListener(createRecognitionListener())
        isNativeListening = false
        Log.i(TAG, "SpeechRecognizer initialized successfully")
    }

    private fun createRecognitionListener() = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            Log.i(TAG, "SpeechRecognizer onReadyForSpeech")
            isNativeListening = true
            _isListening.value = true
        }

        override fun onBeginningOfSpeech() {
            Log.i(TAG, "SpeechRecognizer onBeginningOfSpeech")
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
            Log.i(TAG, "SpeechRecognizer onEndOfSpeech")
            _normalizedRms.value = 0f
        }

        override fun onError(error: Int) {
            Log.w(TAG, "SpeechRecognizer onError: code=$error")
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
            Log.i(TAG, "SpeechRecognizer onResults: '$recognizedText'")
            if (recognizedText.isNotBlank()) {
                _spokenText.value = recognizedText
                triggerHapticFeedback()
                onSpeechFinishedListener?.invoke(recognizedText)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            inactivityTimerJob?.cancel()
            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val partial = matches?.firstOrNull()?.trim() ?: ""
            if (partial.isNotBlank()) {
                Log.d(TAG, "SpeechRecognizer partial: '$partial'")
                _spokenText.value = partial
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    /**
     * Starts listening with an inactivity timeout.
     * Automatically handles bilingual Hebrew + English detection via Native SpeechRecognizer
     * or on-device ivrit.ai streaming via Sherpa-ONNX.
     */
    fun startListening(inactivityTimeoutMillis: Long = 8000L) {
        Log.i(TAG, "startListening called: sttEngine=${_sttEngine.value}, timeout=$inactivityTimeoutMillis")
        stopSpeaking()
        _spokenText.value = ""
        _isListening.value = true
        inactivityTimerJob?.cancel()

        if (inactivityTimeoutMillis > 0) {
            inactivityTimerJob = scope.launch {
                delay(inactivityTimeoutMillis)
                if (_isListening.value && _spokenText.value.isBlank()) {
                    Log.i(TAG, "Inactivity timeout reached, stopping listening.")
                    stopListening()
                }
            }
        }

        triggerHapticFeedback()
        playListeningStartTone()

        // 1. Try On-Device ivrit.ai via Sherpa-ONNX if selected and ready
        if (_sttEngine.value == STT_IVRIT_ONNX && sherpaRecognizer.isModelReady()) {
            try {
                val started = sherpaRecognizer.startListening()
                if (started) {
                    Log.i(TAG, "Sherpa-ONNX listening started successfully")
                    return
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Sherpa-ONNX start failed with error", t)
            }
            Log.w(TAG, "Sherpa-ONNX start failed, falling back to Native SpeechRecognizer")
        }

        // 2. Native SpeechRecognizer configured for high-accuracy Hebrew & English
        try {
            if (speechRecognizer == null) {
                initSpeechRecognizer(forceRecreate = true)
            }

            if (isNativeListening) {
                try {
                    speechRecognizer?.cancel()
                } catch (_: Exception) {}
                isNativeListening = false
            }

            val targetLangTag = when (_sttLanguage.value) {
                STT_LANG_ENGLISH -> "en-US"
                else -> "he-IL" // Default to Hebrew primary for accurate transcription
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)

                // Explicit primary language & preference (critical on English-locale devices)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, targetLangTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, targetLangTag)

                when (_sttLanguage.value) {
                    STT_LANG_AUTO -> {
                        putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", arrayOf("he-IL", "iw-IL", "en-US"))
                        putExtra("android.speech.extra.ENABLE_LANGUAGE_DETECTION", true)
                        putExtra("android.speech.extra.ENABLE_LANGUAGE_SWITCH", true)
                        putExtra("android.speech.extra.LANGUAGE_SWITCH_ALLOWED_LANGUAGES", arrayOf("he-IL", "en-US"))
                    }
                    STT_LANG_HEBREW -> {
                        putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", arrayOf("he-IL", "iw-IL"))
                    }
                    STT_LANG_ENGLISH -> {
                        putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", arrayOf("en-US", "en-GB"))
                    }
                }

                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 3000L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 3000L)
            }
            speechRecognizer?.startListening(intent)
            isNativeListening = true
            Log.i(TAG, "Native SpeechRecognizer started with lang: $targetLangTag (mode=${_sttLanguage.value})")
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

        if (_sttEngine.value == STT_IVRIT_ONNX) {
            sherpaRecognizer.stopListening()
        } else if (isNativeListening) {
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

        sherpaRecognizer.stopListening()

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
                scope.launch {
                    val vocalized = if (HebrewDiacritizerService.containsHebrew(cleaned)) {
                        HebrewDiacritizerService.vocalizeWithNikud(cleaned)
                    } else {
                        cleaned
                    }
                    adjustVoiceForText(vocalized)
                    val id = "utt_${System.currentTimeMillis()}_${activeUtteranceCounter.incrementAndGet()}"
                    tts?.speak(vocalized, TextToSpeech.QUEUE_ADD, null, id)
                }
            }
        }
    }

    fun flushRemainingSpeech() {
        if (!isTtsReady) return
        val remaining = sentenceBuffer.toString().trim()
        sentenceBuffer.clear()

        val cleaned = cleanTextForSpeech(remaining)
        if (cleaned.isNotBlank()) {
            scope.launch {
                val vocalized = if (HebrewDiacritizerService.containsHebrew(cleaned)) {
                    HebrewDiacritizerService.vocalizeWithNikud(cleaned)
                } else {
                    cleaned
                }
                adjustVoiceForText(vocalized)
                val id = "final_${System.currentTimeMillis()}"
                lastUtteranceId = id
                activeUtteranceCounter.incrementAndGet()
                tts?.speak(vocalized, TextToSpeech.QUEUE_ADD, null, id)
            }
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
        sherpaRecognizer.destroy()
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
