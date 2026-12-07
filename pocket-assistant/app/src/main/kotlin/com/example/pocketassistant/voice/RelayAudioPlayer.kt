package com.example.pocketassistant.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * RelayAudioPlayer - Streams and plays neural TTS audio from the host Relay Server (:8765/api/tts).
 * Provides sequential, zero-gap playback of sentence chunks with instant cancellation support.
 */
class RelayAudioPlayer(
    private val context: Context,
    var relayHost: String = "10.0.2.2",
    var relayPort: Int = 8765,
    var authToken: String = ""
) {
    companion object {
        private const val TAG = "RelayAudioPlayer"
        private const val CONNECT_TIMEOUT_MS = 4000
        private const val READ_TIMEOUT_MS = 12000
    }

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private var mediaPlayer: MediaPlayer? = null
    private val playerMutex = Mutex()

    private data class QueueItem(
        val id: Long,
        val text: String,
        val voice: String?,
        val rate: Float,
        val onDone: (() -> Unit)?
    )

    private val queue = ConcurrentLinkedQueue<QueueItem>()
    private var workerJob: Job? = null
    private var currentPlayingJob: Job? = null

    var onPlaybackStartedListener: (() -> Unit)? = null
    var onPlaybackFinishedListener: (() -> Unit)? = null
    var onPlaybackErrorListener: ((text: String, error: Throwable) -> Unit)? = null

    init {
        initMediaPlayer()
    }

    private fun initMediaPlayer() {
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {}

        mediaPlayer = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                    .build()
            )
        }
    }

    /**
     * Enqueues a sentence for playback.
     */
    fun enqueue(
        text: String,
        voice: String? = null,
        rate: Float = 1.0f,
        onDone: (() -> Unit)? = null
    ) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            onDone?.invoke()
            return
        }

        val item = QueueItem(
            id = System.nanoTime(),
            text = trimmed,
            voice = voice,
            rate = rate,
            onDone = onDone
        )
        queue.add(item)
        ensureWorkerRunning()
    }

    @Synchronized
    private fun ensureWorkerRunning() {
        if (workerJob?.isActive == true) return

        workerJob = scope.launch {
            _isSpeaking.value = true
            onPlaybackStartedListener?.invoke()

            while (isActive && queue.isNotEmpty()) {
                val item = queue.poll() ?: break
                playSingleItem(item)
            }

            _isSpeaking.value = false
            onPlaybackFinishedListener?.invoke()
        }
    }

    private suspend fun playSingleItem(item: QueueItem) {
        val tempFile = File(context.cacheDir, "tts_${item.id}.mp3")
        var downloadSuccess = false

        try {
            downloadSuccess = withContext(Dispatchers.IO) {
                downloadAudio(item.text, item.voice, item.rate, tempFile)
            }

            if (!downloadSuccess || !tempFile.exists() || tempFile.length() == 0L) {
                throw IllegalStateException("Failed to download TTS audio from relay server ($relayHost:$relayPort)")
            }

            // Play via MediaPlayer
            currentPlayingJob = currentCoroutineContext().job
            playerMutex.withLock {
                playAudioFile(tempFile)
            }
            item.onDone?.invoke()

        } catch (e: CancellationException) {
            Log.d(TAG, "Playback cancelled for item: ${item.id}")
            throw e
        } catch (e: Throwable) {
            Log.w(TAG, "Error playing neural TTS item, reporting fallback error: ${e.message}")
            onPlaybackErrorListener?.invoke(item.text, e)
            item.onDone?.invoke()
        } finally {
            if (tempFile.exists()) {
                try { tempFile.delete() } catch (_: Exception) {}
            }
        }
    }

    private fun downloadAudio(text: String, voice: String?, rate: Float, outputFile: File): Boolean {
        var connection: HttpURLConnection? = null
        return try {
            val encodedText = URLEncoder.encode(text, "UTF-8")
            val diff = ((rate - 1.0f) * 100).toInt()
            val ratePercent = if (diff >= 0) "+$diff%" else "$diff%"
            val voiceParam = if (!voice.isNullOrBlank() && voice != "auto" && voice.endsWith("Neural")) "&voice=${URLEncoder.encode(voice, "UTF-8")}" else ""
            val urlStr = "http://$relayHost:$relayPort/api/tts?text=$encodedText$voiceParam&rate=$ratePercent"

            val url = URL(urlStr)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doInput = true
                setRequestProperty("User-Agent", "PocketAssistant-Android/1.0")
                val token = authToken.trim()
                if (token.isNotEmpty()) {
                    setRequestProperty("Authorization", "Bearer $token")
                }
            }

            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_OK) {
                connection.inputStream.use { input ->
                    FileOutputStream(outputFile).use { output ->
                        input.copyTo(output)
                    }
                }
                true
            } else {
                Log.w(TAG, "TTS endpoint returned HTTP $code for host $relayHost:$relayPort")
                false
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to connect to TTS server at $relayHost:$relayPort - ${e.message}")
            false
        } finally {
            try { connection?.disconnect() } catch (_: Exception) {}
        }
    }

    private suspend fun playAudioFile(file: File) = suspendCancellableCoroutine<Unit> { continuation ->
        try {
            val player = mediaPlayer ?: run {
                initMediaPlayer()
                mediaPlayer!!
            }

            player.reset()
            player.setDataSource(file.absolutePath)
            player.prepare()

            player.setOnCompletionListener {
                if (continuation.isActive) {
                    continuation.resume(Unit) {}
                }
            }

            player.setOnErrorListener { _, what, extra ->
                Log.w(TAG, "MediaPlayer error: what=$what, extra=$extra")
                if (continuation.isActive) {
                    continuation.resume(Unit) {}
                }
                true
            }

            continuation.invokeOnCancellation {
                try {
                    if (player.isPlaying) {
                        player.stop()
                    }
                    player.reset()
                } catch (_: Exception) {}
            }

            player.start()

        } catch (e: Exception) {
            Log.e(TAG, "Failed to start MediaPlayer", e)
            if (continuation.isActive) {
                continuation.resume(Unit) {}
            }
        }
    }

    /**
     * Instantly stops all current speech, aborts pending queue, and silences playback.
     */
    fun stop() {
        queue.clear()
        workerJob?.cancel()
        workerJob = null

        scope.launch {
            playerMutex.withLock {
                try {
                    mediaPlayer?.let { player ->
                        if (player.isPlaying) {
                            player.stop()
                        }
                        player.reset()
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Error stopping MediaPlayer, re-initializing", e)
                    initMediaPlayer()
                }
            }
            _isSpeaking.value = false
        }
    }

    fun release() {
        stop()
        scope.cancel()
        try {
            mediaPlayer?.release()
            mediaPlayer = null
        } catch (_: Exception) {}
    }
}
