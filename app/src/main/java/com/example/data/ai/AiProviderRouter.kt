package com.example.data.ai

import com.example.data.local.CompatibleProtocol
import com.example.data.local.ModelConfigEntity
import com.example.data.local.WEB_SEARCH_TAVILY_CRED_ID
import com.example.data.security.CredentialStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

class AiProviderRouter(
    private val firebaseGeminiProvider: FirebaseGeminiProvider,
    private val openAiCompatibleProvider: OpenAiCompatibleProvider,
    private val anthropicMessagesProvider: AnthropicMessagesProvider,
    private val directGeminiRestProvider: DirectGeminiRestProvider,
    private val webSearchService: WebSearchService,
    private val credentialStore: CredentialStore
) {

    fun isProviderConfigured(config: ModelConfigEntity): Boolean {
        val protocol = config.resolvedProtocol()
        return when (protocol) {
            CompatibleProtocol.FIREBASE_AI_LOGIC -> true
            CompatibleProtocol.GEMINI_API,
            CompatibleProtocol.ANTHROPIC_MESSAGES,
            CompatibleProtocol.OPENAI_CHAT_COMPLETIONS,
            CompatibleProtocol.OPENAI_RESPONSES -> {
                val isLocal = config.baseUrl.contains("localhost") ||
                    config.baseUrl.contains("127.0.0.1") ||
                    config.baseUrl.contains("10.0.2.2")
                isLocal || credentialStore.hasApiKey(config.id)
            }
        }
    }

    fun streamChat(request: AiChatRequest): Flow<AiStreamEvent> = flow {
        val config = request.modelConfig
        val protocol = config.resolvedProtocol()
        val apiKey = credentialStore.getApiKey(config.id)

        if (!isProviderConfigured(config)) {
            emit(AiStreamEvent.Error(UnconfiguredProviderException(config.displayName)))
            return@flow
        }

        val webBundle = if (request.webSearchEnabled && !request.imageGenerationMode &&
            protocol != CompatibleProtocol.FIREBASE_AI_LOGIC &&
            protocol != CompatibleProtocol.GEMINI_API
        ) {
            val tavilyKey = credentialStore.getApiKey(WEB_SEARCH_TAVILY_CRED_ID)
            webSearchService.search(request.userPrompt, tavilyKey)
        } else null

        val enrichedRequest = request.copy(
            apiKey = apiKey,
            webSearchContext = webBundle
        )

        emitAll(delegateFor(protocol).streamChat(enrichedRequest))
    }

    suspend fun testConnection(config: ModelConfigEntity, overrideApiKey: String? = null): Result<String> {
        val protocol = config.resolvedProtocol()
        val apiKey = overrideApiKey?.takeIf { it.isNotBlank() } ?: credentialStore.getApiKey(config.id)
        return delegateFor(protocol).testConnection(config, apiKey)
    }

    suspend fun fetchAvailableModels(config: ModelConfigEntity, overrideApiKey: String? = null): Result<List<String>> {
        val protocol = config.resolvedProtocol()
        val apiKey = overrideApiKey?.takeIf { it.isNotBlank() } ?: credentialStore.getApiKey(config.id)
        return delegateFor(protocol).fetchAvailableModels(config, apiKey)
    }

    private fun delegateFor(protocol: CompatibleProtocol): AiProvider = when (protocol) {
        CompatibleProtocol.FIREBASE_AI_LOGIC -> firebaseGeminiProvider
        CompatibleProtocol.GEMINI_API -> directGeminiRestProvider
        CompatibleProtocol.ANTHROPIC_MESSAGES -> anthropicMessagesProvider
        CompatibleProtocol.OPENAI_CHAT_COMPLETIONS,
        CompatibleProtocol.OPENAI_RESPONSES -> openAiCompatibleProvider
    }
}
