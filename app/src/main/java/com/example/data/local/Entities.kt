package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

enum class ThemeMode {
    SYSTEM, LIGHT, DARK
}

enum class CompatibleProtocol(
    val label: String,
    val shortLabel: String
) {
    FIREBASE_AI_LOGIC("Firebase AI Logic (Built-in)", "Built-in"),
    OPENAI_CHAT_COMPLETIONS("OpenAI Chat Completions", "Chat Completions"),
    OPENAI_RESPONSES("OpenAI Responses", "Responses API"),
    ANTHROPIC_MESSAGES("Anthropic Messages", "Anthropic"),
    GEMINI_API("Gemini API", "Gemini API")
}

enum class ProviderType(
    val label: String,
    val requiresApiKey: Boolean,
    val defaultBaseUrl: String,
    val defaultModelId: String,
    val defaultProtocol: CompatibleProtocol
) {
    FIREBASE_GEMINI(
        label = "Gemini (Built-in)",
        requiresApiKey = false,
        defaultBaseUrl = "firebase://ai-logic",
        defaultModelId = "gemini-3.8-flash",
        defaultProtocol = CompatibleProtocol.FIREBASE_AI_LOGIC
    ),
    OPENAI(
        label = "OpenAI",
        requiresApiKey = true,
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModelId = "gpt-4o-mini",
        defaultProtocol = CompatibleProtocol.OPENAI_CHAT_COMPLETIONS
    ),
    ANTHROPIC(
        label = "Anthropic",
        requiresApiKey = true,
        defaultBaseUrl = "https://api.anthropic.com/v1",
        defaultModelId = "claude-sonnet-4-5",
        defaultProtocol = CompatibleProtocol.ANTHROPIC_MESSAGES
    ),
    GEMINI_API(
        label = "Gemini",
        requiresApiKey = true,
        defaultBaseUrl = "https://generativelanguage.googleapis.com",
        defaultModelId = "gemini-2.5-flash",
        defaultProtocol = CompatibleProtocol.GEMINI_API
    ),
    DEEPSEEK(
        label = "DeepSeek",
        requiresApiKey = true,
        defaultBaseUrl = "https://api.deepseek.com",
        defaultModelId = "deepseek-chat",
        defaultProtocol = CompatibleProtocol.OPENAI_CHAT_COMPLETIONS
    ),
    OPENROUTER(
        label = "OpenRouter",
        requiresApiKey = true,
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        defaultModelId = "openai/gpt-4o-mini",
        defaultProtocol = CompatibleProtocol.OPENAI_CHAT_COMPLETIONS
    ),
    QWEN(
        label = "Qwen",
        requiresApiKey = true,
        defaultBaseUrl = "https://dashscope-intl.aliyuncs.com/compatible-mode/v1",
        defaultModelId = "qwen-plus",
        defaultProtocol = CompatibleProtocol.OPENAI_CHAT_COMPLETIONS
    ),
    MINIMAX(
        label = "MiniMax",
        requiresApiKey = true,
        defaultBaseUrl = "https://api.minimax.io/v1",
        defaultModelId = "MiniMax-M1",
        defaultProtocol = CompatibleProtocol.OPENAI_CHAT_COMPLETIONS
    ),
    OPENAI_COMPATIBLE(
        label = "Custom Provider",
        requiresApiKey = true,
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModelId = "gpt-4o-mini",
        defaultProtocol = CompatibleProtocol.OPENAI_CHAT_COMPLETIONS
    )
}

enum class MessageRole {
    USER, ASSISTANT, SYSTEM
}

enum class MessageStatus {
    STREAMING, COMPLETED, ERROR, STOPPED
}

enum class AttachmentType {
    IMAGE, PDF, DOCUMENT
}

@JsonClass(generateAdapter = true)
data class AttachmentRef(
    val id: String,
    val type: AttachmentType,
    val localPath: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val extractedText: String? = null,
    val pagePreviewPaths: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class WebSourceRef(
    val title: String,
    val url: String,
    val snippet: String = ""
)

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val isPinned: Boolean = false,
    val activeProviderId: String,
    val activeModelId: String,
    val systemPromptOverride: String? = null,
    val messageCount: Int = 0,
    val lastMessagePreview: String = ""
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["conversationId", "createdAt"])
    ]
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val role: String,
    val content: String,
    val status: String,
    val modelId: String,
    val providerId: String,
    val attachmentsJson: String = "[]",
    val generatedImagePath: String? = null,
    val webSearchUsed: Boolean = false,
    val webSourcesJson: String = "[]",
    val errorMessage: String? = null,
    val tokenEstimate: Int = 0,
    val createdAt: Long
)

