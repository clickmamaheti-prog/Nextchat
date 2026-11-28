package com.example.data.ai

import android.graphics.Bitmap
import com.example.data.local.AttachmentRef
import com.example.data.local.ModelConfigEntity
import com.example.data.local.WebSourceRef
import kotlinx.coroutines.flow.Flow

data class AiHistoryTurn(
    val role: String, // "user" or "assistant"
    val content: String,
    val attachments: List<AttachmentRef> = emptyList()
)

data class AiChatRequest(
    val modelConfig: ModelConfigEntity,
    val apiKey: String?,
    val systemPrompt: String,
    val history: List<AiHistoryTurn>,
    val userPrompt: String,
    val attachments: List<AttachmentRef> = emptyList(),
    val temperature: Float = 0.7f,
    val maxTokens: Int = 4096,
    val streamingEnabled: Boolean = true,
    val webSearchEnabled: Boolean = false,
    val imageGenerationMode: Boolean = false,
    val reasoningMode: Boolean = false,
    val fallbackModelConfig: ModelConfigEntity? = null,
    val tavilyEnabled: Boolean = true,
    val exaEnabled: Boolean = true,
    val firecrawlEnabled: Boolean = true,
    val webSearchContext: WebSearchBundle? = null
)

data class WebSearchBundle(
    val promptContext: String,
    val sources: List<WebSourceRef>
)

sealed interface AiStreamEvent {
    data class Token(val text: String) : AiStreamEvent
    data class Sources(val sources: List<WebSourceRef>) : AiStreamEvent
    data class GeneratedImage(val bitmap: Bitmap, val caption: String = "") : AiStreamEvent
    data object Completed : AiStreamEvent
    data class Error(val throwable: Throwable) : AiStreamEvent
}

class UnconfiguredProviderException(
    val providerName: String,
    message: String = "$providerName belum dikonfigurasi. Tambahkan API Key di menu AI Providers."
) : IllegalStateException(message)

interface AiProvider {
    fun streamChat(request: AiChatRequest): Flow<AiStreamEvent>
    suspend fun testConnection(config: ModelConfigEntity, apiKey: String?): Result<String>
    suspend fun fetchAvailableModels(config: ModelConfigEntity, apiKey: String?): Result<List<String>>
}
