package com.example.data.ai

import android.graphics.BitmapFactory
import android.util.Log
import com.example.data.local.AttachmentType
import com.example.data.local.CompatibleProtocol
import com.example.data.local.ModelConfigEntity
import com.example.data.util.MediaAttachmentProcessor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import okhttp3.Call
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
 * Modular provider supporting OpenAI Chat Completions (`/chat/completions`),
 * OpenAI Responses API (`/responses`), DeepSeek, OpenRouter, Qwen, MiniMax,
 * Groq, Ollama, LM Studio, and compatible endpoints.
 */
class OpenAiCompatibleProvider(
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

        if (request.imageGenerationMode) {
            return generateImageOpenAi(request, apiKey)
        }

        val isResponsesApi = request.modelConfig.resolvedProtocol() == CompatibleProtocol.OPENAI_RESPONSES

        return callbackFlow {
            val baseUrl = normalizeBaseUrl(request.modelConfig.baseUrl)
            val endpoint = if (isResponsesApi) "$baseUrl/responses" else "$baseUrl/chat/completions"

            val payload = if (isResponsesApi) buildResponsesPayload(request) else buildChatPayload(request)
            val reqBuilder = Request.Builder()
                .url(endpoint)
                .header("Content-Type", "application/json")
                .header("Accept", if (request.streamingEnabled) "text/event-stream" else "application/json")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))

            if (apiKey.isNotEmpty()) {
                reqBuilder.header("Authorization", "Bearer $apiKey")
            }
            if (baseUrl.contains("openrouter.ai", ignoreCase = true)) {
                reqBuilder.header("HTTP-Referer", "https://nexachat.app")
                reqBuilder.header("X-Title", "NexaChat Android")
            }

            val call: Call = client.newCall(reqBuilder.build())
            val thread = Thread {
                try {
                    call.execute().use { response ->
                        if (!response.isSuccessful) {
                            val errBody = response.body?.string().orEmpty()
                            val msg = parseHttpErrorMessage(response.code, errBody)
                            trySend(AiStreamEvent.Error(IllegalStateException(msg)))
                            close()
                            return@use
                        }

                        val body = response.body
                        if (body == null) {
                            trySend(AiStreamEvent.Error(IllegalStateException("Respons server kosong.")))
                            close()
                            return@use
                        }

                        if (!request.streamingEnabled) {
                            val json = JSONObject(body.string())
                            val text = if (isResponsesApi) {
                                extractNonStreamingResponsesText(json)
                            } else {
                                json.optJSONArray("choices")
                                    ?.optJSONObject(0)
                                    ?.optJSONObject("message")
                                    ?.optString("content", "")
                                    .orEmpty()
                            }
                            if (text.isNotEmpty()) {
                                trySend(AiStreamEvent.Token(text))
                                request.webSearchContext?.sources?.takeIf { it.isNotEmpty() }?.let {
                                    trySend(AiStreamEvent.Sources(it))
                                }
                                trySend(AiStreamEvent.Completed)
                            } else {
                                trySend(AiStreamEvent.Error(IllegalStateException("Respons model kosong.")))
                            }
                            close()
                            return@use
                        }

                        var emittedAny = false
                        BufferedReader(InputStreamReader(body.byteStream(), Charsets.UTF_8)).use { reader ->
                            var line: String?
                            while (reader.readLine().also { line = it } != null) {
                                val current = line ?: continue
                                val parsed = if (isResponsesApi) {
                                    SseParser.parseOpenAiResponsesDataLine(current)
                                } else {
                                    SseParser.parseOpenAiDataLine(current)
                                }
                                when (parsed) {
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

                        request.webSearchContext?.sources?.takeIf { it.isNotEmpty() }?.let {
                            trySend(AiStreamEvent.Sources(it))
                        }

                        if (!emittedAny) {
                            trySend(AiStreamEvent.Error(IllegalStateException("Stream selesai tanpa teks.")))
                        } else {
                            trySend(AiStreamEvent.Completed)
                        }
                        close()
                    }
                } catch (e: CancellationException) {
                    close()
                } catch (e: Exception) {
                    if (!call.isCanceled()) {
                        Log.e(TAG, "OpenAI compatible stream failed", e)
                        trySend(AiStreamEvent.Error(e))
                    }
                    close()
                }
            }
            thread.start()

            awaitClose {
                call.cancel()
            }
        }
    }

    private fun extractNonStreamingResponsesText(json: JSONObject): String {
        val outputText = json.optString("output_text", "")
        if (outputText.isNotBlank()) return outputText
        val outputArr = json.optJSONArray("output") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until outputArr.length()) {
            val item = outputArr.optJSONObject(i) ?: continue
            val contentArr = item.optJSONArray("content") ?: continue
            for (j in 0 until contentArr.length()) {
                val c = contentArr.optJSONObject(j) ?: continue
                val text = c.optString("text", "")
                if (text.isNotEmpty()) sb.append(text)
            }
        }
        return sb.toString()
    }

    private fun generateImageOpenAi(request: AiChatRequest, apiKey: String): Flow<AiStreamEvent> = flow {
        try {
            val baseUrl = normalizeBaseUrl(request.modelConfig.baseUrl)
            val endpoint = "$baseUrl/images/generations"
            val bodyJson = JSONObject().apply {
                put("model", "dall-e-3")
                put("prompt", request.userPrompt)
                put("n", 1)
                put("size", "1024x1024")
                put("response_format", "b64_json")
            }

            val httpReq = Request.Builder()
                .url(endpoint)
                .header("Content-Type", "application/json")
                .apply {
                    if (apiKey.isNotEmpty()) header("Authorization", "Bearer $apiKey")
                }
                .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
                .build()

            val bitmap = withContext(Dispatchers.IO) {
                client.newCall(httpReq).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException(parseHttpErrorMessage(resp.code, resp.body?.string().orEmpty()))
                    }
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val first = json.optJSONArray("data")?.optJSONObject(0)
                        ?: throw IllegalStateException("Data gambar tidak ditemukan.")
                    val b64 = first.optString("b64_json", "")
                    if (b64.isNotBlank()) {
                        val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    } else {
                        val imageUrl = first.optString("url", "")
                        if (imageUrl.isBlank()) throw IllegalStateException("URL gambar kosong.")
                        val imgReq = Request.Builder().url(imageUrl).get().build()
                        client.newCall(imgReq).execute().use { imgResp ->
                            val bytes = imgResp.body?.bytes()
                                ?: throw IllegalStateException("Gagal mengunduh gambar.")
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        }
                    }
                }
            }

            if (bitmap != null) {
                emit(AiStreamEvent.GeneratedImage(bitmap, "Gambar dibuat via ${request.modelConfig.displayName}"))
                emit(AiStreamEvent.Completed)
            } else {
                emit(AiStreamEvent.Error(IllegalStateException("Gagal mendekode gambar hasil generasi.")))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emit(AiStreamEvent.Error(e))
        }
    }

    override suspend fun testConnection(config: ModelConfigEntity, apiKey: String?): Result<String> =
        withContext(Dispatchers.IO) {
            val trimmedKey = apiKey?.trim().orEmpty()
            if (trimmedKey.isEmpty() && !isLocalEndpoint(config.baseUrl)) {
                return@withContext Result.failure(UnconfiguredProviderException(config.displayName))
            }
            runCatching {
                val baseUrl = normalizeBaseUrl(config.baseUrl)
                val start = System.currentTimeMillis()
                val req = Request.Builder()
                    .url("$baseUrl/models")
                    .apply {
                        if (trimmedKey.isNotEmpty()) header("Authorization", "Bearer $trimmedKey")
                    }
                    .get()
                    .build()

                client.newCall(req).execute().use { resp ->
                    val elapsed = System.currentTimeMillis() - start
                    if (resp.isSuccessful) {
                        "Terhubung ke ${config.displayName} (${elapsed}ms)"
                    } else {
                        throw IllegalStateException(parseHttpErrorMessage(resp.code, resp.body?.string().orEmpty()))
                    }
                }
            }
        }

    override suspend fun fetchAvailableModels(config: ModelConfigEntity, apiKey: String?): Result<List<String>> =
        withContext(Dispatchers.IO) {
            val trimmedKey = apiKey?.trim().orEmpty()
            if (trimmedKey.isEmpty() && !isLocalEndpoint(config.baseUrl)) {
                return@withContext Result.failure(UnconfiguredProviderException(config.displayName))
            }
            runCatching {
                val baseUrl = normalizeBaseUrl(config.baseUrl)
                val req = Request.Builder()
                    .url("$baseUrl/models")
                    .apply {
                        if (trimmedKey.isNotEmpty()) header("Authorization", "Bearer $trimmedKey")
                    }
                    .get()
                    .build()

                client.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw IllegalStateException(parseHttpErrorMessage(resp.code, raw))
                    }
                    val models = SseParser.parseOpenAiModelsJson(raw)
                    if (models.isEmpty()) {
                        throw IllegalStateException("Daftar model dari endpoint kosong.")
                    }
                    models
                }
            }
        }

    private fun buildResponsesPayload(request: AiChatRequest): JSONObject {
        val input = JSONArray()
        request.history.forEach { turn ->
            input.put(
                buildResponsesMessage(
                    role = if (turn.role == "assistant") "assistant" else "user",
                    text = turn.content,
                    attachments = turn.attachments,
                    supportsVision = request.modelConfig.supportsVision
                )
            )
        }
        input.put(
            buildResponsesMessage(
                role = "user",
                text = request.userPrompt,
                attachments = request.attachments,
                supportsVision = request.modelConfig.supportsVision
            )
        )

        val sys = buildString {
            append(request.systemPrompt)
            val webCtx = request.webSearchContext?.promptContext.orEmpty()
            if (webCtx.isNotBlank()) append("\n\n").append(webCtx)
        }.trim()

        return JSONObject().apply {
            put("model", request.modelConfig.modelId)
            put("input", input)
            if (sys.isNotBlank()) put("instructions", sys)
            put("temperature", request.temperature.toDouble())
            put("max_output_tokens", request.maxTokens.coerceIn(256, 32768))
            if (request.reasoningMode && supportsReasoningParam(request.modelConfig)) {
                put("reasoning", JSONObject().put("effort", "high"))
            }
            put("stream", request.streamingEnabled)
        }
    }

    private fun buildResponsesMessage(
        role: String,
        text: String,
        attachments: List<com.example.data.local.AttachmentRef>,
        supportsVision: Boolean
    ): JSONObject {
        if (attachments.isEmpty()) {
            return JSONObject().put("role", role).put("content", text)
        }
        val contentArr = JSONArray()
        val docBuffer = StringBuilder()

        for (att in attachments) {
            when (att.type) {
                AttachmentType.IMAGE -> {
                    if (supportsVision) {
                        val b64 = mediaProcessor.encodeImageBase64(att.localPath)
                        if (b64 != null) {
                            contentArr.put(
                                JSONObject()
                                    .put("type", "input_image")
                                    .put("image_url", "data:image/jpeg;base64,$b64")
                            )
                        }
                    } else {
                        docBuffer.append("\n[Lampiran Gambar: ${att.displayName}]")
                    }
                }
                AttachmentType.PDF -> {
                    docBuffer.append("\n[${att.displayName}: ${att.extractedText.orEmpty()}]")
                }
                AttachmentType.DOCUMENT -> {
                    docBuffer.append("\n[Dokumen ${att.displayName}]\n${att.extractedText.orEmpty()}")
                }
            }
        }

        val combined = buildString {
            if (text.isNotBlank()) append(text)
            if (docBuffer.isNotEmpty()) append(docBuffer.toString())
        }.trim()

        if (contentArr.length() == 0) {
            return JSONObject().put("role", role).put("content", combined)
        }
        if (combined.isNotBlank()) {
            contentArr.put(JSONObject().put("type", "input_text").put("text", combined))
        }
        return JSONObject().put("role", role).put("content", contentArr)
    }

    private fun buildChatPayload(request: AiChatRequest): JSONObject {
        val messages = JSONArray()
        val sys = buildString {
            append(request.systemPrompt)
            val webCtx = request.webSearchContext?.promptContext.orEmpty()
            if (webCtx.isNotBlank()) {
                append("\n\n")
                append(webCtx)
            }
        }.trim()

        if (sys.isNotBlank()) {
            messages.put(JSONObject().put("role", "system").put("content", sys))
        }

        request.history.forEach { turn ->
            messages.put(buildMessageJson(turn.role, turn.content, turn.attachments, request.modelConfig.supportsVision))
        }
        messages.put(
            buildMessageJson(
                "user",
                request.userPrompt,
                request.attachments,
                request.modelConfig.supportsVision
            )
        )

        return JSONObject().apply {
            put("model", request.modelConfig.modelId)
            put("messages", messages)
            put("temperature", request.temperature.toDouble())
            put("max_tokens", request.maxTokens.coerceIn(256, 32768))
            if (request.reasoningMode && supportsReasoningParam(request.modelConfig)) {
                put("reasoning_effort", "high")
            }
            put("stream", request.streamingEnabled)
        }
    }

    private fun supportsReasoningParam(config: ModelConfigEntity): Boolean {
        val id = config.modelId.lowercase()
        val url = config.baseUrl.lowercase()
        return url.contains("api.openai.com") &&
            (id.startsWith("o1") || id.startsWith("o3") || id.startsWith("o4") || id.contains("gpt-5"))
    }

    private fun buildMessageJson(
        role: String,
        text: String,
        attachments: List<com.example.data.local.AttachmentRef>,
        supportsVision: Boolean
    ): JSONObject {
        if (attachments.isEmpty()) {
            return JSONObject().put("role", role).put("content", text)
        }

        val parts = JSONArray()
        val docTextBuffer = StringBuilder()

        for (att in attachments) {
            when (att.type) {
                AttachmentType.IMAGE -> {
                    if (supportsVision) {
                        val b64 = mediaProcessor.encodeImageBase64(att.localPath)
                        if (b64 != null) {
                            parts.put(
                                JSONObject().put("type", "image_url").put(
                                    "image_url",
                                    JSONObject().put("url", "data:image/jpeg;base64,$b64")
                                )
                            )
                        }
                    } else {
                        docTextBuffer.append("\n[Lampiran Gambar: ${att.displayName} (model ini belum mendukung vision)]")
                    }
                }
                AttachmentType.PDF -> {
                    docTextBuffer.append("\n[${att.displayName}: ${att.extractedText.orEmpty()}]")
                    if (supportsVision) {
                        att.pagePreviewPaths.forEach { pagePath ->
                            val b64 = mediaProcessor.encodeImageBase64(pagePath)
                            if (b64 != null) {
                                parts.put(
                                    JSONObject().put("type", "image_url").put(
                                        "image_url",
                                        JSONObject().put("url", "data:image/jpeg;base64,$b64")
                                    )
                                )
                            }
                        }
                    }
                }
                AttachmentType.DOCUMENT -> {
                    docTextBuffer.append("\n[Dokumen ${att.displayName}]\n${att.extractedText.orEmpty()}")
                }
            }
        }

        val combinedText = buildString {
            if (text.isNotBlank()) append(text)
            if (docTextBuffer.isNotEmpty()) append(docTextBuffer.toString())
        }.trim()

        if (parts.length() == 0) {
            return JSONObject().put("role", role).put("content", combinedText)
        }

        if (combinedText.isNotBlank()) {
            parts.put(JSONObject().put("type", "text").put("text", combinedText))
        }
        return JSONObject().put("role", role).put("content", parts)
    }

    private fun normalizeBaseUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        return trimmed.ifBlank { "https://api.openai.com/v1" }
    }

    private fun isLocalEndpoint(baseUrl: String): Boolean {
        val lower = baseUrl.lowercase()
        return lower.contains("localhost") || lower.contains("127.0.0.1") || lower.contains("10.0.2.2")
    }

    private fun parseHttpErrorMessage(code: Int, rawBody: String): String {
        val parsed = runCatching {
            val json = JSONObject(rawBody)
            json.optJSONObject("error")?.optString("message")
                ?: json.optString("message")
        }.getOrNull()?.takeIf { it.isNotBlank() }

        return when (code) {
            401 -> parsed ?: "API Key tidak valid atau ditolak (HTTP 401)."
            403 -> parsed ?: "Akses ditolak oleh provider (HTTP 403)."
            404 -> parsed ?: "Endpoint atau Model ID tidak ditemukan (HTTP 404)."
            429 -> parsed ?: "Batas kuota / rate limit tercapai (HTTP 429)."
            else -> parsed ?: "Kesalahan server provider (HTTP $code)."
        }
    }

    companion object {
        private const val TAG = "OpenAiCompatProvider"
    }
}
