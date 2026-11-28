package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Web
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ai.WebSearchProviderType
import com.example.data.local.CompatibleProtocol
import com.example.data.local.ModelConfigEntity
import com.example.data.local.ProviderType
import com.example.ui.components.NeumorphicFloatingCard
import com.example.ui.components.NeumorphicInsetContainer
import com.example.ui.components.NeumorphicRaisedButton
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.ui.viewmodel.ConnectionTestState
import com.example.ui.viewmodel.ProvidersViewModel
import com.example.ui.viewmodel.WebSearchProviderItem
import com.example.ui.viewmodel.WebSearchTestState

private enum class ProviderFilter(val label: String) {
    ALL("Semua Provider"),
    CONFIGURED("Siap Digunakan"),
    CUSTOM("Custom Provider")
}

private const val CUSTOM_PROVIDER_CARD_ID = "__custom_provider_card__"
private fun searchCardId(type: WebSearchProviderType) = "__search_${type.id}__"

@Composable
fun ProvidersScreen(
    viewModel: ProvidersViewModel,
    onBack: () -> Unit,
    showBackArrow: Boolean = true
) {
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val fallbackProviderId by viewModel.fallbackProviderId.collectAsStateWithLifecycle()
    val webSearchProviders by viewModel.webSearchProviders.collectAsStateWithLifecycle()
    val testState by viewModel.testState.collectAsStateWithLifecycle()
    val searchTestState by viewModel.searchTestState.collectAsStateWithLifecycle()
    val fetchState by viewModel.fetchState.collectAsStateWithLifecycle()
    val fetchedModelsById by viewModel.fetchedModelsById.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    // Single-open accordion state: strictly one card open at a time, all default collapsed
    var expandedCardId by remember { mutableStateOf<String?>(null) }
    var selectedFilter by remember { mutableStateOf(ProviderFilter.ALL) }
    var filterDropdownExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
    }

    val filteredProviders = remember(providers, selectedFilter) {
        when (selectedFilter) {
            ProviderFilter.ALL -> providers
            ProviderFilter.CONFIGURED -> providers.filter { it.isConfigured }
            ProviderFilter.CUSTOM -> providers.filter { !it.config.isBuiltIn }
        }
    }

    Scaffold(
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding()
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (showBackArrow) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("providers_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali")
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AI Providers",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Kelola LLM, model, web search & API Key terenkripsi",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Minimalist Filter Trigger (In-tree overlay below)
                val filterArrowRotation by animateFloatAsState(
                    targetValue = if (filterDropdownExpanded) 180f else 0f,
                    animationSpec = tween(180),
                    label = "filter_arrow"
                )
                NeumorphicInsetContainer(
                    cornerRadius = 14.dp,
                    isFocused = filterDropdownExpanded,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { filterDropdownExpanded = !filterDropdownExpanded }
                        .testTag("provider_filter_dropdown")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = selectedFilter.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Filter provider",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(16.dp)
                                .rotate(filterArrowRotation)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 76.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .testTag("providers_lazy_list")
            ) {
                item(key = "keystore_notice") {
                    NeumorphicFloatingCard(
                        elevated = false,
                        cornerRadius = 18.dp,
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = "API Key dienkripsi via Android Keystore AES-256-GCM. Ketuk provider mana saja untuk membuka pengaturannya.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Expandable Accordion for each LLM provider (strictly one open at a time)
                items(filteredProviders, key = { it.config.id }) { item ->
                    val expanded = expandedCardId == item.config.id
                    ProviderAccordionCard(
                        item = item,
                        isExpanded = expanded,
                        isFallback = fallbackProviderId == item.config.id,
                        fetchedModels = fetchedModelsById[item.config.id].orEmpty(),
                        testState = testState,
                        fetchState = fetchState,
                        onToggleExpand = {
                            filterDropdownExpanded = false
                            expandedCardId = if (expanded) null else item.config.id
                        },
                        onActivate = { viewModel.setActiveProvider(item.config.id) },
                        onTest = { baseUrl, modelId, protocol, apiKey ->
                            viewModel.testConnection(
                                model = item.config,
                                overrideBaseUrl = baseUrl,
                                overrideModelId = modelId,
                                overrideProtocol = protocol,
                                overrideApiKey = apiKey
                            )
                        },
                        onFetchModels = { baseUrl, protocol, apiKey ->
                            viewModel.fetchAvailableModels(
                                model = item.config,
                                overrideBaseUrl = baseUrl,
                                overrideProtocol = protocol,
                                overrideApiKey = apiKey
                            )
                        },
                        onSave = { name, baseUrl, modelId, protocol, apiKey, vision, streaming ->
                            viewModel.saveProviderConfig(
                                existing = item.config,
                                displayName = name,
                                baseUrl = baseUrl,
                                modelId = modelId,
                                protocol = protocol,
                                newApiKey = apiKey,
                                supportsVision = vision,
                                supportsStreaming = streaming
                            )
                        },
                        onDelete = if (!item.config.isBuiltIn) {
                            {
                                if (expandedCardId == item.config.id) expandedCardId = null
                                viewModel.deleteCustomProvider(item.config.id)
                            }
                        } else null
                    )
                }

                // Expandable Custom Provider Form (Default Collapsed, Single-Open)
                item(key = "custom_provider_accordion") {
                    val customExpanded = expandedCardId == CUSTOM_PROVIDER_CARD_ID
                    CustomProviderAccordion(
                        expanded = customExpanded,
                        onToggleExpand = {
                            filterDropdownExpanded = false
                            expandedCardId = if (customExpanded) null else CUSTOM_PROVIDER_CARD_ID
                        },
                        fetchedModels = fetchedModelsById[ProvidersViewModel.CUSTOM_DRAFT_ID].orEmpty(),
                        testState = testState,
                        fetchState = fetchState,
                        onFetchModels = { baseUrl, protocol, apiKey ->
                            val draft = ModelConfigEntity(
                                id = ProvidersViewModel.CUSTOM_DRAFT_ID,
                                providerType = ProviderType.OPENAI_COMPATIBLE.name,
                                displayName = "Custom Provider",
                                baseUrl = baseUrl,
                                modelId = "",
                                protocol = protocol.name,
                                createdAt = 0L
                            )
                            viewModel.fetchAvailableModels(draft, baseUrl, protocol, apiKey)
                        },
                        onTestConnection = { name, baseUrl, modelId, protocol, apiKey ->
                            val draft = ModelConfigEntity(
                                id = ProvidersViewModel.CUSTOM_DRAFT_ID,
                                providerType = ProviderType.OPENAI_COMPATIBLE.name,
                                displayName = name.ifBlank { "Custom Provider" },
                                baseUrl = baseUrl,
                                modelId = modelId,
                                protocol = protocol.name,
                                createdAt = 0L
                            )
                            viewModel.testConnection(draft, baseUrl, modelId, protocol, apiKey)
                        },
                        onSaveCustom = { name, baseUrl, modelId, protocol, apiKey, vision ->
                            viewModel.addCustomProvider(
                                displayName = name,
                                protocol = protocol,
                                baseUrl = baseUrl,
                                modelId = modelId,
                                apiKey = apiKey,
                                supportsVision = vision
                            )
                            expandedCardId = null
                        }
                    )
                }

                // Multi Web Search Providers Header
                item(key = "web_search_header") {
                    Column(
                        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Web Search & Crawling Providers",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Routing otomatis: Exa untuk riset semantik, Firecrawl untuk scraping URL, Tavily untuk web umum.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                items(webSearchProviders, key = { searchCardId(it.type) }) { searchItem ->
                    val cardId = searchCardId(searchItem.type)
                    val isExpanded = expandedCardId == cardId
                    MultiSearchProviderAccordion(
                        item = searchItem,
                        expanded = isExpanded,
                        testState = searchTestState,
                        onToggleExpand = {
                            filterDropdownExpanded = false
                            expandedCardId = if (isExpanded) null else cardId
                        },
                        onToggleEnabled = { enabled ->
                            viewModel.setSearchProviderEnabled(searchItem.type, enabled)
                        },
                        onTestConnection = { keyDraft ->
                            viewModel.testSearchProviderConnection(searchItem.type, keyDraft)
                        },
                        onSaveKey = { keyDraft ->
                            viewModel.saveSearchProviderKey(searchItem.type, keyDraft)
                        },
                        onClearKey = {
                            viewModel.clearSearchProviderKey(searchItem.type)
                        }
                    )
                }
            }

            // In-tree Filter Menu Overlay (eliminates native PopupWindow teardown race)
            AnimatedVisibility(
                visible = filterDropdownExpanded,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(130)),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(
                                indication = null,
                                interactionSource = remember { MutableInteractionSource() }
                            ) { filterDropdownExpanded = false }
                    )
                    NeumorphicFloatingCard(
                        elevated = true,
                        cornerRadius = 16.dp,
                        contentPadding = PaddingValues(6.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 4.dp, end = 16.dp)
                            .widthIn(min = 190.dp, max = 240.dp)
                    ) {
                        ProviderFilter.entries.forEach { filter ->
                            val isSelected = filter == selectedFilter
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isSelected) EmeraldAccent.copy(alpha = 0.14f)
                                        else Color.Transparent
                                    )
                                    .clickable {
                                        selectedFilter = filter
                                        filterDropdownExpanded = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = filter.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isSelected) EmeraldAccent else MaterialTheme.colorScheme.onSurface
                                )
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Dipilih",
                                        tint = EmeraldAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomProviderAccordion(
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    fetchedModels: List<String>,
    testState: ConnectionTestState,
    fetchState: com.example.ui.viewmodel.ModelFetchState,
    onFetchModels: (baseUrl: String, protocol: CompatibleProtocol, apiKey: String) -> Unit,
    onTestConnection: (name: String, baseUrl: String, modelId: String, protocol: CompatibleProtocol, apiKey: String) -> Unit,
    onSaveCustom: (name: String, baseUrl: String, modelId: String, protocol: CompatibleProtocol, apiKey: String, vision: Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var baseUrl by remember { mutableStateOf("https://api.openai.com/v1") }
    var apiKey by remember { mutableStateOf("") }
    var modelId by remember { mutableStateOf("gpt-4o-mini") }
    var protocol by remember { mutableStateOf(CompatibleProtocol.OPENAI_CHAT_COMPLETIONS) }
    var vision by remember { mutableStateOf(true) }
    var showKey by remember { mutableStateOf(false) }
    var protocolDropdown by remember { mutableStateOf(false) }
    var modelsDropdown by remember { mutableStateOf(false) }

    LaunchedEffect(expanded) {
        if (!expanded) {
            protocolDropdown = false
            modelsDropdown = false
        }
    }

    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(220),
        label = "custom_chevron"
    )

    NeumorphicFloatingCard(
        elevated = true,
        isActive = expanded,
        cornerRadius = 20.dp,
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("custom_provider_accordion")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpand)
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .testTag("custom_provider_header"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.AddCircleOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Custom Provider",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Tambahkan endpoint OpenAI, Responses, Anthropic, atau Gemini",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Rounded.ExpandMore,
                contentDescription = "Buka form custom provider",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.rotate(chevronRotation)
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(tween(220)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(200)) + fadeOut(tween(140))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                    .testTag("custom_provider_body"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))

                NeumorphicField(
                    label = "Provider Name",
                    value = name,
                    onValueChange = { name = it },
                    placeholder = "Contoh: Groq / Ollama / Fireworks",
                    testTag = "custom_provider_name_input"
                )

                NeumorphicField(
                    label = "Base URL",
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    placeholder = "https://api.openai.com/v1",
                    testTag = "custom_provider_url_input"
                )

                ProtocolDropdownField(
                    selected = protocol,
                    expanded = protocolDropdown,
                    onExpandedChange = { protocolDropdown = it },
                    onSelect = { chosen ->
                        protocol = chosen
                        protocolDropdown = false
                        when (chosen) {
                            CompatibleProtocol.ANTHROPIC_MESSAGES -> {
                                if (baseUrl.contains("openai.com")) baseUrl = "https://api.anthropic.com/v1"
                                if (modelId == "gpt-4o-mini") modelId = "claude-sonnet-4-5"
                            }
                            CompatibleProtocol.GEMINI_API -> {
                                if (baseUrl.contains("openai.com")) baseUrl = "https://generativelanguage.googleapis.com"
                                if (modelId == "gpt-4o-mini") modelId = "gemini-2.5-flash"
                            }
                            else -> {
                                if (baseUrl.contains("anthropic.com") || baseUrl.contains("googleapis.com")) {
                                    baseUrl = "https://api.openai.com/v1"
                                }
                            }
                        }
                    },
                    availableProtocols = listOf(
                        CompatibleProtocol.OPENAI_CHAT_COMPLETIONS,
                        CompatibleProtocol.OPENAI_RESPONSES,
                        CompatibleProtocol.ANTHROPIC_MESSAGES,
                        CompatibleProtocol.GEMINI_API
                    ),
                    testTag = "custom_provider_protocol_dropdown"
                )

                NeumorphicField(
                    label = "API Key",
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    placeholder = "sk-... (opsional untuk localhost)",
                    isSecret = !showKey,
                    trailingContent = {
                        IconButton(
                            onClick = { showKey = !showKey },
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("custom_toggle_key_btn")
                        ) {
                            Icon(
                                if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Tampilkan key",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    testTag = "custom_provider_key_input"
                )

                NeumorphicField(
                    label = "Model ID",
                    value = modelId,
                    onValueChange = { modelId = it },
                    placeholder = "gpt-4o-mini",
                    trailingContent = if (fetchedModels.isNotEmpty()) {
                        {
                            val customModelArrow by animateFloatAsState(
                                targetValue = if (modelsDropdown) 180f else 0f,
                                animationSpec = tween(180),
                                label = "custom_model_arrow"
                            )
                            IconButton(
                                onClick = { modelsDropdown = !modelsDropdown },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Pilih model hasil fetch",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.rotate(customModelArrow)
                                )
                            }
                        }
                    } else null,
                    testTag = "custom_provider_model_input"
                )

                FetchedModelsInlinePicker(
                    expanded = modelsDropdown && fetchedModels.isNotEmpty(),
                    models = fetchedModels,
                    selectedModelId = modelId,
                    onSelectModel = { chosen ->
                        modelId = chosen
                        modelsDropdown = false
                    }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Dukung Vision (Gambar)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Switch(checked = vision, onCheckedChange = { vision = it })
                }

                ConnectionAndFetchFeedback(
                    providerId = ProvidersViewModel.CUSTOM_DRAFT_ID,
                    testState = testState,
                    fetchState = fetchState
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NeumorphicRaisedButton(
                        onClick = { onFetchModels(baseUrl, protocol, apiKey) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_fetch_models_btn")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Rounded.CloudDownload,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text("Fetch Available Models", style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    NeumorphicRaisedButton(
                        onClick = { onTestConnection(name, baseUrl, modelId, protocol, apiKey) },
                        modifier = Modifier
                            .weight(0.8f)
                            .testTag("custom_test_connection_btn")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("Test Connection", style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                NeumorphicRaisedButton(
                    onClick = {
                        onSaveCustom(name, baseUrl, modelId, protocol, apiKey, vision)
                        name = ""
                        apiKey = ""
                    },
                    primaryAccent = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_save_provider_btn")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Save,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Save Provider",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MultiSearchProviderAccordion(
    item: WebSearchProviderItem,
    expanded: Boolean,
    testState: WebSearchTestState,
    onToggleExpand: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onTestConnection: (String) -> Unit,
    onSaveKey: (String) -> Unit,
    onClearKey: () -> Unit
) {
    val type = item.type
    var keyDraft by remember(type) { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }

    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(200),
        label = "search_chevron_${type.id}"
    )

    val icon = when (type) {
        WebSearchProviderType.TAVILY -> Icons.Rounded.Public
        WebSearchProviderType.EXA -> Icons.Rounded.TravelExplore
        WebSearchProviderType.FIRECRAWL -> Icons.Rounded.Web
    }

    val isReady = item.isEnabled && item.isConfigured
    val statusText = when {
        !item.isEnabled -> "Dinonaktifkan"
        item.maskedKey != null -> "Aktif (${item.maskedKey})"
        else -> "Belum ada API Key"
    }

    NeumorphicFloatingCard(
        elevated = true,
        isActive = isReady,
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("search_provider_card_${type.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpand)
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .testTag("search_provider_header_${type.id}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (isReady) EmeraldAccent.copy(alpha = 0.16f)
                        else MaterialTheme.colorScheme.surface
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = type.displayName,
                    tint = if (isReady) EmeraldAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = type.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = EmeraldAccent.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = type.badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldAccent,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (isReady) StatusSuccess else StatusWarning)
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Icon(
                imageVector = Icons.Rounded.ExpandMore,
                contentDescription = "Buka pengaturan ${type.displayName}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.rotate(chevronRotation)
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(tween(200)) + fadeIn(tween(160)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(120))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                    .testTag("search_provider_body_${type.id}"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))

                Text(
                    text = type.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Aktifkan ${type.displayName}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Switch(
                        checked = item.isEnabled,
                        onCheckedChange = onToggleEnabled,
                        modifier = Modifier.testTag("search_provider_toggle_${type.id}")
                    )
                }

                NeumorphicField(
                    label = if (item.maskedKey != null) "API Key (${item.maskedKey})" else "API Key",
                    value = keyDraft,
                    onValueChange = { keyDraft = it },
                    placeholder = when (type) {
                        WebSearchProviderType.TAVILY -> "tvly-..."
                        WebSearchProviderType.EXA -> "exa-..."
                        WebSearchProviderType.FIRECRAWL -> "fc-..."
                    },
                    isSecret = !showKey,
                    trailingContent = {
                        IconButton(
                            onClick = { showKey = !showKey },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Tampilkan API Key",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    testTag = "search_provider_key_input_${type.id}"
                )

                when (testState) {
                    is WebSearchTestState.Testing -> if (testState.provider == type) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp,
                                color = EmeraldAccent
                            )
                            Text("Menguji koneksi ${type.displayName}...", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    is WebSearchTestState.Success -> if (testState.provider == type) {
                        Text(testState.message, style = MaterialTheme.typography.bodySmall, color = StatusSuccess)
                    }
                    is WebSearchTestState.Failure -> if (testState.provider == type) {
                        Text(testState.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    WebSearchTestState.Idle -> Unit
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NeumorphicRaisedButton(
                        onClick = { onTestConnection(keyDraft) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("search_provider_test_btn_${type.id}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("Test", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    NeumorphicRaisedButton(
                        onClick = {
                            onSaveKey(keyDraft)
                            keyDraft = ""
                        },
                        primaryAccent = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("search_provider_save_btn_${type.id}")
                    ) {
                        Text(
                            text = "Simpan",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }

                    if (item.isConfigured) {
                        IconButton(
                            onClick = {
                                keyDraft = ""
                                onClearKey()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("search_provider_clear_btn_${type.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Hapus API Key ${type.displayName}",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}
