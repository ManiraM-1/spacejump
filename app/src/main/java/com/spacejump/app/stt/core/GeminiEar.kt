package com.spacejump.app.stt.core

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import java.util.concurrent.TimeUnit

/**
 * Lets Google's Gemini hear a spoken command, with the user's own free Google AI Studio key.
 *
 * The on-device model is quick but gets an Indian accent and words like "biryani" wrong. Gemini
 * hears the same short recording, gets the on-device guess and the names of the apps on the
 * phone, and writes down what was said. It also says whether the words were meant for the
 * assistant at all, so talk in the room doesn't start a task.
 *
 * Blocking: call it off the main thread.
 */
class GeminiEar(
    private val apiKey: String,
    private val model: String = DEFAULT_MODEL,
    private val url: String = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent",
    timeoutMs: Long = TIMEOUT_MS,
) {
    sealed interface Result {
        data class Heard(val said: String, val forMe: Boolean, val ms: Long) : Result
        data class Failed(val why: String) : Result
    }

    private val http = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
        .build()

    fun hear(audio: FloatArray, guess: String, apps: List<String>, englishOnly: Boolean): Result {
        if (apiKey.isBlank()) return Result.Failed("no Google key")
        val started = System.nanoTime()
        val body = JSONObject()
            .put(
                "contents", JSONArray().put(
                    JSONObject().put(
                        "parts", JSONArray()
                            .put(JSONObject().put("text", prompt(guess, apps, englishOnly)))
                            .put(JSONObject().put("inline_data", JSONObject().put("mime_type", "audio/wav").put("data", Base64.getEncoder().encodeToString(wav(audio)))))
                    )
                )
            )
            .put("generationConfig", JSONObject().put("temperature", 0).put("maxOutputTokens", 200).put("responseMimeType", "application/json"))
        val request = Request.Builder().url(url)
            .header("x-goog-api-key", apiKey)
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
        return try {
            http.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val why = runCatching { JSONObject(text).optJSONObject("error")?.optString("message") }.getOrNull()
                    return Result.Failed("HTTP ${response.code}${why?.takeIf { it.isNotBlank() }?.let { ": ${it.take(80)}" } ?: ""}")
                }
                parse(text, (System.nanoTime() - started) / 1_000_000)
            }
        } catch (e: Exception) {
            Result.Failed(e.message?.take(80) ?: e.javaClass.simpleName)
        }
    }

    companion object {
        const val DEFAULT_MODEL = "gemini-3.5-flash-lite"
        const val TIMEOUT_MS = 4000L
        private const val MAX_APPS = 80

        fun prompt(guess: String, apps: List<String>, englishOnly: Boolean): String = buildString {
            append("The recording is a short voice command spoken to SpaceJump, an assistant that works the user's Android phone. ")
            append("The speaker has an Indian accent")
            append(if (englishOnly) " and speaks English. " else " and speaks English, Telugu or a mix of both. ")
            append("A weak on-device recognizer guessed: \"").append(guess.replace("\"", "'")).append("\". It is often wrong; trust what you hear. ")
            if (apps.isNotEmpty()) append("Apps on the phone: ").append(apps.take(MAX_APPS).joinToString(", ")).append(". ")
            append("Write exactly what was said. English words in English letters, Telugu words in Telugu script, app names as listed. ")
            append("Don't answer or carry out the command, only write it down. ")
            append("Set for_me to false when it's talk in the room, a TV, or words not meant for the assistant. ")
            append("Reply with JSON only: {\"said\":\"...\",\"for_me\":true}")
        }

        fun parse(body: String, ms: Long): Result = try {
            val text = JSONObject(body).getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
            val json = JSONObject(text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim())
            Result.Heard(json.optString("said").trim(), json.optBoolean("for_me", true), ms)
        } catch (e: Exception) {
            Result.Failed("couldn't read Gemini's answer")
        }

        /** 16 kHz mono floats to a WAV file (16-bit), the smallest form Gemini takes as is. */
        fun wav(audio: FloatArray): ByteArray {
            val data = ByteBuffer.allocate(audio.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            for (v in audio) data.putShort((v.coerceIn(-1f, 1f) * 32767).toInt().toShort())
            val pcm = data.array()
            val out = ByteArrayOutputStream(44 + pcm.size)
            val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            h.put("RIFF".toByteArray()).putInt(36 + pcm.size).put("WAVE".toByteArray())
            h.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(16_000).putInt(32_000).putShort(2).putShort(16)
            h.put("data".toByteArray()).putInt(pcm.size)
            out.write(h.array())
            out.write(pcm)
            return out.toByteArray()
        }
    }
}
