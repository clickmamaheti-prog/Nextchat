package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ai.WebSearchProviderType
import com.example.data.auth.AuthUser
import com.example.data.local.AttachmentRef
import com.example.data.local.AttachmentType
import com.example.data.local.SkillEntity
import com.example.ui.components.NeumorphicFloatingCard
import com.example.ui.components.NeumorphicInsetContainer
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.ui.viewmodel.ChatUiEvent
import com.example.ui.viewmodel.ChatViewModel
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    currentUser: AuthUser?,
    onOpenProjects: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenProviders: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProfile: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val totalConversations by viewModel.totalConversationCount.collectAsStateWithLifecycle()
    val activeConversationId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val activeConversation by viewModel.activeConversation.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val totalMessageCount by viewModel.totalMessageCount.collectAsStateWithLifecycle()
    val streamingOverlay by viewModel.streamingOverlay.collectAsStateWithLifecycle()
    val isGenerating by viewModel.isGenerating.collectAsStateWithLifecycle()
    val pendingAttachments by viewModel.pendingAttachments.collectAsStateWithLifecycle()
    val isProcessingAttachment by viewModel.isProcessingAttachment.collectAsStateWithLifecycle()
    val imageGenMode by viewModel.imageGenerationMode.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val activeModel by viewModel.activeModel.collectAsStateWithLifecycle()
    val allModels by viewModel.allModels.collectAsStateWithLifecycle()
    val skills by viewModel.skills.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val speakingMessageId by viewModel.speakingMessageId.collectAsStateWithLifecycle()

    var composerText by rememberSaveable { mutableStateOf("") }
    var showModelSheet by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showPluginSheet by remember { mutableStateOf(false) }
    var showPromptDialog by remember { mutableStateOf(false) }
    var isListeningVoice by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val capturedUri = pendingCameraUri
        if (success && capturedUri != null) {
            viewModel.addImageUri(capturedUri)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.addImageUri(uri)
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.addDocumentUri(uri)
    }

    val speechRecognizer = remember {
        if (viewModel.isSpeechRecognitionAvailable()) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else null
    }

    DisposableEffect(speechRecognizer) {
        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { isListeningVoice = true }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { isListeningVoice = false }
            override fun onError(error: Int) {
                isListeningVoice = false
                scope.launch {
                    snackbarHostState.showSnackbar("Input suara tidak tersedia atau dibatalkan (kode $error).")
                }
            }
            override fun onResults(results: Bundle?) {
                isListeningVoice = false
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!text.isNullOrBlank()) {
                    composerText = if (composerText.isBlank()) text else "$composerText $text"
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!partial.isNullOrBlank()) {
                    composerText = partial
                }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        onDispose {
            speechRecognizer?.destroy()
        }
    }

    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (speechRecognizer != null) {
                runCatching {
                    isListeningVoice = true
                    speechRecognizer.startListening(viewModel.createSpeechIntent())
                }.onFailure {
                    isListeningVoice = false
                    scope.launch { snackbarHostState.showSnackbar("Gagal memulai pengenalan suara.") }
                }
            } else {
                scope.launch { snackbarHostState.showSnackbar("Layanan Speech Recognition tidak tersedia di perangkat ini.") }
            }
        } else {
            scope.launch { snackbarHostState.showSnackbar("Izin mikrofon diperlukan untuk input suara.") }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is ChatUiEvent.ShowMessage -> snackbarHostState.showSnackbar(event.text)
                ChatUiEvent.OpenProvidersSetup -> onOpenProviders()
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 840.dp

        val drawerContent: @Composable () -> Unit = {
            ChatDrawerContent(
                conversations = conversations,
                totalConversationCount = totalConversations,
                activeConversationId = activeConversationId,
                searchQuery = searchQuery,
                currentUser = currentUser,
                onSearchQueryChange = viewModel::updateSearchQuery,
                onNewChat = {
                    viewModel.startNewChat()
                    if (!isWideScreen) scope.launch { drawerState.close() }
                },
                onSelectConversation = { id ->
                    viewModel.selectConversation(id)
                    if (!isWideScreen) scope.launch { drawerState.close() }
                },
                onRenameConversation = viewModel::renameConversation,
                onTogglePin = viewModel::togglePin,
                onDeleteConversation = viewModel::deleteConversation,
                onLoadMoreConversations = viewModel::loadMoreConversations,
                onOpenProjects = {
                    if (!isWideScreen) scope.launch { drawerState.close() }
                    onOpenProjects()
                },
                onOpenLibrary = {
                    if (!isWideScreen) scope.launch { drawerState.close() }
                    onOpenLibrary()
                },
                onOpenSettings = {
                    if (!isWideScreen) scope.launch { drawerState.close() }
                    onOpenSettings()
                },
                onOpenProfile = {
                    if (!isWideScreen) scope.launch { drawerState.close() }
                    onOpenProfile()
                },
                onCloseDrawer = if (isWideScreen) null else ({ scope.launch { drawerState.close() } }),
                modifier = Modifier.width(304.dp)
            )
        }

        val mainChatScaffold: @Composable () -> Unit = {
            Scaffold(
                snackbarHost = {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                },
                topBar = {
                    CenterAlignedTopAppBar(
                        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        ),
                        navigationIcon = {
                            if (!isWideScreen) {
                                IconButton(
                                    onClick = { scope.launch { drawerState.open() } },
                                    modifier = Modifier.testTag("open_drawer_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Menu,
                                        contentDescription = stringResource(id = R.string.cd_open_drawer)
                                    )
                                }
                            }
                        },
                        title = {
                            NeumorphicFloatingCard(
                                elevated = true,
                                cornerRadius = 22.dp,
                                onClick = { showModelSheet = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                                modifier = Modifier.testTag("model_selector_pill")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = activeModel?.displayName ?: "Gemini 3.8 Flash",
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 170.dp)
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = stringResource(id = R.string.cd_select_model),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        },
                        actions = {
                            if (activeConversationId != null) {
                                IconButton(
                                    onClick = { showPromptDialog = true },
                                    modifier = Modifier.testTag("convo_system_prompt_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Tune,
                                        contentDescription = "System prompt percakapan"
                                    )
                                }
                            }
                            IconButton(
                                onClick = { viewModel.startNewChat() },
                                modifier = Modifier.testTag("topbar_new_chat_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.EditNote,
                                    contentDescription = stringResource(id = R.string.cd_new_chat)
                                )
                            }
                        }
                    )
                },
                containerColor = MaterialTheme.colorScheme.background
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding())
                        .imePadding()
                ) {
                    AnimatedVisibility(visible = !isOnline) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WifiOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Koneksi internet terputus. Riwayat lokal tetap tersedia.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }

                    // Chat area
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        if (messages.isEmpty()) {
                            EmptyChatHero(
                                modelName = activeModel?.displayName ?: "NexaChat AI",
                                onPromptPicked = { starter, enableImage, enableWeb ->
                                    if (enableImage && !imageGenMode) viewModel.toggleImageGenerationMode()
                                    if (enableWeb && !preferences.webSearchEnabled) viewModel.toggleWebSearch()
                                    composerText = starter
                                },
                                modifier = Modifier
                                    .widthIn(max = 680.dp)
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 20.dp, vertical = 16.dp)
                            )
                        } else {
                            val listState = rememberLazyListState()
                            val showScrollDown by remember {
                                derivedStateOf {
                                    val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                                    lastVisible < (messages.size - 2).coerceAtLeast(0)
                                }
                            }

                            LaunchedEffect(messages.size, streamingOverlay?.content?.length) {
                                if (messages.isNotEmpty() && !showScrollDown) {
                                    listState.animateScrollToItem(messages.lastIndex)
                                }
                            }

                            LazyColumn(
                                state = listState,
                                contentPadding = PaddingValues(top = 8.dp, bottom = 14.dp),
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .widthIn(max = 760.dp)
                                    .fillMaxWidth()
                            ) {
                                if (messages.size < totalMessageCount) {
                                    item(key = "load_older_messages") {
                                        Box(
                                            modifier = Modifier.fillMaxWidth(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            OutlinedButton(
                                                onClick = viewModel::loadMoreMessages,
                                                modifier = Modifier.padding(vertical = 8.dp)
                                            ) {
                                                Text("Muat pesan sebelumnya (${totalMessageCount - messages.size})")
                                            }
                                        }
                                    }
                                }

                                items(messages, key = { it.id }) { msg ->
                                    val overlay = streamingOverlay
                                    val isMsgStreaming = overlay != null && overlay.messageId == msg.id
                                    MessageItem(
                                        message = msg,
                                        liveContent = if (isMsgStreaming) overlay.content else null,
                                        liveSources = if (isMsgStreaming) overlay.sources else null,
                                        isCurrentlyStreaming = isMsgStreaming,
                                        isSpeaking = speakingMessageId == msg.id,
                                        onRegenerate = { viewModel.regenerate(msg.id) },
                                        onToggleSpeak = { text -> viewModel.toggleSpeak(msg.id, text) }
                                    )
                                }
                            }

                            if (showScrollDown) {
                                SmallFloatingActionButton(
                                    onClick = {
                                        scope.launch {
                                            if (messages.isNotEmpty()) {
                                                listState.animateScrollToItem(messages.lastIndex)
                                            }
                                        }
                                    },
                                    shape = CircleShape,
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 12.dp)
                                ) {
                                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Ke bawah")
                                }
                            }
                        }
                    }

                    // Floating Dark Neumorphism Composer
                    ComposerPanel(
                        text = composerText,
                        onTextChange = { composerText = it },
                        pendingAttachments = pendingAttachments,
                        isProcessingAttachment = isProcessingAttachment,
                        isGenerating = isGenerating,
                        isListeningVoice = isListeningVoice,
                        webSearchEnabled = preferences.webSearchEnabled,
                        imageGenMode = imageGenMode,
                        reasoningMode = preferences.reasoningModeEnabled,
                        enabledSkillsCount = skills.count { it.isEnabled },
                        showAttachMenu = showAttachMenu,
                        onShowAttachMenuChange = { showAttachMenu = it },
                        bottomGapDp = if (isImeVisible) 8.dp else 12.dp,
                        useNavBarPadding = !isImeVisible,
                        onOpenCamera = {
                            showAttachMenu = false
                            runCatching {
                                val uri = createTempCameraUri(context)
                                pendingCameraUri = uri
                                takePictureLauncher.launch(uri)
                            }.onFailure {
                                scope.launch {
                                    snackbarHostState.showSnackbar("Kamera tidak tersedia pada perangkat ini.")
                                }
                            }
                        },
                        onPickImage = {
                            showAttachMenu = false
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onPickDocument = {
                            showAttachMenu = false
                            documentPickerLauncher.launch(
                                arrayOf(
                                    "application/pdf",
                                    "text/plain",
                                    "text/markdown",
                                    "text/csv",
                                    "application/json",
                                    "application/xml",
                                    "text/*"
                                )
                            )
                        },
                        onOpenPlugin = {
                            showAttachMenu = false
                            showPluginSheet = true
                        },
                        onToggleReasoning = {
                            showAttachMenu = false
                            viewModel.toggleReasoningMode()
                        },
                        onRemoveAttachment = viewModel::removePendingAttachment,
                        onToggleWebSearch = viewModel::toggleWebSearch,
                        onToggleImageGen = viewModel::toggleImageGenerationMode,
                        onVoiceClick = {
                            if (isListeningVoice) {
                                speechRecognizer?.stopListening()
                                isListeningVoice = false
                            } else {
                                val hasPerm = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasPerm) {
                                    if (speechRecognizer != null) {
                                        runCatching {
                                            isListeningVoice = true
                                            speechRecognizer.startListening(viewModel.createSpeechIntent())
                                        }.onFailure { isListeningVoice = false }
                                    } else {
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Speech Recognition tidak tersedia di perangkat ini.")
                                        }
                                    }
                                } else {
                                    recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        onSendOrStop = {
                            if (isGenerating) {
                                viewModel.stopGeneration()
                            } else {
                                val toSend = composerText
                                composerText = ""
                                viewModel.sendMessage(toSend)
                            }
                        }
                    )
                }
            }
        }

        if (isWideScreen) {
            Row(modifier = Modifier.fillMaxSize()) {
                drawerContent()
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Box(modifier = Modifier.weight(1f)) {
                    mainChatScaffold()
                }
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = drawerContent
            ) {
                mainChatScaffold()
            }
        }
    }

    if (showModelSheet) {
        ModelSelectorSheet(
            models = allModels,
            activeModelId = activeModel?.id,
            isConfigured = viewModel::isModelConfigured,
            onSelectModel = viewModel::selectModel,
            onOpenProviders = onOpenProviders,
            onDismiss = { showModelSheet = false }
        )
    }

    if (showPluginSheet) {
        PluginIntegrationsDialog(
            webSearchEnabled = preferences.webSearchEnabled,
            imageGenMode = imageGenMode,
            tavilyReady = preferences.tavilyEnabled && viewModel.hasSearchApiKey(WebSearchProviderType.TAVILY),
            exaReady = preferences.exaEnabled && viewModel.hasSearchApiKey(WebSearchProviderType.EXA),
            firecrawlReady = preferences.firecrawlEnabled && viewModel.hasSearchApiKey(WebSearchProviderType.FIRECRAWL),
            skills = skills,
            onToggleWebSearch = viewModel::toggleWebSearch,
            onToggleImageGen = viewModel::toggleImageGenerationMode,
            onToggleSkill = viewModel::toggleSkillEnabled,
            onOpenProviders = {
                showPluginSheet = false
                onOpenProviders()
            },
            onOpenSettings = {
                showPluginSheet = false
                onOpenSettings()
            },
            onDismiss = { showPluginSheet = false }
        )
    }

    if (showPromptDialog) {
        var promptDraft by remember(activeConversation?.id) {
            mutableStateOf(activeConversation?.systemPromptOverride ?: preferences.defaultSystemPrompt)
        }
        AlertDialog(
            onDismissRequest = { showPromptDialog = false },
            title = { Text("System Prompt Percakapan") },
            text = {
                OutlinedTextField(
                    value = promptDraft,
                    onValueChange = { promptDraft = it },
                    minLines = 4,
                    maxLines = 8,
                    label = { Text("Instruksi khusus AI") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.updateConversationSystemPrompt(promptDraft)
                    showPromptDialog = false
                }) {
                    Text("Terapkan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPromptDialog = false }) { Text("Batal") }
            }
        )
    }
}

private fun createTempCameraUri(context: Context): Uri {
    val camDir = File(context.cacheDir, "camera").apply { mkdirs() }
    val photoFile = File(camDir, "nexa_cam_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
}

@Composable
private fun PluginIntegrationsDialog(
    webSearchEnabled: Boolean,
    imageGenMode: Boolean,
    tavilyReady: Boolean,
    exaReady: Boolean,
    firecrawlReady: Boolean,
    skills: List<SkillEntity>,
    onToggleWebSearch: () -> Unit,
    onToggleImageGen: () -> Unit,
    onToggleSkill: (String, Boolean) -> Unit,
    onOpenProviders: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Extension, contentDescription = null, tint = EmeraldAccent)
                Text("Plugin & Integrasi", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Web Search & Crawling", style = MaterialTheme.typography.titleSmall)
                        val activeEngines = buildList {
                            if (tavilyReady) add("Tavily")
                            if (exaReady) add("Exa")
                            if (firecrawlReady) add("Firecrawl")
                        }.joinToString(", ").ifBlank { "Fallback DuckDuckGo & Wikipedia" }
                        Text(
                            text = "Engine: $activeEngines",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = webSearchEnabled, onCheckedChange = { onToggleWebSearch() })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Buat Gambar AI", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Generate gambar dari deskripsi prompt",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = imageGenMode, onCheckedChange = { onToggleImageGen() })
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                Text(
                    text = "External Skills (${skills.count { it.isEnabled }}/${skills.size} aktif)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )

                if (skills.isEmpty()) {
                    Text(
                        text = "Belum ada skill eksternal. Impor file .md, .json, .yaml, .xml, .toml, .py, atau .zip lewat Settings → Skills Management.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    skills.forEach { skill ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (skill.isEnabled) StatusSuccess else StatusWarning)
                                )
                                Column {
                                    Text(
                                        text = skill.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = skill.format,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = skill.isEnabled,
                                onCheckedChange = { enabled -> onToggleSkill(skill.id, enabled) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onOpenProviders) { Text("Web Search") }
                TextButton(onClick = onOpenSettings) { Text("Skills") }
                TextButton(onClick = onDismiss) { Text("Tutup", color = EmeraldAccent) }
            }
        },
        modifier = Modifier.testTag("plugin_integrations_dialog")
    )
}

@Composable
private fun EmptyChatHero(
    modelName: String,
    onPromptPicked: (prompt: String, imageGen: Boolean, webSearch: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        NeumorphicFloatingCard(
            cornerRadius = 24.dp,
            elevated = true,
            contentPadding = PaddingValues(10.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_nexachat_mark),
                contentDescription = stringResource(id = R.string.cd_nexachat_logo),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(16.dp))
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Apa yang bisa saya bantu?",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Menggunakan $modelName • Siap teks, kode, gambar & PDF",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(22.dp))

        val starters = listOf(
            Triple(Icons.Rounded.Code, "Arsitektur Kotlin", "Buatkan contoh Repository Pattern Kotlin dengan Coroutines Flow dan error handling."),
            Triple(Icons.Rounded.Public, "Riset Web Terkini", "Cari ringkasan perkembangan terbaru Android Jetpack Compose dan Kotlin Multiplatform."),
            Triple(Icons.Rounded.Image, "Buat Gambar AI", "Ilustrasi kota futuristik bernuansa emerald di malam hari dengan hujan neon."),
            Triple(Icons.Rounded.Description, "Review & Ringkas", "Bantu saya menyusun ringkasan eksekutif terstruktur dengan poin-poin utama.")
        )

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            starters.chunked(2).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowItems.forEach { (icon, title, prompt) ->
                        val isImg = title.contains("Gambar")
                        val isWeb = title.contains("Web")
                        NeumorphicFloatingCard(
                            elevated = true,
                            cornerRadius = 18.dp,
                            onClick = { onPromptPicked(prompt, isImg, isWeb) },
                            contentPadding = PaddingValues(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = prompt,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComposerPanel(
    text: String,
    onTextChange: (String) -> Unit,
    pendingAttachments: List<AttachmentRef>,
    isProcessingAttachment: Boolean,
    isGenerating: Boolean,
    isListeningVoice: Boolean,
    webSearchEnabled: Boolean,
    imageGenMode: Boolean,
    reasoningMode: Boolean,
    enabledSkillsCount: Int,
    showAttachMenu: Boolean,
    onShowAttachMenuChange: (Boolean) -> Unit,
    bottomGapDp: Dp,
    useNavBarPadding: Boolean,
    onOpenCamera: () -> Unit,
    onPickImage: () -> Unit,
    onPickDocument: () -> Unit,
    onOpenPlugin: () -> Unit,
    onToggleReasoning: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onToggleWebSearch: () -> Unit,
    onToggleImageGen: () -> Unit,
    onVoiceClick: () -> Unit,
    onSendOrStop: () -> Unit
) {
    var inputFocused by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (useNavBarPadding) Modifier.navigationBarsPadding() else Modifier)
            .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = bottomGapDp),
        contentAlignment = Alignment.Center
    ) {
        NeumorphicFloatingCard(
            elevated = true,
            cornerRadius = 24.dp,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            modifier = Modifier.widthIn(max = 760.dp)
        ) {
            if (isProcessingAttachment) {
                LinearProgressIndicator(
                    color = EmeraldAccent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                )
            }

            if (pendingAttachments.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pendingAttachments.forEach { att ->
                        Box {
                            if (att.type == AttachmentType.IMAGE && File(att.localPath).exists()) {
                                AsyncImage(
                                    model = File(att.localPath),
                                    contentDescription = att.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (att.type == AttachmentType.PDF) Icons.Rounded.PictureAsPdf else Icons.Rounded.Description,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = att.displayName,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.widthIn(max = 130.dp)
                                        )
                                    }
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.inverseSurface,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(20.dp)
                                    .clickable { onRemoveAttachment(att.id) }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Hapus lampiran",
                                    tint = MaterialTheme.colorScheme.inverseOnSurface,
                                    modifier = Modifier.padding(3.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Mode pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = webSearchEnabled,
                    onClick = onToggleWebSearch,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmeraldAccent.copy(alpha = 0.16f),
                        selectedLabelColor = EmeraldAccent,
                        selectedLeadingIconColor = EmeraldAccent
                    ),
                    label = { Text("Web Search", style = MaterialTheme.typography.labelMedium) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    modifier = Modifier.testTag("toggle_web_search")
                )
                FilterChip(
                    selected = imageGenMode,
                    onClick = onToggleImageGen,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmeraldAccent.copy(alpha = 0.16f),
                        selectedLabelColor = EmeraldAccent,
                        selectedLeadingIconColor = EmeraldAccent
                    ),
                    label = { Text("Buat Gambar", style = MaterialTheme.typography.labelMedium) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    modifier = Modifier.testTag("toggle_image_gen")
                )
                FilterChip(
                    selected = reasoningMode,
                    onClick = onToggleReasoning,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmeraldAccent.copy(alpha = 0.16f),
                        selectedLabelColor = EmeraldAccent,
                        selectedLeadingIconColor = EmeraldAccent
                    ),
                    label = { Text("Berpikir Lebih Keras", style = MaterialTheme.typography.labelMedium) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Psychology, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    modifier = Modifier.testTag("toggle_reasoning_mode")
                )
                if (enabledSkillsCount > 0) {
                    FilterChip(
                        selected = true,
                        onClick = onOpenPlugin,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldAccent.copy(alpha = 0.16f),
                            selectedLabelColor = EmeraldAccent,
                            selectedLeadingIconColor = EmeraldAccent
                        ),
                        label = { Text("$enabledSkillsCount Skill", style = MaterialTheme.typography.labelMedium) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Extension, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        modifier = Modifier.testTag("active_skills_chip")
                    )
                }
            }

            // Floating Dark Neumorphism Plus (+) Action Menu (5 options, zero native PopupWindow)
            AnimatedVisibility(
                visible = showAttachMenu,
                enter = expandVertically(tween(180)) + fadeIn(tween(140)),
                exit = shrinkVertically(tween(150)) + fadeOut(tween(110))
            ) {
                NeumorphicFloatingCard(
                    elevated = true,
                    cornerRadius = 18.dp,
                    contentPadding = PaddingValues(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .testTag("plus_action_menu")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PlusMenuTile(
                                icon = Icons.Rounded.CameraAlt,
                                label = "Kamera",
                                isActive = false,
                                onClick = onOpenCamera,
                                testTag = "plus_menu_camera",
                                modifier = Modifier.weight(1f)
                            )
                            PlusMenuTile(
                                icon = Icons.Rounded.PhotoLibrary,
                                label = "Foto/Galeri",
                                isActive = false,
                                onClick = onPickImage,
                                testTag = "plus_menu_gallery",
                                modifier = Modifier.weight(1f)
                            )
                            PlusMenuTile(
                                icon = Icons.Rounded.AttachFile,
                                label = "File",
                                isActive = false,
                                onClick = onPickDocument,
                                testTag = "plus_menu_file",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PlusMenuTile(
                                icon = Icons.Rounded.Extension,
                                label = "Plugin",
                                isActive = webSearchEnabled || imageGenMode || enabledSkillsCount > 0,
                                onClick = onOpenPlugin,
                                testTag = "plus_menu_plugin",
                                modifier = Modifier.weight(1f)
                            )
                            PlusMenuTile(
                                icon = Icons.Rounded.Psychology,
                                label = "Berpikir lebih keras",
                                isActive = reasoningMode,
                                onClick = onToggleReasoning,
                                testTag = "plus_menu_think_harder",
                                modifier = Modifier.weight(1.35f)
                            )
                        }
                    }
                }
            }

            // Input row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val attachRotation by animateFloatAsState(
                    targetValue = if (showAttachMenu) 45f else 0f,
                    animationSpec = tween(180),
                    label = "attach_icon_rotation"
                )
                IconButton(
                    onClick = { onShowAttachMenuChange(!showAttachMenu) },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("attach_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(id = R.string.cd_attach_file),
                        tint = if (showAttachMenu) EmeraldAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.rotate(attachRotation)
                    )
                }

                NeumorphicInsetContainer(
                    cornerRadius = 18.dp,
                    isFocused = inputFocused,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        if (text.isEmpty()) {
                            Text(
                                text = when {
                                    isListeningVoice -> "Mendengarkan suara..."
                                    imageGenMode -> "Deskripsikan gambar..."
                                    else -> "Tanya apa saja..."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = text,
                            onValueChange = onTextChange,
                            maxLines = 5,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { inputFocused = it.isFocused }
                                .testTag("chat_input_field")
                        )
                    }
                }

                IconButton(
                    onClick = onVoiceClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("voice_input_button")
                ) {
                    Icon(
                        imageVector = if (isListeningVoice) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                        contentDescription = stringResource(id = R.string.cd_voice_input),
                        tint = if (isListeningVoice) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                val canSend = isGenerating || text.isNotBlank() || pendingAttachments.isNotEmpty()
                FilledIconButton(
                    onClick = onSendOrStop,
                    enabled = canSend,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (isGenerating) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        contentColor = if (isGenerating) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag(if (isGenerating) "stop_button" else "send_button")
                ) {
                    Icon(
                        imageVector = if (isGenerating) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.Send,
                        contentDescription = stringResource(
                            id = if (isGenerating) R.string.cd_stop_generation else R.string.cd_send_message
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun PlusMenuTile(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    NeumorphicInsetContainer(
        cornerRadius = 14.dp,
        isFocused = isActive,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isActive) EmeraldAccent else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isActive) EmeraldAccent else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
