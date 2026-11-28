package com.example.data.ai

import com.example.data.local.CompatibleProtocol
import com.example.data.local.ModelConfigEntity
import com.example.data.local.WEB_SEARCH_EXA_CRED_ID
import com.example.data.local.WEB_SEARCH_FIRECRAWL_CRED_ID
import com.example.data.local.WEB_SEARCH_TAVILY_CRED_ID
import com.example.data.security.CredentialStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

class AiProviderRouter(
    private val firebaseGeminiProvider: FirebaseGeminiProvider,
    private val openAiCompatibleProvider: OpenAiCompatibleProvider,
    private val anthropicMessagesProvider: AnthropicMessagesProvider,
    private val directGeminiRestProvider: DirectGeminiRestProvider,
    val webSearchService: WebSearchService,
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
        val primary = request.modelConfig
        val fallback = request.fallbackModelConfig?.takeIf {
            it.id != primary.id && isProviderConfigured(it)
        }

        val webBundle = resolveWebContext(request)

        val primaryReady = isProviderConfigured(primary)
        if (!primaryReady) {
            if (fallback != null) {
                streamSingleProvider(
                    request.copy(
                        modelConfig = fallback,
                        fallbackModelConfig = null,
                        webSearchContext = webBundle
                    )
                ).collect { emit(it) }
            } else {
                emit(AiStreamEvent.Error(UnconfiguredProviderException(primary.displayName)))
            }
            return@flow
        }

        var emittedAnyToken = false
        var primaryError: Throwable? = null

        streamSingleProvider(request.copy(webSearchContext = webBundle)).collect { event ->
            when (event) {
                is AiStreamEvent.Token -> {
                    emittedAnyToken = true
                    emit(event)
                }
                is AiStreamEvent.GeneratedImage -> {
                    emittedAnyToken = true
                    emit(event)
                }
                is AiStreamEvent.Error -> {
                    if (!emittedAnyToken && fallback != null) {
                        primaryError = event.throwable
                    } else {
                        emit(event)
                    }
                }
                else -> emit(event)
            }
        }

        val err = primaryError
        if (err != null && fallback != null) {
            streamSingleProvider(
                request.copy(
                    modelConfig = fallback,
                    fallbackModelConfig = null,
                    webSearchContext = webBundle
                )
            ).collect { emit(it) }
        }
    }

    private fun streamSingleProvider(request: AiChatRequest): Flow<AiStreamEvent> {
        val protocol = request.modelConfig.resolvedProtocol()
        val apiKey = credentialStore.getApiKey(request.modelConfig.id)
        val enrichedRequest = request.copy(apiKey = apiKey)
        return delegateFor(protocol).streamChat(enrichedRequest)
    }

    private suspend fun resolveWebContext(request: AiChatRequest): WebSearchBundle? {
        if (!request.webSearchEnabled || request.imageGenerationMode) return null
        val protocol = request.modelConfig.resolvedProtocol()
        val hasUrl = Regex("https?://[^\\s)]+", RegexOption.IGNORE_CASE).containsMatchIn(request.userPrompt)
        val isNativeGemini = protocol == CompatibleProtocol.FIREBASE_AI_LOGIC ||
            protocol == CompatibleProtocol.GEMINI_API

        // Native Gemini uses Google Search grounding for general queries, unless scraping an explicit URL via Firecrawl
        if (isNativeGemini && !hasUrl) return null

        val searchConfig = WebSearchConfig(
            tavilyApiKey = credentialStore.getApiKey(WEB_SEARCH_TAVILY_CRED_ID),
            tavilyEnabled = request.tavilyEnabled,
            exaApiKey = credentialStore.getApiKey(WEB_SEARCH_EXA_CRED_ID),
            exaEnabled = request.exaEnabled,
            firecrawlApiKey = credentialStore.getApiKey(WEB_SEARCH_FIRECRAWL_CRED_ID),
            firecrawlEnabled = request.firecrawlEnabled
        )
        return webSearchService.search(request.userPrompt, searchConfig)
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
