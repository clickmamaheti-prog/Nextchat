package com.example.data.ai

import android.util.Log
import com.example.data.local.AttachmentType
import com.example.data.local.ModelConfigEntity
import com.example.data.local.WebSourceRef
import com.example.data.util.MediaAttachmentProcessor
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import java.io.File

class FirebaseGeminiProvider(
    private val mediaProcessor: MediaAttachmentProcessor
) : AiProvider {

    override fun streamChat(request: AiChatRequest): Flow<AiStreamEvent> = flow {
        try {
            if (request.imageGenerationMode || request.modelConfig.supportsImageGen) {
                emitGeneratedImage(request)
                return@flow
            }

            val modelName = request.modelConfig.modelId.ifBlank { "gemini-3.8-flash" }
            val systemText = buildSystemPrompt(request)
            val tools = if (request.webSearchEnabled) listOf(Tool.googleSearch()) else emptyList()

            val model = Firebase.ai.generativeModel(
                modelName = modelName,
                generationConfig = generationConfig {
                    temperature = request.temperature.coerceIn(0f, 2f)
                    maxOutputTokens = request.maxTokens.coerceIn(256, 32768)
                },
                systemInstruction = if (systemText.isNotBlank()) content { text(systemText) } else null,
                tools = tools.ifEmpty { null }
            )

            val historyContent = request.history.map { turn ->
                val role = if (turn.role == "assistant") "model" else "user"
                buildContent(role = role, text = turn.content, attachments = turn.attachments)
            }

            val chat = model.startChat(history = historyContent)
            val userContent = buildContent(
                role = "user",
                text = request.userPrompt,
                attachments = request.attachments
            )

            val collectedSources = linkedMapOf<String, WebSourceRef>()
            var emittedAny = false

            withTimeout(60_000L) {
                if (request.streamingEnabled) {
                    chat.sendMessageStream(userContent).collect { chunk ->
                        val delta = chunk.text.orEmpty()
                        if (delta.isNotEmpty()) {
                            emittedAny = true
                            emit(AiStreamEvent.Token(delta))
                        }
                        extractGroundingSources(chunk.candidates.firstOrNull()?.groundingMetadata)
                            .forEach { src -> collectedSources[src.url] = src }
                    }
                } else {
                    val response = chat.sendMessage(userContent)
                    val fullText = response.text.orEmpty()
                    if (fullText.isNotEmpty()) {
                        emittedAny = true
                        emit(AiStreamEvent.Token(fullText))
                    }
                    extractGroundingSources(response.candidates.firstOrNull()?.groundingMetadata)
                        .forEach { src -> collectedSources[src.url] = src }
                }
            }

            val mergedSources = (collectedSources.values + request.webSearchContext?.sources.orEmpty())
                .distinctBy { it.url }
            if (mergedSources.isNotEmpty()) {
                emit(AiStreamEvent.Sources(mergedSources))
            }
            if (!emittedAny) {
                emit(AiStreamEvent.Error(IllegalStateException("Model mengembalikan respons kosong.")))
            } else {
                emit(AiStreamEvent.Completed)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Firebase Gemini generation timed out", e)
            emit(AiStreamEvent.Error(IllegalStateException("Waktu permintaan habis (60 detik). Coba lagi.")))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase Gemini generation failed", e)
            emit(AiStreamEvent.Error(e))
        }
    }

    private suspend fun kotlinx.coroutines.flow.FlowCollector<AiStreamEvent>.emitGeneratedImage(
        request: AiChatRequest
    ) {
        val imageModelName = if (request.modelConfig.supportsImageGen) {
            request.modelConfig.modelId
        } else {
            "gemini-nano-banana-2.1"
        }

        val model = Firebase.ai.generativeModel(
            modelName = imageModelName,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )

        val promptContent = buildContent(
            role = "user",
            text = request.userPrompt,
            attachments = request.attachments
        )

        val response = withTimeout(60_000L) {
            model.generateContent(promptContent)
        }

        val imagePart = response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()

        val bitmap = imagePart?.image
        if (bitmap != null) {
            emit(AiStreamEvent.GeneratedImage(bitmap, "Gambar dibuat dengan $imageModelName"))
            emit(AiStreamEvent.Completed)
        } else {
            val fallbackText = response.text
            emit(
                AiStreamEvent.Error(
                    IllegalStateException(
                        fallbackText?.takeIf { it.isNotBlank() }
                            ?: "Model tidak menghasilkan gambar. Periksa prompt atau paket billing Firebase Blaze."
                    )
                )
            )
        }
    }

    override suspend fun testConnection(config: ModelConfigEntity, apiKey: String?): Result<String> {
        return try {
            val modelName = config.modelId.ifBlank { "gemini-3.8-flash" }
            val model = Firebase.ai.generativeModel(modelName = modelName)
            val start = System.currentTimeMillis()
            val response = withTimeout(30_000L) {
                model.generateContent("Reply with: OK")
            }
            val elapsed = System.currentTimeMillis() - start
            val text = response.text.orEmpty().trim()
            if (text.isNotEmpty()) {
                Result.success("Terhubung ke $modelName (${elapsed}ms)")
            } else {
                Result.failure(IllegalStateException("Respons kosong dari $modelName"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "testConnection failed", e)
            Result.failure(e)
        }
    }

    override suspend fun fetchAvailableModels(config: ModelConfigEntity, apiKey: String?): Result<List<String>> {
        return Result.success(
            listOf(
                "gemini-3.8-flash",
                "gemini-4-argon",
                "gemini-3.5-flash-lite",
                "gemini-nano-banana-2.1"
            )
        )
    }

    private fun buildSystemPrompt(request: AiChatRequest): String {
        val webCtx = request.webSearchContext?.promptContext.orEmpty()
        return if (webCtx.isBlank()) {
            request.systemPrompt
        } else {
            "${request.systemPrompt}\n\n$webCtx"
        }
    }

    private fun buildContent(
        role: String,
        text: String,
        attachments: List<com.example.data.local.AttachmentRef>
    ): Content = content(role) {
        for (att in attachments) {
            when (att.type) {
                AttachmentType.IMAGE -> {
                    val bmp = mediaProcessor.loadBitmapBounded(att.localPath)
                    if (bmp != null) {
                        image(bmp)
                    }
                }
                AttachmentType.PDF -> {
                    val file = File(att.localPath)
                    if (file.exists() && file.length() <= 18L * 1024L * 1024L) {
                        inlineData(file.readBytes(), "application/pdf")
                    } else {
                        text("[Lampiran PDF: ${att.displayName}] ${att.extractedText.orEmpty()}")
                    }
                }
                AttachmentType.DOCUMENT -> {
                    text("[Dokumen: ${att.displayName}]\n${att.extractedText.orEmpty()}")
                }
            }
        }
        if (text.isNotBlank()) {
            text(text)
        }
    }

    private fun extractGroundingSources(
        metadata: com.google.firebase.ai.type.GroundingMetadata?
    ): List<WebSourceRef> {
        if (metadata == null) return emptyList()
        return runCatching {
            metadata.groundingChunks.mapNotNull { chunk ->
                val web = chunk.web ?: return@mapNotNull null
                val uri = web.uri ?: return@mapNotNull null
                WebSourceRef(
                    title = web.title?.takeIf { it.isNotBlank() } ?: uri,
                    url = uri
                )
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val TAG = "FirebaseGeminiProvider"
    }
}
