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
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

/**
 * Modular provider for Anthropic Messages API (`/v1/messages`) and compatible gateways.
 */
class AnthropicMessagesProvider(
    private val mediaProcessor: MediaAttachmentProcessor,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
) : AiProvider {

    override fun streamChat(request: AiChatRequest): Flow<AiStreamEvent> {
        val apiKey = request.apiKey?.trim().orEmpty()
        if (apiKey.isEmpty() && !isLocalEndpoint(request.modelConfig.baseUrl)) {
            return flow {
                emit(AiStreamEvent.Error(UnconfiguredProviderException(request.modelConfig.displayName)))
            }
        }

        return callbackFlow {
            val baseUrl = normalizeAnthropicBaseUrl(request.modelConfig.baseUrl)
            val endpoint = "$baseUrl/messages"
            val payload = buildAnthropicPayload(request)

            val reqBuilder = Request.Builder()
                .url(endpoint)
                .header("Content-Type", "application/json")
                .header("anthropic-version", ANTHROPIC_VERSION)
                .header("Accept", if (request.streamingEnabled) "text/event-stream" else "application/json")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))

            if (apiKey.isNotEmpty()) {
                reqBuilder.header("x-api-key", apiKey)
            }

            val call = client.newCall(reqBuilder.build())
            val thread = Thread {
                try {
                    call.execute().use { response ->
                        if (!response.isSuccessful) {
                            val errBody = response.body?.string().orEmpty()
                            trySend(AiStreamEvent.Error(IllegalStateException(parseError(response.code, errBody))))
                            close()
                            return@use
                        }
                        val body = response.body ?: run {
                            trySend(AiStreamEvent.Error(IllegalStateException("Respons Anthropic kosong.")))
                            close()
                            return@use
                        }

                        var emittedAny = false
                        if (!request.streamingEnabled) {
                            val json = JSONObject(body.string())
                            val contentArr = json.optJSONArray("content")
                            val text = buildString {
                                if (contentArr != null) {
                                    for (i in 0 until contentArr.length()) {
                                        val block = contentArr.optJSONObject(i) ?: continue
                                        if (block.optString("type") == "text") {
                                            append(block.optString("text", ""))
                                        }
                                    }
                                }
                            }
                            if (text.isNotEmpty()) {
                                emittedAny = true
                                trySend(AiStreamEvent.Token(text))
                            }
                        } else {
                            BufferedReader(InputStreamReader(body.byteStream(), Charsets.UTF_8)).use { reader ->
                                var line: String?
                                while (reader.readLine().also { line = it } != null) {
                                    when (val parsed = SseParser.parseAnthropicDataLine(line ?: continue)) {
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
                            trySend(AiStreamEvent.Error(IllegalStateException("Stream Anthropic selesai tanpa teks.")))
                        }
                        close()
                    }
                } catch (e: CancellationException) {
                    close()
                } catch (e: Exception) {
                    if (!call.isCanceled()) {
                        Log.e(TAG, "Anthropic stream failed", e)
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
            val trimmed = apiKey?.trim().orEmpty()
            if (trimmed.isEmpty() && !isLocalEndpoint(config.baseUrl)) {
                return@withContext Result.failure(UnconfiguredProviderException(config.displayName))
            }
            runCatching {
                val baseUrl = normalizeAnthropicBaseUrl(config.baseUrl)
                val start = System.currentTimeMillis()
                val req = Request.Builder()
                    .url("$baseUrl/models")
                    .header("anthropic-version", ANTHROPIC_VERSION)
                    .apply { if (trimmed.isNotEmpty()) header("x-api-key", trimmed) }
                    .get()
                    .build()

                client.newCall(req).execute().use { resp ->
                    val elapsed = System.currentTimeMillis() - start
                    if (resp.isSuccessful) {
                        "Terhubung ke ${config.displayName} (${elapsed}ms)"
                    } else {
                        throw IllegalStateException(parseError(resp.code, resp.body?.string().orEmpty()))
                    }
                }
            }
        }

    override suspend fun fetchAvailableModels(config: ModelConfigEntity, apiKey: String?): Result<List<String>> =
        withContext(Dispatchers.IO) {
            val trimmed = apiKey?.trim().orEmpty()
            if (trimmed.isEmpty() && !isLocalEndpoint(config.baseUrl)) {
                return@withContext Result.failure(UnconfiguredProviderException(config.displayName))
            }
            runCatching {
                val baseUrl = normalizeAnthropicBaseUrl(config.baseUrl)
                val req = Request.Builder()
                    .url("$baseUrl/models")
                    .header("anthropic-version", ANTHROPIC_VERSION)
                    .apply { if (trimmed.isNotEmpty()) header("x-api-key", trimmed) }
                    .get()
                    .build()

                client.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw IllegalStateException(parseError(resp.code, raw))
                    }
                    val parsed = SseParser.parseOpenAiModelsJson(raw)
                    parsed.ifEmpty { CURATED_ANTHROPIC_MODELS }
                }
            }
        }

    private fun buildAnthropicPayload(request: AiChatRequest): JSONObject {
        val messages = JSONArray()
        request.history.forEach { turn ->
            val role = if (turn.role == "assistant") "assistant" else "user"
            messages.put(buildAnthropicMessage(role, turn.content, turn.attachments, request.modelConfig.supportsVision))
        }
        messages.put(
            buildAnthropicMessage(
                "user",
                request.userPrompt,
                request.attachments,
                request.modelConfig.supportsVision
            )
        )

        val sys = buildString {
            append(request.systemPrompt)
            val webCtx = request.webSearchContext?.promptContext.orEmpty()
            if (webCtx.isNotBlank()) {
                append("\n\n").append(webCtx)
            }
        }.trim()

        val resolvedMaxTokens = request.maxTokens.coerceIn(512, 16384)
        val modelId = request.modelConfig.modelId.ifBlank { "claude-sonnet-4-5" }
        val useAnthropicThinking = request.reasoningMode &&
            (modelId.contains("3-7", ignoreCase = true) ||
                modelId.contains("sonnet-4", ignoreCase = true) ||
                modelId.contains("opus-4", ignoreCase = true))

        return JSONObject().apply {
            put("model", modelId)
            put("max_tokens", if (useAnthropicThinking) resolvedMaxTokens.coerceAtLeast(4096) else resolvedMaxTokens)
            if (useAnthropicThinking) {
                put("temperature", 1.0)
                put(
                    "thinking",
                    JSONObject()
                        .put("type", "enabled")
                        .put("budget_tokens", (resolvedMaxTokens / 2).coerceIn(1024, 6000))
                )
            } else {
                put("temperature", request.temperature.toDouble().coerceIn(0.0, 1.0))
            }
            put("stream", request.streamingEnabled)
            if (sys.isNotBlank()) put("system", sys)
            put("messages", messages)
        }
    }

    private fun buildAnthropicMessage(
        role: String,
        text: String,
        attachments: List<com.example.data.local.AttachmentRef>,
        supportsVision: Boolean
    ): JSONObject {
        if (attachments.isEmpty()) {
            return JSONObject().put("role", role).put("content", text)
        }

        val blocks = JSONArray()
        val docBuffer = StringBuilder()

        for (att in attachments) {
            when (att.type) {
                AttachmentType.IMAGE -> {
                    if (supportsVision) {
                        val b64 = mediaProcessor.encodeImageBase64(att.localPath)
                        if (b64 != null) {
                            blocks.put(
                                JSONObject().put("type", "image").put(
                                    "source",
                                    JSONObject()
                                        .put("type", "base64")
                                        .put("media_type", "image/jpeg")
                                        .put("data", b64)
                                )
                            )
                        }
                    } else {
                        docBuffer.append("\n[Lampiran Gambar: ${att.displayName}]")
                    }
                }
                AttachmentType.PDF -> {
                    docBuffer.append("\n[${att.displayName}: ${att.extractedText.orEmpty()}]")
                    if (supportsVision) {
                        att.pagePreviewPaths.forEach { path ->
                            val b64 = mediaProcessor.encodeImageBase64(path)
                            if (b64 != null) {
                                blocks.put(
                                    JSONObject().put("type", "image").put(
                                        "source",
                                        JSONObject()
                                            .put("type", "base64")
                                            .put("media_type", "image/jpeg")
                                            .put("data", b64)
                                    )
                                )
                            }
                        }
                    }
                }
                AttachmentType.DOCUMENT -> {
                    docBuffer.append("\n[Dokumen ${att.displayName}]\n${att.extractedText.orEmpty()}")
                }
            }
        }

        val combinedText = buildString {
            if (text.isNotBlank()) append(text)
            if (docBuffer.isNotEmpty()) append(docBuffer.toString())
        }.trim()

        if (blocks.length() == 0) {
            return JSONObject().put("role", role).put("content", combinedText)
        }
        if (combinedText.isNotBlank()) {
            blocks.put(JSONObject().put("type", "text").put("text", combinedText))
        }
        return JSONObject().put("role", role).put("content", blocks)
    }

    private fun normalizeAnthropicBaseUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/').ifBlank { "https://api.anthropic.com/v1" }
        return if (trimmed.endsWith("/v1")) trimmed else "$trimmed/v1"
    }

    private fun isLocalEndpoint(baseUrl: String): Boolean {
        val lower = baseUrl.lowercase()
        return lower.contains("localhost") || lower.contains("127.0.0.1") || lower.contains("10.0.2.2")
    }

    private fun parseError(code: Int, rawBody: String): String {
        val parsed = runCatching {
            val json = JSONObject(rawBody)
            json.optJSONObject("error")?.optString("message")
                ?: json.optString("message")
        }.getOrNull()?.takeIf { it.isNotBlank() }

        return when (code) {
            401 -> parsed ?: "Anthropic API Key tidak valid (HTTP 401)."
            403 -> parsed ?: "Akses Anthropic ditolak (HTTP 403)."
            404 -> parsed ?: "Endpoint atau Model Anthropic tidak ditemukan (HTTP 404)."
            429 -> parsed ?: "Rate limit Anthropic tercapai (HTTP 429)."
            else -> parsed ?: "Kesalahan Anthropic API (HTTP $code)."
        }
    }

    companion object {
        private const val TAG = "AnthropicProvider"
        private const val ANTHROPIC_VERSION = "2023-06-01"
        val CURATED_ANTHROPIC_MODELS = listOf(
            "claude-opus-4-1",
            "claude-sonnet-4-5",
            "claude-3-7-sonnet-latest",
            "claude-3-5-haiku-latest"
        )
    }
}
