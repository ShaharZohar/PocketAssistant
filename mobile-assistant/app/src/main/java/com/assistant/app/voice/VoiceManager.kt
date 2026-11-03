package com.assistant.app.voice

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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

class VoiceManager(private val context: Context) : TextToSpeech.OnInitListener {

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var isTtsReady = false

    // State flows for UI and reactive loops
    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _spokenText = MutableStateFlow("")
    val spokenText: StateFlow<String> = _spokenText.asStateFlow()

    // Normalized RMS audio level (0.0 to 1.0) for live waveform visualization
    private val _normalizedRms = MutableStateFlow(0f)
    val normalizedRms: StateFlow<Float> = _normalizedRms.asStateFlow()

    // Continuous hands-free conversation mode
    var isContinuousModeEnabled = true

    // Sentence buffering for ultra-fast streaming speech
    private val sentenceBuffer = StringBuilder()
    private val activeUtteranceCounter = AtomicInteger(0)
    private var lastUtteranceId: String? = null

    // Callback when assistant finishes speaking everything
    var onSpeechCompletedListener: (() -> Unit)? = null

    private val scope = CoroutineScope(Dispatchers.Main)

    init {
        tts = TextToSpeech(context, this)
        initSpeechRecognizer()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.US
            isTtsReady = true
            setupTtsProgressListener()
        }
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

                    // If continuous mode is enabled, trigger turn-taking callback
                    if (isContinuousModeEnabled) {
                        scope.launch {
                            delay(400) // Brief delay to avoid mic picking up speaker decay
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
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _isListening.value = true
                        triggerHapticFeedback()
                    }

                    override fun onBeginningOfSpeech() {
                        _isListening.value = true
                        // BARGE-IN: If user speaks, immediately silence assistant TTS
                        stopSpeaking()
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        // Normalize -2dB..10dB to 0.0..1.0
                        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                        _normalizedRms.value = normalized
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        _isListening.value = false
                        _normalizedRms.value = 0f
                        triggerHapticFeedback()
                    }

                    override fun onError(error: Int) {
                        _isListening.value = false
                        _normalizedRms.value = 0f
                    }

                    override fun onResults(results: Bundle?) {
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        if (!matches.isNullOrEmpty()) {
                            _spokenText.value = matches[0]
                        }
                        _isListening.value = false
                        _normalizedRms.value = 0f
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        if (!matches.isNullOrEmpty()) {
                            _spokenText.value = matches[0]
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }
        }
    }

    /**
     * Starts listening with tuned silence detection parameters.
     */
    fun startListening() {
        // BARGE-IN: If assistant is speaking when user initiates listening, cut off TTS immediately
        stopSpeaking()

        _spokenText.value = ""
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            // Tuned silence detection: 1.5s silence considered complete speech
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1000L)
        }
        speechRecognizer?.startListening(intent)
        _isListening.value = true
    }

    fun stopListening() {
        speechRecognizer?.stopListening()
        _isListening.value = false
        _normalizedRms.value = 0f
    }

    /**
     * Streaming sentence chunker: speaks as sentences complete while tokens stream from Ollama.
     */
    fun feedTokenToSpeech(token: String) {
        if (!isTtsReady) return
        sentenceBuffer.append(token)

        val text = sentenceBuffer.toString()
        val sentencePunctuation = listOf(".", "?", "!", "\n")
        val cutIndex = sentencePunctuation.map { text.indexOf(it) }.filter { it != -1 }.minOrNull()

        if (cutIndex != null) {
            val sentenceToSpeak = text.substring(0, cutIndex + 1).trim()
            sentenceBuffer.delete(0, cutIndex + 1)
            if (sentenceToSpeak.isNotBlank()) {
                val id = "utt_${System.currentTimeMillis()}_${activeUtteranceCounter.incrementAndGet()}"
                tts?.speak(sentenceToSpeak, TextToSpeech.QUEUE_ADD, null, id)
            }
        }
    }

    /**
     * Flushes any remaining words at the end of the stream and marks the final utterance.
     */
    fun flushRemainingSpeech() {
        if (!isTtsReady) return
        val remaining = sentenceBuffer.toString().trim()
        sentenceBuffer.clear()
        val id = "final_${System.currentTimeMillis()}"
        lastUtteranceId = id

        if (remaining.isNotBlank()) {
            activeUtteranceCounter.incrementAndGet()
            tts?.speak(remaining, TextToSpeech.QUEUE_ADD, null, id)
        } else if (activeUtteranceCounter.get() == 0) {
            // No speech was queued at all; notify completion
            if (isContinuousModeEnabled) {
                scope.launch {
                    delay(300)
                    onSpeechCompletedListener?.invoke()
                }
            }
        }
    }

    /**
     * Instantly stops any ongoing TTS audio and clears queued sentences.
     */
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
        speechRecognizer?.destroy()
        tts?.stop()
        tts?.shutdown()
    }
}
