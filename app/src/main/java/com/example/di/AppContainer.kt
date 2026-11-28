package com.example.di

import android.content.Context
import com.example.data.ai.AiProviderRouter
import com.example.data.ai.AnthropicMessagesProvider
import com.example.data.ai.DirectGeminiRestProvider
import com.example.data.ai.FirebaseGeminiProvider
import com.example.data.ai.OpenAiCompatibleProvider
import com.example.data.ai.WebSearchService
import com.example.data.auth.AuthManager
import com.example.data.local.NexaDatabase
import com.example.data.repository.ChatRepository
import com.example.data.security.AndroidKeystoreCredentialStore
import com.example.data.util.MediaAttachmentProcessor
import com.example.data.util.NetworkMonitor
import com.example.data.util.SkillImporter
import com.example.data.util.VoiceAndSpeechManager

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: NexaDatabase by lazy { NexaDatabase.getInstance(appContext) }
    val credentialStore by lazy { AndroidKeystoreCredentialStore(appContext) }
    val mediaProcessor by lazy { MediaAttachmentProcessor(appContext) }
    val skillImporter by lazy { SkillImporter(appContext) }
    val networkMonitor by lazy { NetworkMonitor(appContext) }
    val voiceAndSpeechManager by lazy { VoiceAndSpeechManager(appContext) }
    val webSearchService by lazy { WebSearchService() }
    val authManager by lazy { AuthManager() }

    val aiRouter: AiProviderRouter by lazy {
        AiProviderRouter(
            firebaseGeminiProvider = FirebaseGeminiProvider(mediaProcessor),
            openAiCompatibleProvider = OpenAiCompatibleProvider(mediaProcessor),
            anthropicMessagesProvider = AnthropicMessagesProvider(mediaProcessor),
            directGeminiRestProvider = DirectGeminiRestProvider(mediaProcessor),
            webSearchService = webSearchService,
            credentialStore = credentialStore
        )
    }

    val chatRepository: ChatRepository by lazy {
        ChatRepository(
            conversationDao = database.conversationDao(),
            messageDao = database.messageDao(),
            modelConfigDao = database.modelConfigDao(),
            userPreferenceDao = database.userPreferenceDao(),
            chatMetadataDao = database.chatMetadataDao(),
            skillDao = database.skillDao(),
            credentialStore = credentialStore,
            mediaProcessor = mediaProcessor,
            router = aiRouter
        )
    }

    fun release() {
        networkMonitor.release()
        voiceAndSpeechManager.shutdown()
        authManager.stopObserving()
    }
}
