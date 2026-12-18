package com.spacejump.app.model

import android.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class PlannerException(message: String) : Exception(message)

interface Planner {
    val name: String
    suspend fun plan(request: PlanRequest, onMove: suspend (Move) -> Unit)
}

object Models {
    const val GEMINI_FLASH = "google/gemini-3.5-flash"
    const val GPT_TERRA = "openai/gpt-6.1-terra"
    const val DEEPSEEK_FLASH = "deepseek/deepseek-v4.1-flash-1214"
    const val CLAUDE_OPUS = "anthropic/claude-opus-5.5"

    const val DEFAULT_MAIN = GEMINI_FLASH
    const val DEFAULT_BACKUP = GPT_TERRA

    val choices = listOf(GEMINI_FLASH, GPT_TERRA, DEEPSEEK_FLASH, CLAUDE_OPUS)
}

class OpenRouterPlanner(private val modelId: String, private val apiKey: String) : Planner {
    override val name: String = modelId.substringAfter('/')

    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    override suspend fun plan(request: PlanRequest, onMove: suspend (Move) -> Unit) {
        val content = JSONArray().put(JSONObject().put("type", "text").put("text", Brief.user(request)))
        request.screen.jpeg?.let {
            val url = "data:image/jpeg;base64," + Base64.encodeToString(it, Base64.NO_WRAP)
            content.put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", url)))
        }
        val body = JSONObject()
            .put("model", modelId)
            .put("stream", true)
            .put("max_tokens", 1500)
            .put("temperature", 0)
            .put("provider", JSONObject().put("sort", "latency"))
            .put(
                "messages", JSONArray()
                    .put(JSONObject().put("role", "system").put("content", Brief.system))
                    .put(JSONObject().put("role", "user").put("content", content))
            )

        val call = http.newCall(
            Request.Builder()
                .url("https://openrouter.ai/api/v1/chat/completions")
                .header("Authorization", "Bearer $apiKey")
                .header("Accept", "text/event-stream")
                .header("HTTP-Referer", "https://github.com/ManiraM-1/spacejump")
                .header("X-Title", "SpaceJump")
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()
        )
        val cancelHook = currentCoroutineContext()[Job]?.invokeOnCompletion { call.cancel() }
        val stream = MoveStream()
        try {
            withContext(Dispatchers.IO) {
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        throw PlannerException("$name: HTTP ${response.code} ${reason(response.body?.string())}".trim())
                    }
                    val source = response.body?.source() ?: throw PlannerException("$name: empty response")
                    while (true) {
                        val line = source.readUtf8Line() ?: break
                        if (!line.startsWith("data:")) continue
                        val data = line.substring(5).trim()
                        if (data == "[DONE]") break
                        val event = try {
                            JSONObject(data)
                        } catch (e: Exception) {
                            null
                        } ?: continue
                        event.optJSONObject("error")?.let { throw PlannerException("$name: ${it.optString("message")}") }
                        val delta = event.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta") ?: continue
                        if (delta.isNull("content")) continue
                        val moves = stream.push(delta.optString("content"))
                        if (moves.isNotEmpty()) withContext(Dispatchers.Main) { moves.forEach { onMove(it) } }
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: PlannerException) {
            throw e
        } catch (e: IOException) {
            throw PlannerException("$name: ${e.message ?: "network error"}")
        } finally {
            cancelHook?.dispose()
        }
    }

    private fun reason(body: String?): String {
        if (body.isNullOrBlank()) return ""
        return try {
            JSONObject(body).optJSONObject("error")?.optString("message") ?: body.take(120)
        } catch (e: Exception) {
            body.take(120)
        }
    }
}

/** Uses [main]; if it fails before producing any move, asks [backup] instead. */
class BackedUpPlanner(private val main: Planner, private val backup: Planner?) : Planner {
    override val name: String get() = main.name

    override suspend fun plan(request: PlanRequest, onMove: suspend (Move) -> Unit) {
        var produced = false
        try {
            main.plan(request) { produced = true; onMove(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (produced || backup == null) throw e
            backup.plan(request, onMove)
        }
    }
}
