package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.CompatibleProtocol
import com.example.data.local.ModelConfigEntity
import com.example.data.local.ProviderType
import com.example.data.local.WEB_SEARCH_TAVILY_CRED_ID
import com.example.data.repository.ChatRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class ProviderListItem(
    val config: ModelConfigEntity,
    val isConfigured: Boolean,
    val maskedKey: String?
)

sealed interface ConnectionTestState {
    data object Idle : ConnectionTestState
    data class Testing(val providerId: String) : ConnectionTestState
    data class Success(val providerId: String, val message: String) : ConnectionTestState
    data class Failure(val providerId: String, val message: String) : ConnectionTestState
}

sealed interface ModelFetchState {
    data object Idle : ModelFetchState
    data class Loading(val providerId: String) : ModelFetchState
    data class Loaded(val providerId: String, val models: List<String>) : ModelFetchState
    data class Error(val providerId: String, val message: String) : ModelFetchState
}

class ProvidersViewModel(
    private val repository: ChatRepository
) : ViewModel() {

    private val refreshTick = MutableStateFlow(0)

    private val _testState = MutableStateFlow<ConnectionTestState>(ConnectionTestState.Idle)
    val testState: StateFlow<ConnectionTestState> = _testState.asStateFlow()

    private val _fetchState = MutableStateFlow<ModelFetchState>(ModelFetchState.Idle)
    val fetchState: StateFlow<ModelFetchState> = _fetchState.asStateFlow()

    private val _fetchedModelsById = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    val fetchedModelsById: StateFlow<Map<String, List<String>>> = _fetchedModelsById.asStateFlow()

    private val _tavilyMaskedKey = MutableStateFlow(repository.credentialStore.maskedKey(WEB_SEARCH_TAVILY_CRED_ID))
    val tavilyMaskedKey: StateFlow<String?> = _tavilyMaskedKey.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val providers: StateFlow<List<ProviderListItem>> = combine(
        repository.observeAllModels(),
        refreshTick
    ) { list, _ ->
        list.map { model ->
            ProviderListItem(
                config = model,
                isConfigured = repository.router.isProviderConfigured(model),
                maskedKey = repository.credentialStore.maskedKey(model.id)
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            repository.ensureInitialized()
        }
    }

    fun saveProviderConfig(
        existing: ModelConfigEntity,
        displayName: String,
        baseUrl: String,
        modelId: String,
        protocol: CompatibleProtocol,
        newApiKey: String?,
        supportsVision: Boolean,
        supportsStreaming: Boolean
    ) {
        viewModelScope.launch {
            val updated = existing.copy(
                displayName = displayName.trim().ifBlank { existing.displayName },
                baseUrl = baseUrl.trim().ifBlank { existing.baseUrl },
                modelId = modelId.trim().ifBlank { existing.modelId },
                protocol = protocol.name,
                supportsVision = supportsVision,
                supportsStreaming = supportsStreaming
            )
            repository.saveModelConfig(updated, newApiKey)
            refreshTick.value += 1
            _statusMessage.value = "${updated.displayName} tersimpan."
        }
    }

    fun addCustomProvider(
        displayName: String,
        protocol: CompatibleProtocol,
        baseUrl: String,
        modelId: String,
        apiKey: String,
        supportsVision: Boolean = true
    ) {
        viewModelScope.launch {
            val entity = ModelConfigEntity(
                id = "custom_${UUID.randomUUID()}",
                providerType = ProviderType.OPENAI_COMPATIBLE.name,
                displayName = displayName.trim().ifBlank { "Custom Provider" },
                baseUrl = baseUrl.trim().ifBlank { "https://api.openai.com/v1" },
                modelId = modelId.trim().ifBlank { "gpt-4o-mini" },
                protocol = protocol.name,
                supportsVision = supportsVision,
                supportsStreaming = true,
                supportsImageGen = false,
                supportsWebSearch = true,
                isActive = false,
                isBuiltIn = false,
                createdAt = System.currentTimeMillis()
            )
            repository.saveModelConfig(entity, apiKey.takeIf { it.isNotBlank() })
            refreshTick.value += 1
            _statusMessage.value = "${entity.displayName} ditambahkan."
        }
    }

    fun setActiveProvider(providerId: String) {
        viewModelScope.launch {
            repository.setActiveModel(providerId, null)
            refreshTick.value += 1
        }
    }

    fun deleteCustomProvider(providerId: String) {
        viewModelScope.launch {
            repository.deleteCustomModel(providerId)
            refreshTick.value += 1
            _statusMessage.value = "Custom provider dihapus."
        }
    }

    fun saveTavilyKey(key: String) {
        if (key.isBlank()) {
            repository.credentialStore.deleteApiKey(WEB_SEARCH_TAVILY_CRED_ID)
        } else {
            repository.credentialStore.saveApiKey(WEB_SEARCH_TAVILY_CRED_ID, key.trim())
        }
        _tavilyMaskedKey.value = repository.credentialStore.maskedKey(WEB_SEARCH_TAVILY_CRED_ID)
    }

    fun testConnection(
        model: ModelConfigEntity,
        overrideBaseUrl: String? = null,
        overrideModelId: String? = null,
        overrideProtocol: CompatibleProtocol? = null,
        overrideApiKey: String? = null
    ) {
        viewModelScope.launch {
            val candidate = model.copy(
                baseUrl = overrideBaseUrl?.trim()?.ifBlank { model.baseUrl } ?: model.baseUrl,
                modelId = overrideModelId?.trim()?.ifBlank { model.modelId } ?: model.modelId,
                protocol = overrideProtocol?.name ?: model.protocol
            )
            _testState.value = ConnectionTestState.Testing(model.id)
            repository.router.testConnection(candidate, overrideApiKey)
                .onSuccess { msg ->
                    _testState.value = ConnectionTestState.Success(model.id, msg)
                }
                .onFailure { err ->
                    _testState.value = ConnectionTestState.Failure(
                        model.id,
                        err.localizedMessage ?: "Koneksi gagal."
                    )
                }
        }
    }

    fun fetchAvailableModels(
        model: ModelConfigEntity,
        overrideBaseUrl: String? = null,
        overrideProtocol: CompatibleProtocol? = null,
        overrideApiKey: String? = null
    ) {
        viewModelScope.launch {
            val candidate = model.copy(
                baseUrl = overrideBaseUrl?.trim()?.ifBlank { model.baseUrl } ?: model.baseUrl,
                protocol = overrideProtocol?.name ?: model.protocol
            )
            _fetchState.value = ModelFetchState.Loading(model.id)
            repository.router.fetchAvailableModels(candidate, overrideApiKey)
                .onSuccess { list ->
                    _fetchedModelsById.value = _fetchedModelsById.value + (model.id to list)
                    _fetchState.value = ModelFetchState.Loaded(model.id, list)
                }
                .onFailure { err ->
                    _fetchState.value = ModelFetchState.Error(
                        model.id,
                        err.localizedMessage ?: "Gagal mengambil daftar model."
                    )
                }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun clearTestState() {
        _testState.value = ConnectionTestState.Idle
    }

    companion object {
        const val CUSTOM_DRAFT_ID = "custom_provider_draft"

        fun provideFactory(repository: ChatRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { ProvidersViewModel(repository) }
        }
    }
}
