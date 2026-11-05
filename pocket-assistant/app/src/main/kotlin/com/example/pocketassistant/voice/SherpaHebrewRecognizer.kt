package com.example.pocketassistant.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import com.k2fsa.sherpa.onnx.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * On-Device Hebrew Speech Recognition using ivrit.ai streaming Zipformer (INT8)
 * powered by Sherpa-ONNX. Runs 100% offline on the phone's CPU with zero cloud latency.
 */
class SherpaHebrewRecognizer(private val context: Context) {

    companion object {
        private const val TAG = "SherpaHebrew"
        private const val SAMPLE_RATE = 16000
        private const val HF_BASE = "https://huggingface.co/ivrit-ai/zipformer2-66m-streaming-he/resolve/main/sherpa-onnx"

        private val REQUIRED_FILES = listOf(
            "tokens.txt",
            "encoder.int8.onnx",
            "decoder.int8.onnx",
            "joiner.int8.onnx"
        )
    }

    private val modelDir: File by lazy {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        File(base, "models/ivrit_zipformer").apply { mkdirs() }
    }

    private var recognizer: OnlineRecognizer? = null
    private var stream: OnlineStream? = null
    private var audioRecord: AudioRecord? = null
    private var recordingJob: Job? = null

    private val scope = CoroutineScope(Dispatchers.Default)

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _spokenText = MutableStateFlow("")
    val spokenText: StateFlow<String> = _spokenText.asStateFlow()

    private val _normalizedRms = MutableStateFlow(0f)
    val normalizedRms: StateFlow<Float> = _normalizedRms.asStateFlow()

    private val _downloadProgress = MutableStateFlow<Float?>(null)
    val downloadProgress: StateFlow<Float?> = _downloadProgress.asStateFlow()

    var onSpeechFinishedListener: ((String) -> Unit)? = null

    fun isModelReady(): Boolean {
        return REQUIRED_FILES.all { filename ->
            val file = File(modelDir, filename)
            file.exists() && file.length() > 0
        }
    }

