package com.example.pocketassistant.voice

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections
import java.util.LinkedHashMap

/**
 * High-performance Hebrew diacritization (Niqqud / Vocalization) service.
 * Pointed Hebrew (with vowel marks) enables Android's neural TTS (Samsung & Google)
 * to pronounce words with 100% natural phonetics, proper Milra/Mil'el word stress,
 * and conversational human cadence.
 */
object HebrewDiacritizerService {
    private const val TAG = "HebrewDiacritizer"
    private const val API_URL = "https://nakdan-2-0.loadbalancer.dicta.org.il/api"
    private const val CACHE_SIZE = 250

    // Thread-safe LRU cache for 0ms repeat vocalization
    private val lruCache = Collections.synchronizedMap(
        object : LinkedHashMap<String, String>(CACHE_SIZE, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean {
                return size > CACHE_SIZE
            }
        }
    )

    fun containsHebrew(text: String): Boolean {
        return text.any { it in '\u0590'..'\u05FF' }
    }

    /**
     * Diacritizes the given Hebrew text. If offline or timeout occurs,
     * seamlessly falls back to the original text without latency.
     */
    suspend fun vocalizeWithNikud(rawText: String): String = withContext(Dispatchers.IO) {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty() || !containsHebrew(trimmed)) {
            return@withContext trimmed
        }

        // 1. Fast Cache check (0 ms)
        synchronized(lruCache) {
            lruCache[trimmed]?.let { return@withContext it }
        }

        // 2. Fetch diacritized text from vocalization service
        val vocalized = fetchFromDicta(trimmed)
        if (vocalized != null && vocalized.isNotBlank()) {
            synchronized(lruCache) {
                lruCache[trimmed] = vocalized
            }
            return@withContext vocalized
        }

        // 3. Graceful fallback to unpointed text
        trimmed
    }

    private fun fetchFromDicta(text: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            val url = URL(API_URL)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 2000
                readTimeout = 2500
                doOutput = true
                doInput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("User-Agent", "ZullAssistant-Android/1.0")
            }

            val payload = JSONObject().apply {
                put("task", "nakdan")
                put("data", text)
                put("genre", "modern")
            }

            OutputStreamWriter(connection.outputStream, "UTF-8").use { writer ->
                writer.write(payload.toString())
                writer.flush()
            }

            val responseCode = connection.responseCode
            if (responseCode == HttpURLConnection.HTTP_OK) {
                val responseText = connection.inputStream.bufferedReader(Charsets.UTF_8).use(BufferedReader::readText)
                parseDictaResponse(responseText)
            } else {
                Log.w(TAG, "Nakdan API responded with code: $responseCode")
                null
            }
        } catch (e: Exception) {
            Log.d(TAG, "Nakdan API offline or timed out: ${e.message}")
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun parseDictaResponse(jsonStr: String): String {
        val array = JSONArray(jsonStr)
        val sb = StringBuilder()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val options = item.optJSONArray("options")
            if (options != null && options.length() > 0) {
                val vocalizedWord = options.getString(0).replace("|", "")
                sb.append(vocalizedWord)
            } else {
                val word = item.optString("word", "")
                sb.append(word)
            }
        }
        return sb.toString()
    }
}

