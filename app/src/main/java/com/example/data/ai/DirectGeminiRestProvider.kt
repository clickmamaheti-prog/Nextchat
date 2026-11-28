package com.example.data.ai

import android.util.Log
import com.example.data.local.AttachmentType
import com.example.data.local.ModelConfigEntity
import com.example.data.util.MediaAttachmentProcessor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

/**
 * Direct REST SSE client for users supplying their own Google AI Studio Gemini API Key
 * and optional custom Base URL.
 */
class DirectGeminiRestProvider(
    private val mediaProcessor: MediaAttachmentProcessor,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
) : AiProvider {

    override fun streamChat(request: AiChatRequest): Flow<AiStreamEvent> {
        val apiKey = request.apiKey?.trim().orEmpty()
        if (apiKey.isEmpty()) {
            return flow {
                emit(AiStreamEvent.Error(UnconfiguredProviderException(request.modelConfig.displayName)))
            }
        }

        return callbackFlow {
            val baseUrl = request.modelConfig.baseUrl.trim().trimEnd('/')
                .ifBlank { "https://generativelanguage.googleapis.com" }
            val modelId = request.modelConfig.modelId.ifBlank { "gemini-2.5-flash" }
            val endpoint = if (request.streamingEnabled) {
                "$baseUrl/v1beta/models/$modelId:streamGenerateContent?alt=sse"
            } else {
                "$baseUrl/v1beta/models/$modelId:generateContent"
            }

            val payload = buildGeminiPayload(request)
            val httpReq = Request.Builder()
                .url(endpoint)
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", apiKey)
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()

            val call = client.newCall(httpReq)
            val thread = Thread {
                try {
                    call.execute().use { resp ->
                        if (!resp.isSuccessful) {
                            val err = resp.body?.string().orEmpty()
                            val msg = runCatching {
                                JSONObject(err).optJSONObject("error")?.optString("message")
                            }.getOrNull()?.takeIf { it.isNotBlank() }
                                ?: "Gemini API error HTTP ${resp.code}"
                            trySend(AiStreamEvent.Error(IllegalStateException(msg)))
                            close()
                            return@use
                        }
                        val body = resp.body ?: run {
                            trySend(AiStreamEvent.Error(IllegalStateException("Respons kosong.")))
                            close()
                            return@use
                        }

                        var emittedAny = false
                        if (!request.streamingEnabled) {
                            val json = JSONObject(body.string())
                            val text = json.optJSONArray("candidates")
                                ?.optJSONObject(0)
                                ?.optJSONObject("content")
                                ?.optJSONArray("parts")
                                ?.optJSONObject(0)
                                ?.optString("text", "")
                                .orEmpty()
                            if (text.isNotEmpty()) {
                                emittedAny = true
                                trySend(AiStreamEvent.Token(text))
                            }
                        } else {
                            BufferedReader(InputStreamReader(body.byteStream(), Charsets.UTF_8)).use { reader ->
                                var line: String?
                                while (reader.readLine().also { line = it } != null) {
                                    when (val parsed = SseParser.parseGeminiDataLine(line ?: continue)) {
                                        is SseParseResult.DeltaText -> {
                                            emittedAny = true
                                            trySend(AiStreamEvent.Token(parsed.text))
                                        }
                                        is SseParseResult.ErrorMessage -> {
                                            trySend(AiStreamEvent.Error(IllegalStateException(parsed.message)))
                                            close()
                                            return@use
                                        }
                                        SseParseResult.Done -> break
                                        SseParseResult.Ignore -> Unit
                                    }
                                }
                            }
                        }

                        request.webSearchContext?.sources?.takeIf { it.isNotEmpty() }?.let {
                            trySend(AiStreamEvent.Sources(it))
                        }

                        if (emittedAny) {
                            trySend(AiStreamEvent.Completed)
                        } else {
                            trySend(AiStreamEvent.Error(IllegalStateException("Stream selesai tanpa respons.")))
                        }
                        close()
                    }
                } catch (e: CancellationException) {
                    close()
                } catch (e: Exception) {
                    if (!call.isCanceled()) {
                        Log.e(TAG, "DirectGeminiRestProvider error", e)
                        trySend(AiStreamEvent.Error(e))
                    }
                    close()
                }
            }
            thread.start()

            awaitClose { call.cancel() }
        }
    }

    override suspend fun testConnection(config: ModelConfigEntity, apiKey: String?): Result<String> =
        withContext(Dispatchers.IO) {
            val key = apiKey?.trim().orEmpty()
            if (key.isEmpty()) {
                return@withContext Result.failure(UnconfiguredProviderException(config.displayName))
            }
            runCatching {
                val baseUrl = config.baseUrl.trim().trimEnd('/')
                    .ifBlank { "https://generativelanguage.googleapis.com" }
                val start = System.currentTimeMillis()
                val req = Request.Builder()
                    .url("$baseUrl/v1beta/models/${config.modelId}")
                    .header("x-goog-api-key", key)
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    val elapsed = System.currentTimeMillis() - start
                    if (resp.isSuccessful) {
                        "Terhubung ke ${config.modelId} (${elapsed}ms)"
                    } else {
                        val msg = runCatching {
                            JSONObject(resp.body?.string().orEmpty())
                                .optJSONObject("error")?.optString("message")
                        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "HTTP ${resp.code}"
                        throw IllegalStateException(msg)
                    }
                }
            }
        }

    override suspend fun fetchAvailableModels(config: ModelConfigEntity, apiKey: String?): Result<List<String>> =
        withContext(Dispatchers.IO) {
            val key = apiKey?.trim().orEmpty()
            if (key.isEmpty()) {
                return@withContext Result.failure(UnconfiguredProviderException(config.displayName))
            }
            runCatching {
                val baseUrl = config.baseUrl.trim().trimEnd('/')
                    .ifBlank { "https://generativelanguage.googleapis.com" }
                val req = Request.Builder()
                    .url("$baseUrl/v1beta/models")
                    .header("x-goog-api-key", key)
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val msg = runCatching {
                            JSONObject(raw).optJSONObject("error")?.optString("message")
                        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "HTTP ${resp.code}"
                        throw IllegalStateException(msg)
                    }
                    val models = SseParser.parseGeminiModelsJson(raw)
                        .filter { it.contains("gemini", ignoreCase = true) || it.contains("gemma", ignoreCase = true) }
                    if (models.isEmpty()) throw IllegalStateException("Daftar model Gemini kosong.")
                    models
                }
            }
        }

    private fun buildGeminiPayload(request: AiChatRequest): JSONObject {
        val contents = JSONArray()
        request.history.forEach { turn ->
            val role = if (turn.role == "assistant") "model" else "user"
            contents.put(buildContentJson(role, turn.content, turn.attachments))
        }
        contents.put(buildContentJson("user", request.userPrompt, request.attachments))

        return JSONObject().apply {
            put("contents", contents)
            val sys = buildString {
                append(request.systemPrompt)
                val webCtx = request.webSearchContext?.promptContext.orEmpty()
                if (webCtx.isNotBlank()) {
                    append("\n\n").append(webCtx)
                }
            }.trim()
            if (sys.isNotBlank()) {
                put(
                    "systemInstruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sys)))
                )
            }
            put(
                "generationConfig",
                JSONObject()
                    .put("temperature", request.temperature.toDouble())
                    .put("maxOutputTokens", request.maxTokens.coerceIn(256, 32768))
            )
            if (request.webSearchEnabled) {
                put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
            }
        }
    }

    private fun buildContentJson(
        role: String,
        text: String,
        attachments: List<com.example.data.local.AttachmentRef>
    ): JSONObject {
        val parts = JSONArray()
        for (att in attachments) {
            when (att.type) {
                AttachmentType.IMAGE -> {
                    val b64 = mediaProcessor.encodeImageBase64(att.localPath)
                    if (b64 != null) {
                        parts.put(
                            JSONObject().put(
                                "inlineData",
                                JSONObject().put("mimeType", "image/jpeg").put("data", b64)
                            )
                        )
                    }
                }
                AttachmentType.PDF -> {
                    val file = File(att.localPath)
                    if (file.exists() && file.length() <= 15L * 1024L * 1024L) {
                        val b64 = android.util.Base64.encodeToString(file.readBytes(), android.util.Base64.NO_WRAP)
                        parts.put(
                            JSONObject().put(
                                "inlineData",
                                JSONObject().put("mimeType", "application/pdf").put("data", b64)
                            )
                        )
                    }
                }
                AttachmentType.DOCUMENT -> {
                    parts.put(JSONObject().put("text", "[Dokumen: ${att.displayName}]\n${att.extractedText.orEmpty()}"))
                }
            }
        }
        if (text.isNotBlank()) {
            parts.put(JSONObject().put("text", text))
        }
        return JSONObject().put("role", role).put("parts", parts)
    }

    companion object {
        private const val TAG = "DirectGeminiRest"
    }
}