    suspend fun downloadModel(onProgress: ((Float) -> Unit)? = null): Boolean = withContext(Dispatchers.IO) {
        if (isModelReady()) {
            _downloadProgress.value = 1f
            onProgress?.invoke(1f)
            return@withContext true
        }

        try {
            _downloadProgress.value = 0.01f
            val totalBytesEstimated = 73_000_000L // ~70MB total
            var totalBytesDownloaded = 0L

            for (filename in REQUIRED_FILES) {
                val targetFile = File(modelDir, filename)
                val tempFile = File(modelDir, "$filename.download")
                if (targetFile.exists() && targetFile.length() > 0) {
                    totalBytesDownloaded += targetFile.length()
                    continue
                }

                val downloadUrl = "$HF_BASE/$filename"
                var connection = URL(downloadUrl).openConnection() as HttpURLConnection
                connection.instanceFollowRedirects = true
                connection.connectTimeout = 15000
                connection.readTimeout = 30000

                var redirectCount = 0
                while ((connection.responseCode in 300..399) && redirectCount < 5) {
                    val location = connection.getHeaderField("Location") ?: break
                    connection.disconnect()
                    connection = URL(location).openConnection() as HttpURLConnection
                    connection.connectTimeout = 15000
                    connection.readTimeout = 30000
                    redirectCount++
                }

                if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                    Log.e(TAG, "Failed to download $filename: HTTP ${connection.responseCode}")
                    connection.disconnect()
                    _downloadProgress.value = null
                    return@withContext false
                }

                connection.inputStream.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            output.write(buffer, 0, read)
                            totalBytesDownloaded += read
                            val fraction = (totalBytesDownloaded.toFloat() / totalBytesEstimated).coerceIn(0.01f, 0.99f)
                            _downloadProgress.value = fraction
                            onProgress?.invoke(fraction)
                        }
                        output.flush()
                    }
                }
                connection.disconnect()

                if (tempFile.exists() && tempFile.length() > 0) {
                    tempFile.renameTo(targetFile)
                }
            }

            _downloadProgress.value = 1f
            onProgress?.invoke(1f)
            initRecognizer()
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error downloading ivrit.ai model", e)
            _downloadProgress.value = null
            false
        }
    }

    @Synchronized
    fun initRecognizer(): Boolean {
        if (recognizer != null) return true
        if (!isModelReady()) return false

        return try {
            val tokensFile = File(modelDir, "tokens.txt")
            val encoderFile = File(modelDir, "encoder.int8.onnx")
            val decoderFile = File(modelDir, "decoder.int8.onnx")
            val joinerFile = File(modelDir, "joiner.int8.onnx")

            val transducerConfig = OnlineTransducerModelConfig().apply {
                encoder = encoderFile.absolutePath
                decoder = decoderFile.absolutePath
                joiner = joinerFile.absolutePath
            }

            val modelConfig = OnlineModelConfig().apply {
                transducer = transducerConfig
                tokens = tokensFile.absolutePath
                numThreads = 2
                provider = "cpu"
                modelType = "zipformer2"
            }

            val featConfig = FeatureConfig().apply {
                sampleRate = SAMPLE_RATE
                featureDim = 80
            }

            val endpointConfig = EndpointConfig()

            val config = OnlineRecognizerConfig().apply {
                this.featConfig = featConfig
                this.modelConfig = modelConfig
                this.endpointConfig = endpointConfig
                this.enableEndpoint = true
            }

            // Note: assetManager must be null when loading from external storage/SD card
            recognizer = OnlineRecognizer(assetManager = null, config = config)
            Log.i(TAG, "Sherpa-ONNX ivrit.ai recognizer successfully initialized.")
            true
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to initialize Sherpa-ONNX", t)
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun startListening(): Boolean {
        if (!initRecognizer()) {
            Log.w(TAG, "Cannot start listening: Recognizer not initialized.")
            return false
        }

        stopListening()
        _spokenText.value = ""
        _isRecording.value = true

        val minBufferSize = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val bufferSize = (minBufferSize * 2).coerceAtLeast(3200)

        return try {
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )

            if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                Log.e(TAG, "AudioRecord failed to initialize")
                _isRecording.value = false
                return false
            }

            val currentRecognizer = recognizer ?: return false
            stream = currentRecognizer.createStream()
            audioRecord?.startRecording()

            recordingJob = scope.launch {
                val shortBuffer = ShortArray(1600) // 100ms chunks at 16kHz
                val floatBuffer = FloatArray(1600)
                var lastText = ""

                while (isActive && _isRecording.value) {
                    val read = audioRecord?.read(shortBuffer, 0, shortBuffer.size) ?: -1
                    if (read > 0) {
                        var sumSquare = 0.0
                        for (i in 0 until read) {
                            val sample = shortBuffer[i]
                            floatBuffer[i] = sample / 32768.0f
                            sumSquare += (sample * sample).toDouble()
                        }

                        // Audio RMS calculation for UI waveform
                        val rms = sqrt(sumSquare / read)
                        val db = if (rms > 1.0) 20 * log10(rms) else 0.0
                        val normalized = ((db - 20) / 60.0).coerceIn(0.0, 1.0).toFloat()
                        _normalizedRms.value = normalized

                        val currentStream = stream ?: break
                        val samples = if (read == floatBuffer.size) floatBuffer else floatBuffer.copyOf(read)
                        currentStream.acceptWaveform(samples, SAMPLE_RATE)

                        while (currentRecognizer.isReady(currentStream)) {
                            currentRecognizer.decode(currentStream)
                        }

                        val result = currentRecognizer.getResult(currentStream)
                        val text = result.text.trim()
                        if (text.isNotBlank() && text != lastText) {
                            lastText = text
                            _spokenText.value = text
                        }

                        // Speech endpoint reached (natural pause/completion)
                        if (currentRecognizer.isEndpoint(currentStream)) {
                            if (lastText.isNotBlank()) {
                                withContext(Dispatchers.Main) {
                                    onSpeechFinishedListener?.invoke(lastText)
                                }
                            }
                            currentRecognizer.reset(currentStream)
                        }
                    }
                }
            }
            true
        } catch (t: Throwable) {
            Log.e(TAG, "Error in Sherpa audio recording", t)
            _isRecording.value = false
            false
        }
    }

    fun stopListening() {
        _isRecording.value = false
        _normalizedRms.value = 0f
        recordingJob?.cancel()
        recordingJob = null

        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (_: Exception) {}
        audioRecord = null

        try {
            stream?.release()
        } catch (_: Exception) {}
        stream = null
    }

    fun destroy() {
        stopListening()
        scope.cancel()
        try {
            recognizer?.release()
        } catch (_: Exception) {}
        recognizer = null
    }
}

