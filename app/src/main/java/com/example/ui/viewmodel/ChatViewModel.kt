package com.example.ui.viewmodel

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ai.AiStreamEvent
import com.example.data.ai.UnconfiguredProviderException
import com.example.data.ai.WebSearchProviderType
import com.example.data.local.AttachmentRef
import com.example.data.local.ConversationEntity
import com.example.data.local.MessageEntity
import com.example.data.local.MessageStatus
import com.example.data.local.ModelConfigEntity
import com.example.data.local.SkillEntity
import com.example.data.local.UserPreferenceEntity
import com.example.data.local.WEB_SEARCH_EXA_CRED_ID
import com.example.data.local.WEB_SEARCH_FIRECRAWL_CRED_ID
import com.example.data.local.WEB_SEARCH_TAVILY_CRED_ID
import com.example.data.local.WebSourceRef
import com.example.data.repository.ChatRepository
import com.example.data.util.NetworkMonitor
import com.example.data.util.VoiceAndSpeechManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class StreamingOverlay(
    val messageId: String,
    val content: String,
    val sources: List<WebSourceRef> = emptyList()
)

sealed interface ChatUiEvent {
    data class ShowMessage(val text: String) : ChatUiEvent
    data object OpenProvidersSetup : ChatUiEvent
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val repository: ChatRepository,
    private val networkMonitor: NetworkMonitor,
    private val speechManager: VoiceAndSpeechManager
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _conversationLimit = MutableStateFlow(CONVERSATION_PAGE_SIZE)
    private val _messageLimit = MutableStateFlow(MESSAGE_PAGE_SIZE)

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _pendingAttachments = MutableStateFlow<List<AttachmentRef>>(emptyList())
    val pendingAttachments: StateFlow<List<AttachmentRef>> = _pendingAttachments.asStateFlow()

    private val _isProcessingAttachment = MutableStateFlow(false)
    val isProcessingAttachment: StateFlow<Boolean> = _isProcessingAttachment.asStateFlow()

    private val _imageGenerationMode = MutableStateFlow(false)
    val imageGenerationMode: StateFlow<Boolean> = _imageGenerationMode.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _streamingOverlay = MutableStateFlow<StreamingOverlay?>(null)
    val streamingOverlay: StateFlow<StreamingOverlay?> = _streamingOverlay.asStateFlow()

    private val _events = MutableSharedFlow<ChatUiEvent>()
    val events: SharedFlow<ChatUiEvent> = _events.asSharedFlow()

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline
    val speakingMessageId: StateFlow<String?> = speechManager.speakingMessageId