@Entity(tableName = "model_configurations")
data class ModelConfigEntity(
    @PrimaryKey val id: String,
    val providerType: String,
    val displayName: String,
    val baseUrl: String,
    val modelId: String,
    val protocol: String = CompatibleProtocol.OPENAI_CHAT_COMPLETIONS.name,
    val supportsVision: Boolean = true,
    val supportsStreaming: Boolean = true,
    val supportsImageGen: Boolean = false,
    val supportsWebSearch: Boolean = true,
    val isActive: Boolean = false,
    val isBuiltIn: Boolean = false,
    val createdAt: Long
) {
    fun resolvedProviderType(): ProviderType =
        runCatching { ProviderType.valueOf(providerType) }
            .getOrDefault(ProviderType.OPENAI_COMPATIBLE)

    fun resolvedProtocol(): CompatibleProtocol {
        val parsed = runCatching { CompatibleProtocol.valueOf(protocol) }.getOrNull()
        if (parsed != null) return parsed
        return resolvedProviderType().defaultProtocol
    }
}

@Entity(tableName = "user_preferences")
data class UserPreferenceEntity(
    @PrimaryKey val id: Int = 1,
    val themeMode: String = ThemeMode.DARK.name,
    val defaultSystemPrompt: String = DEFAULT_SYSTEM_PROMPT,
    val temperature: Float = 0.7f,
    val streamingEnabled: Boolean = true,
    val ttsAutoSpeak: Boolean = false,
    val ttsSpeechRate: Float = 1.0f,
    val webSearchEnabled: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val activeProviderId: String = BUILTIN_GEMINI_FLASH_ID,
    val fallbackProviderId: String? = null,
    val reasoningModeEnabled: Boolean = false,
    val maxTokens: Int = 4096,
    val tavilyEnabled: Boolean = true,
    val exaEnabled: Boolean = true,
    val firecrawlEnabled: Boolean = true
)

@Entity(tableName = "skills")
data class SkillEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val sourceFileName: String,
    val format: String,
    val content: String,
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "chat_metadata",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class ChatMetadataEntity(
    @PrimaryKey val conversationId: String,
    val totalTokensEstimated: Int = 0,
    val userMessagesCount: Int = 0,
    val assistantMessagesCount: Int = 0,
    val hasAttachments: Boolean = false,
    val lastModelUsed: String = "",
    val lastUpdatedAt: Long = System.currentTimeMillis()
)

object EntityJsonCodec {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val attachmentListType = Types.newParameterizedType(List::class.java, AttachmentRef::class.java)
    private val attachmentAdapter = moshi.adapter<List<AttachmentRef>>(attachmentListType)

    private val webSourceListType = Types.newParameterizedType(List::class.java, WebSourceRef::class.java)
    private val webSourceAdapter = moshi.adapter<List<WebSourceRef>>(webSourceListType)

    fun encodeAttachments(items: List<AttachmentRef>): String =
        if (items.isEmpty()) "[]" else attachmentAdapter.toJson(items)

    fun decodeAttachments(json: String): List<AttachmentRef> =
        runCatching {
            if (json.isBlank() || json == "[]") emptyList()
            else attachmentAdapter.fromJson(json).orEmpty()
        }.getOrDefault(emptyList())

    fun encodeWebSources(items: List<WebSourceRef>): String =
        if (items.isEmpty()) "[]" else webSourceAdapter.toJson(items)

    fun decodeWebSources(json: String): List<WebSourceRef> =
        runCatching {
            if (json.isBlank() || json == "[]") emptyList()
            else webSourceAdapter.fromJson(json).orEmpty()
        }.getOrDefault(emptyList())
}

const val BUILTIN_GEMINI_FLASH_ID = "builtin_gemini_flash"
const val BUILTIN_GEMINI_ARGON_ID = "builtin_gemini_argon"
const val BUILTIN_GEMINI_LITE_ID = "builtin_gemini_lite"
const val BUILTIN_GEMINI_IMAGE_ID = "builtin_gemini_image"
const val PRESET_OPENAI_ID = "preset_openai"
const val PRESET_ANTHROPIC_ID = "preset_anthropic"
const val PRESET_GEMINI_KEY_ID = "preset_gemini_api"
const val PRESET_DEEPSEEK_ID = "preset_deepseek"
const val PRESET_OPENROUTER_ID = "preset_openrouter"
const val PRESET_QWEN_ID = "preset_qwen"
const val PRESET_MINIMAX_ID = "preset_minimax"
const val WEB_SEARCH_TAVILY_CRED_ID = "web_search_tavily_api_key"
const val WEB_SEARCH_EXA_CRED_ID = "web_search_exa_api_key"
const val WEB_SEARCH_FIRECRAWL_CRED_ID = "web_search_firecrawl_api_key"

const val DEFAULT_SYSTEM_PROMPT =
    "You are NexaChat, a thoughtful, accurate, and concise AI assistant. Format responses clearly using Markdown and well-annotated code blocks when appropriate. Answer in the user's language."
