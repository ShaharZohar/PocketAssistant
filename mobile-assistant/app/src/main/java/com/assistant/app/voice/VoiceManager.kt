package com.assistant.app.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

class VoiceManager(private val context: Context) : TextToSpeech.OnInitListener {

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var isTtsReady = false

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening

    private val _spokenText = MutableStateFlow("")
    val spokenText: StateFlow<String> = _spokenText

    // Buffer for streaming tokens into sentence-level TTS speech
    private val sentenceBuffer = StringBuilder()

    init {
        tts = TextToSpeech(context, this)
        initSpeechRecognizer()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.US
            isTtsReady = true
        }
    }

    private fun initSpeechRecognizer() {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {}
                    override fun onBeginningOfSpeech() {
                        _isListening.value = true
                    }
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {
                        _isListening.value = false
                    }
                    override fun onError(error: Int) {
                        _isListening.value = false
                    }
                    override fun onResults(results: Bundle?) {
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        if (!matches.isNullOrEmpty()) {
                            _spokenText.value = matches[0]
                        }
                        _isListening.value = false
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

    fun startListening() {
        _spokenText.value = ""
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        speechRecognizer?.startListening(intent)
        _isListening.value = true
    }

    fun stopListening() {
        speechRecognizer?.stopListening()
        _isListening.value = false
    }

    /**
     * Feeds streaming token chunks from Ollama into the TTS speech queue.
     * When sentence punctuation is hit, speaks the sentence immediately.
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
                tts?.speak(sentenceToSpeak, TextToSpeech.QUEUE_ADD, null, System.currentTimeMillis().toString())
            }
        }
    }

    fun flushRemainingSpeech() {
        if (!isTtsReady) return
        val remaining = sentenceBuffer.toString().trim()
        sentenceBuffer.clear()
        if (remaining.isNotBlank()) {
            tts?.speak(remaining, TextToSpeech.QUEUE_ADD, null, System.currentTimeMillis().toString())
        }
    }

    fun stopSpeaking() {
        sentenceBuffer.clear()
        tts?.stop()
    }

    fun destroy() {
        speechRecognizer?.destroy()
        tts?.stop()
        tts?.shutdown()
    }
}