    val preferences: StateFlow<UserPreferenceEntity> = repository.observePreferences()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferenceEntity())

    val allModels: StateFlow<List<ModelConfigEntity>> = repository.observeAllModels()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeModel: StateFlow<ModelConfigEntity?> = repository.observeActiveModel()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val skills: StateFlow<List<SkillEntity>> = repository.observeAllSkills()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun hasSearchApiKey(provider: WebSearchProviderType): Boolean = when (provider) {
        WebSearchProviderType.TAVILY -> repository.credentialStore.hasApiKey(WEB_SEARCH_TAVILY_CRED_ID)
        WebSearchProviderType.EXA -> repository.credentialStore.hasApiKey(WEB_SEARCH_EXA_CRED_ID)
        WebSearchProviderType.FIRECRAWL -> repository.credentialStore.hasApiKey(WEB_SEARCH_FIRECRAWL_CRED_ID)
    }

    val totalConversationCount: StateFlow<Int> = repository.observeTotalConversationCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val conversations: StateFlow<List<ConversationEntity>> = combine(
        _searchQuery.debounce(180),
        _conversationLimit
    ) { query, limit -> query to limit }
        .flatMapLatest { (query, limit) -> repository.observeConversations(query, limit) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeConversation: StateFlow<ConversationEntity?> = _activeConversationId
        .flatMapLatest { id -> if (id == null) flowOf(null) else repository.observeConversation(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val totalMessageCount: StateFlow<Int> = _activeConversationId
        .flatMapLatest { id -> if (id == null) flowOf(0) else repository.observeMessageCount(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val totalMessageCountAll: StateFlow<Int> = repository.observeTotalMessageCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val totalTokensEstimated: StateFlow<Int> = repository.observeTotalTokensEstimated()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val mediaMessages: StateFlow<List<MessageEntity>> = repository.observeMediaMessages()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val messages: StateFlow<List<MessageEntity>> = combine(
        _activeConversationId,
        _messageLimit
    ) { id, limit -> id to limit }
        .flatMapLatest { (id, limit) ->
            if (id == null) flowOf(emptyList()) else repository.observeMessages(id, limit)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var activeGenerationJob: Job? = null

    init {
        viewModelScope.launch {
            repository.ensureInitialized()
        }
    }

    fun isModelConfigured(model: ModelConfigEntity): Boolean =
        repository.router.isProviderConfigured(model)

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun loadMoreConversations() {
        _conversationLimit.value += CONVERSATION_PAGE_SIZE
    }

    fun loadMoreMessages() {
        _messageLimit.value += MESSAGE_PAGE_SIZE
    }

    fun startNewChat() {
        stopGeneration()
        _activeConversationId.value = null
        _messageLimit.value = MESSAGE_PAGE_SIZE
        _pendingAttachments.value = emptyList()
    }

    fun selectConversation(conversationId: String) {
        if (_activeConversationId.value == conversationId) return
        stopGeneration()
        _activeConversationId.value = conversationId
        _messageLimit.value = MESSAGE_PAGE_SIZE
        _pendingAttachments.value = emptyList()
    }

    fun startProjectChat(title: String, systemPrompt: String) {
        stopGeneration()
        viewModelScope.launch {
            val convo = repository.createProjectConversation(title, systemPrompt)
            _activeConversationId.value = convo.id
            _messageLimit.value = MESSAGE_PAGE_SIZE
            _pendingAttachments.value = emptyList()
        }
    }

    fun renameConversation(id: String, newTitle: String) {
        viewModelScope.launch {
            repository.renameConversation(id, newTitle)
        }
    }

    fun togglePin(id: String, pinned: Boolean) {
        viewModelScope.launch {
            repository.setConversationPinned(id, pinned)
        }
    }

    fun deleteConversation(id: String) {
        viewModelScope.launch {
            if (_activeConversationId.value == id) {
                stopGeneration()
                _activeConversationId.value = null
            }
            repository.deleteConversation(id)
        }
    }

    fun selectModel(modelId: String) {
        viewModelScope.launch {
            repository.setActiveModel(modelId, _activeConversationId.value)
            val chosen = allModels.value.firstOrNull { it.id == modelId }
            if (chosen != null) {
                _imageGenerationMode.value = chosen.supportsImageGen
                if (!repository.router.isProviderConfigured(chosen)) {
                    _events.emit(
                        ChatUiEvent.ShowMessage("${chosen.displayName} memerlukan API Key. Buka AI Providers untuk mengaturnya.")
                    )
                }
            }
        }
    }

    fun toggleWebSearch() {
        viewModelScope.launch {
            repository.setWebSearchEnabled(!preferences.value.webSearchEnabled)
        }
    }

    fun toggleReasoningMode() {
        viewModelScope.launch {
            repository.setReasoningModeEnabled(!preferences.value.reasoningModeEnabled)
        }
    }

    fun toggleSkillEnabled(skillId: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.setSkillEnabled(skillId, enabled)
        }
    }

    fun toggleImageGenerationMode() {
        _imageGenerationMode.value = !_imageGenerationMode.value
    }

    fun updateConversationSystemPrompt(prompt: String?) {
        val convoId = _activeConversationId.value ?: return
        viewModelScope.launch {
            repository.updateConversationSystemPrompt(convoId, prompt)
            _events.emit(ChatUiEvent.ShowMessage("System prompt percakapan diperbarui."))
        }
    }

    fun addImageUri(uri: Uri) {
        viewModelScope.launch {
            _isProcessingAttachment.value = true
            repository.mediaProcessor.processPickedImage(uri)
                .onSuccess { ref ->
                    _pendingAttachments.value = (_pendingAttachments.value + ref).take(4)
                }
                .onFailure { err ->
                    _events.emit(ChatUiEvent.ShowMessage(err.localizedMessage ?: "Gagal memproses gambar."))
                }
            _isProcessingAttachment.value = false
        }
    }

    fun addDocumentUri(uri: Uri) {
        viewModelScope.launch {
            _isProcessingAttachment.value = true
            repository.mediaProcessor.processPickedDocument(uri)
                .onSuccess { ref ->
                    _pendingAttachments.value = (_pendingAttachments.value + ref).take(4)
                }
                .onFailure { err ->
                    _events.emit(ChatUiEvent.ShowMessage(err.localizedMessage ?: "Gagal membaca dokumen."))
                }
            _isProcessingAttachment.value = false
        }
    }

    fun removePendingAttachment(attachmentId: String) {
        _pendingAttachments.value = _pendingAttachments.value.filterNot { it.id == attachmentId }
    }

    fun sendMessage(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        val attachments = _pendingAttachments.value
        if (prompt.isBlank() && attachments.isEmpty()) return
        if (_isGenerating.value) return

        if (!networkMonitor.refresh()) {
            viewModelScope.launch {
                _events.emit(ChatUiEvent.ShowMessage("Tidak ada koneksi internet. Periksa jaringan Anda."))
            }
            return
        }

        _pendingAttachments.value = emptyList()
        activeGenerationJob = viewModelScope.launch {
            val model = repository.getActiveModelOrDefault()
            val turn = repository.prepareNewTurn(
                conversationId = _activeConversationId.value,
                userText = prompt.ifBlank { "Analisis lampiran berikut." },
                attachments = attachments,
                model = model
            )
            _activeConversationId.value = turn.conversation.id
            executeTurnStream(turn, model)
        }
    }

    fun regenerate(assistantMessageId: String) {
        val convoId = _activeConversationId.value ?: return
        if (_isGenerating.value) return

        if (!networkMonitor.refresh()) {
            viewModelScope.launch {
                _events.emit(ChatUiEvent.ShowMessage("Tidak ada koneksi internet."))
            }
            return
        }

        activeGenerationJob = viewModelScope.launch {
            val model = repository.getActiveModelOrDefault()
            val turn = repository.prepareRegenerateTurn(
                conversationId = convoId,
                targetAssistantMessageId = assistantMessageId,
                model = model
            ) ?: return@launch
            executeTurnStream(turn, model)
        }
    }

    fun stopGeneration() {
        val job = activeGenerationJob ?: return
        activeGenerationJob = null
        job.cancel()
    }

    fun toggleSpeak(messageId: String, content: String) {
        speechManager.setSpeechRate(preferences.value.ttsSpeechRate)
        speechManager.toggleSpeak(messageId, content)
    }

    fun stopSpeaking() {
        speechManager.stopSpeaking()
    }

    fun isSpeechRecognitionAvailable(): Boolean = speechManager.isSpeechRecognitionAvailable()
    fun createSpeechIntent() = speechManager.createSpeechRecognizerIntent()

    private suspend fun executeTurnStream(
        turn: ChatRepository.PreparedTurn,
        model: ModelConfigEntity
    ) {
        _isGenerating.value = true
        val msgId = turn.assistantMessage.id
        val convoId = turn.conversation.id
        val textBuffer = StringBuilder()
        var sources: List<WebSourceRef> = emptyList()
        var generatedImagePath: String? = null
        var lastDbFlush = 0L

        _streamingOverlay.value = StreamingOverlay(messageId = msgId, content = "")

        try {
            val request = repository.buildAiRequest(
                turn = turn,
                model = model,
                imageGenerationMode = _imageGenerationMode.value || model.supportsImageGen,
                reasoningModeOverride = preferences.value.reasoningModeEnabled
            )

            var terminalError: Throwable? = null

            repository.streamTurn(request).collect { event ->
                when (event) {
                    is AiStreamEvent.Token -> {
                        textBuffer.append(event.text)
                        val current = textBuffer.toString()
                        _streamingOverlay.value = StreamingOverlay(
                            messageId = msgId,
                            content = current,
                            sources = sources
                        )
                        val now = System.currentTimeMillis()
                        if (now - lastDbFlush >= 350L) {
                            lastDbFlush = now
                            repository.persistAssistantProgress(
                                conversationId = convoId,
                                messageId = msgId,
                                content = current,
                                status = MessageStatus.STREAMING,
                                generatedImagePath = generatedImagePath,
                                sources = sources,
                                errorMessage = null
                            )
                        }
                    }
                    is AiStreamEvent.Sources -> {
                        sources = event.sources
                        _streamingOverlay.value = StreamingOverlay(
                            messageId = msgId,
                            content = textBuffer.toString(),
                            sources = sources
                        )
                    }
                    is AiStreamEvent.GeneratedImage -> {
                        generatedImagePath = repository.saveGeneratedImage(event.bitmap)
                        if (textBuffer.isEmpty() && event.caption.isNotBlank()) {
                            textBuffer.append(event.caption)
                        }
                    }
                    is AiStreamEvent.Error -> {
                        terminalError = event.throwable
                    }
                    AiStreamEvent.Completed -> Unit
                }
            }

            val err = terminalError
            if (err != null) {
                if (err is UnconfiguredProviderException) {
                    _events.emit(ChatUiEvent.OpenProvidersSetup)
                }
                repository.persistAssistantProgress(
                    conversationId = convoId,
                    messageId = msgId,
                    content = textBuffer.toString(),
                    status = MessageStatus.ERROR,
                    generatedImagePath = generatedImagePath,
                    sources = sources,
                    errorMessage = err.localizedMessage ?: "Gagal menghasilkan respons."
                )
            } else {
                val finalContent = textBuffer.toString()
                repository.persistAssistantProgress(
                    conversationId = convoId,
                    messageId = msgId,
                    content = finalContent,
                    status = MessageStatus.COMPLETED,
                    generatedImagePath = generatedImagePath,
                    sources = sources,
                    errorMessage = null
                )
                if (preferences.value.ttsAutoSpeak && finalContent.isNotBlank()) {
                    speechManager.setSpeechRate(preferences.value.ttsSpeechRate)
                    speechManager.toggleSpeak(msgId, finalContent)
                }
            }
        } catch (e: CancellationException) {
            Log.d(TAG, "Generation cancelled by user")
            val partial = textBuffer.toString()
            repository.persistAssistantProgress(
                conversationId = convoId,
                messageId = msgId,
                content = partial,
                status = if (partial.isNotBlank()) MessageStatus.STOPPED else MessageStatus.ERROR,
                generatedImagePath = generatedImagePath,
                sources = sources,
                errorMessage = if (partial.isBlank()) "Generasi dihentikan oleh pengguna." else null
            )
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected generation error", e)
            repository.persistAssistantProgress(
                conversationId = convoId,
                messageId = msgId,
                content = textBuffer.toString(),
                status = MessageStatus.ERROR,
                generatedImagePath = generatedImagePath,
                sources = sources,
                errorMessage = e.localizedMessage ?: "Terjadi kesalahan tidak terduga."
            )
        } finally {
            _streamingOverlay.value = null
            _isGenerating.value = false
            activeGenerationJob = null
        }
    }

    override fun onCleared() {
        super.onCleared()
        activeGenerationJob?.cancel()
        speechManager.stopSpeaking()
    }

    companion object {
        private const val TAG = "ChatViewModel"
        const val CONVERSATION_PAGE_SIZE = 25
        const val MESSAGE_PAGE_SIZE = 40

        fun provideFactory(
            repository: ChatRepository,
            networkMonitor: NetworkMonitor,
            speechManager: VoiceAndSpeechManager
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                ChatViewModel(repository, networkMonitor, speechManager)
            }
        }
    }
}
