package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ai.WebSearchProviderType
import com.example.data.local.CompatibleProtocol
import com.example.data.local.ModelConfigEntity
import com.example.data.local.ProviderType
import com.example.data.local.WEB_SEARCH_EXA_CRED_ID
import com.example.data.local.WEB_SEARCH_FIRECRAWL_CRED_ID
import com.example.data.local.WEB_SEARCH_TAVILY_CRED_ID
import com.example.data.repository.ChatRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class ProviderListItem(
    val config: ModelConfigEntity,
    val isConfigured: Boolean,
    val maskedKey: String?
)

data class WebSearchProviderItem(
    val type: WebSearchProviderType,
    val isEnabled: Boolean,
    val isConfigured: Boolean,
    val maskedKey: String?
)

sealed interface ConnectionTestState {
    data object Idle : ConnectionTestState
    data class Testing(val providerId: String) : ConnectionTestState
    data class Success(val providerId: String, val message: String) : ConnectionTestState
    data class Failure(val providerId: String, val message: String) : ConnectionTestState
}

sealed interface WebSearchTestState {
    data object Idle : WebSearchTestState
    data class Testing(val provider: WebSearchProviderType) : WebSearchTestState
    data class Success(val provider: WebSearchProviderType, val message: String) : WebSearchTestState
    data class Failure(val provider: WebSearchProviderType, val message: String) : WebSearchTestState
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

    private val _searchTestState = MutableStateFlow<WebSearchTestState>(WebSearchTestState.Idle)
    val searchTestState: StateFlow<WebSearchTestState> = _searchTestState.asStateFlow()

    private val _fetchState = MutableStateFlow<ModelFetchState>(ModelFetchState.Idle)
    val fetchState: StateFlow<ModelFetchState> = _fetchState.asStateFlow()

    private val _fetchedModelsById = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    val fetchedModelsById: StateFlow<Map<String, List<String>>> = _fetchedModelsById.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val fallbackProviderId: StateFlow<String?> = repository.observePreferences()
        .map { it.fallbackProviderId }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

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

    val webSearchProviders: StateFlow<List<WebSearchProviderItem>> = combine(
        repository.observePreferences(),
        refreshTick
    ) { prefs, _ ->
        listOf(
            WebSearchProviderItem(
                type = WebSearchProviderType.TAVILY,
                isEnabled = prefs.tavilyEnabled,
                isConfigured = repository.credentialStore.hasApiKey(WEB_SEARCH_TAVILY_CRED_ID),
                maskedKey = repository.credentialStore.maskedKey(WEB_SEARCH_TAVILY_CRED_ID)
            ),
            WebSearchProviderItem(
                type = WebSearchProviderType.EXA,
                isEnabled = prefs.exaEnabled,
                isConfigured = repository.credentialStore.hasApiKey(WEB_SEARCH_EXA_CRED_ID),
                maskedKey = repository.credentialStore.maskedKey(WEB_SEARCH_EXA_CRED_ID)
            ),
            WebSearchProviderItem(
                type = WebSearchProviderType.FIRECRAWL,
                isEnabled = prefs.firecrawlEnabled,
                isConfigured = repository.credentialStore.hasApiKey(WEB_SEARCH_FIRECRAWL_CRED_ID),
                maskedKey = repository.credentialStore.maskedKey(WEB_SEARCH_FIRECRAWL_CRED_ID)
            )
        )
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
        saveSearchProviderKey(WebSearchProviderType.TAVILY, key)
    }

    fun saveSearchProviderKey(provider: WebSearchProviderType, key: String) {
        val credId = credIdFor(provider)
        val trimmed = key.trim()
        if (trimmed.isEmpty()) {
            repository.credentialStore.deleteApiKey(credId)
            _statusMessage.value = "API Key ${provider.displayName} dihapus."
        } else {
            repository.credentialStore.saveApiKey(credId, trimmed)
            _statusMessage.value = "API Key ${provider.displayName} disimpan."
        }
        refreshTick.value += 1
    }

    fun clearSearchProviderKey(provider: WebSearchProviderType) {
        repository.credentialStore.deleteApiKey(credIdFor(provider))
        refreshTick.value += 1
        _statusMessage.value = "API Key ${provider.displayName} dihapus."
    }

    fun setSearchProviderEnabled(provider: WebSearchProviderType, enabled: Boolean) {
        viewModelScope.launch {
            repository.setWebSearchProviderEnabled(provider, enabled)
            refreshTick.value += 1
        }
    }

    fun testSearchProviderConnection(provider: WebSearchProviderType, overrideApiKey: String? = null) {
        viewModelScope.launch {
            val keyToUse = overrideApiKey?.trim()?.takeIf { it.isNotEmpty() }
                ?: repository.credentialStore.getApiKey(credIdFor(provider))
                .orEmpty()
            if (keyToUse.isEmpty()) {
                _searchTestState.value = WebSearchTestState.Failure(
                    provider,
                    "Masukkan API Key ${provider.displayName} terlebih dahulu."
                )
                return@launch
            }
            _searchTestState.value = WebSearchTestState.Testing(provider)
            repository.router.webSearchService.testConnection(provider, keyToUse)
                .onSuccess { msg ->
                    _searchTestState.value = WebSearchTestState.Success(provider, msg)
                }
                .onFailure { err ->
                    _searchTestState.value = WebSearchTestState.Failure(
                        provider,
                        err.localizedMessage ?: "Gagal terhubung ke ${provider.displayName}."
                    )
                }
        }
    }

    private fun credIdFor(provider: WebSearchProviderType): String = when (provider) {
        WebSearchProviderType.TAVILY -> WEB_SEARCH_TAVILY_CRED_ID
        WebSearchProviderType.EXA -> WEB_SEARCH_EXA_CRED_ID
        WebSearchProviderType.FIRECRAWL -> WEB_SEARCH_FIRECRAWL_CRED_ID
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
