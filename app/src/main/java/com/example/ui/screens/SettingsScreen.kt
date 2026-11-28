package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.auth.AuthUser
import com.example.data.local.DEFAULT_SYSTEM_PROMPT
import com.example.data.local.ModelConfigEntity
import com.example.data.local.SkillEntity
import com.example.data.local.ThemeMode
import com.example.ui.components.NeumorphicFloatingCard
import com.example.ui.components.NeumorphicInsetContainer
import com.example.ui.components.NeumorphicRaisedButton
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.ui.viewmodel.SettingsViewModel
import java.util.UUID
import kotlin.math.roundToInt

private enum class SettingsSection {
    MODEL_MANAGEMENT,
    APPEARANCE,
    PERSONALIZATION,
    SKILLS_MANAGEMENT,
    ACCOUNT,
    ABOUT
}

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    currentUser: AuthUser?,
    activeModelName: String = "Gemini 3.8 Flash",
    onOpenProviders: () -> Unit,
    onOpenProfile: () -> Unit = {},
    onSignOut: () -> Unit,
    onBack: () -> Unit
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val allModels by viewModel.allModels.collectAsStateWithLifecycle()
    val skills by viewModel.skills.collectAsStateWithLifecycle()
    val skillFeedback by viewModel.skillFeedback.collectAsStateWithLifecycle()
    val isImportingSkills by viewModel.isImportingSkills.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    var expandedSection by remember { mutableStateOf<SettingsSection?>(null) }
    var primaryDropdownOpen by remember { mutableStateOf(false) }
    var fallbackDropdownOpen by remember { mutableStateOf(false) }

    var systemPromptDraft by remember(prefs.defaultSystemPrompt) {
        mutableStateOf(prefs.defaultSystemPrompt)
    }
    var tempSlider by remember(prefs.temperature) {
        mutableFloatStateOf(prefs.temperature)
    }
    var speechRateSlider by remember(prefs.ttsSpeechRate) {
        mutableFloatStateOf(prefs.ttsSpeechRate)
    }

    var showClearDialog by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }
    var editingSkill by remember { mutableStateOf<SkillEntity?>(null) }
    var skillPendingDelete by remember { mutableStateOf<SkillEntity?>(null) }

    val skillFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importSkills(uris)
        }
    }

    LaunchedEffect(prefs.defaultSystemPrompt) {
        systemPromptDraft = prefs.defaultSystemPrompt
    }

    LaunchedEffect(skillFeedback) {
        val msg = skillFeedback ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearSkillFeedback()
    }

    val currentTheme = runCatching { ThemeMode.valueOf(prefs.themeMode) }.getOrDefault(ThemeMode.DARK)
    val primaryModel = allModels.firstOrNull { it.isActive } ?: allModels.firstOrNull()
    val fallbackModel = allModels.firstOrNull { it.id == prefs.fallbackProviderId }
    val enabledSkillCount = skills.count { it.isEnabled }

    fun toggleSection(section: SettingsSection) {
        primaryDropdownOpen = false
        fallbackDropdownOpen = false
        expandedSection = if (expandedSection == section) null else section
    }

    Box(modifier = Modifier.fillMaxSize()) {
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
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("settings_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali")
                }
                Column {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Providers, model, skills, tampilan & personalisasi",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 76.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. AI Providers
                NeumorphicFloatingCard(
                    elevated = true,
                    cornerRadius = 20.dp,
                    onClick = onOpenProviders,
                    contentPadding = PaddingValues(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_section_providers")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(EmeraldAccent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Hub,
                                contentDescription = null,
                                tint = EmeraldAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "AI Providers",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "LLM Providers, Web Search (Tavily, Exa, Firecrawl) & Custom",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Buka AI Providers",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 2. Model Management (Primary Model, Fallback Model, Temperature, Streaming, Reasoning, Max Tokens)
                SettingsAccordionCard(
                    icon = Icons.Rounded.Psychology,
                    title = "Model Management",
                    subtitle = "${primaryModel?.displayName ?: activeModelName}" +
                        (fallbackModel?.let { " • Fallback: ${it.displayName}" } ?: " • Temp ${(tempSlider * 10).roundToInt() / 10f}"),
                    expanded = expandedSection == SettingsSection.MODEL_MANAGEMENT,
                    onToggle = { toggleSection(SettingsSection.MODEL_MANAGEMENT) },
                    testTag = "settings_section_models"
                ) {
                    // Primary Model selector
                    ModelPickerAccordion(
                        label = "Primary Model",
                        selectedName = primaryModel?.displayName ?: activeModelName,
                        selectedSub = primaryModel?.modelId ?: "",
                        expanded = primaryDropdownOpen,
                        onToggle = {
                            primaryDropdownOpen = !primaryDropdownOpen
                            if (primaryDropdownOpen) fallbackDropdownOpen = false
                        },
                        models = allModels,
                        includeNoneOption = false,
                        selectedId = primaryModel?.id,
                        isConfigured = viewModel::isModelConfigured,
                        onSelect = { chosenId ->
                            if (chosenId != null) viewModel.setPrimaryModel(chosenId)
                            primaryDropdownOpen = false
                        },
                        testTag = "primary_model_selector"
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Fallback Model selector
                    ModelPickerAccordion(
                        label = "Fallback Model (Cadangan Otomatis)",
                        selectedName = fallbackModel?.displayName ?: "Tidak Ada (Nonaktif)",
                        selectedSub = fallbackModel?.modelId ?: "Aktif jika primary gagal terhubung",
                        expanded = fallbackDropdownOpen,
                        onToggle = {
                            fallbackDropdownOpen = !fallbackDropdownOpen
                            if (fallbackDropdownOpen) primaryDropdownOpen = false
                        },
                        models = allModels.filter { it.id != primaryModel?.id },
                        includeNoneOption = true,
                        selectedId = fallbackModel?.id,
                        isConfigured = viewModel::isModelConfigured,
                        onSelect = { chosenId ->
                            viewModel.setFallbackModel(chosenId)
                            fallbackDropdownOpen = false
                        },
                        testTag = "fallback_model_selector"
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Streaming Jawaban Real-Time", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Tampilkan token secara langsung saat AI mengetik",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = prefs.streamingEnabled,
                            onCheckedChange = {
                                viewModel.updatePreferences(prefs.copy(streamingEnabled = it))
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Mode Berpikir Lebih Keras", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Teruskan parameter reasoning/thinking pada model yang mendukung",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = prefs.reasoningModeEnabled,
                            onCheckedChange = viewModel::setReasoningModeEnabled,
                            modifier = Modifier.testTag("settings_reasoning_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Kreativitas (Temperature): ${(tempSlider * 10).roundToInt() / 10f}",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Slider(
                        value = tempSlider,
                        onValueChange = { tempSlider = it },
                        onValueChangeFinished = {
                            viewModel.updatePreferences(prefs.copy(temperature = tempSlider))
                        },
                        valueRange = 0f..1.5f
                    )

                    Text(
                        text = "Batas Output (Max Tokens)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(2048, 4096, 8192).forEach { tokenCount ->
                            FilterChip(
                                selected = prefs.maxTokens == tokenCount,
                                onClick = {
                                    viewModel.updatePreferences(prefs.copy(maxTokens = tokenCount))
                                },
                                label = { Text("$tokenCount") }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    NeumorphicRaisedButton(
                        onClick = onOpenProviders,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Kelola Model & API Key", style = MaterialTheme.typography.labelLarge)
                    }
                }

                // 3. Appearance
                SettingsAccordionCard(
                    icon = Icons.Rounded.Palette,
                    title = "Appearance",
                    subtitle = when (currentTheme) {
                        ThemeMode.DARK -> "Dark Graphite (Utama)"
                        ThemeMode.LIGHT -> "Soft Light"
                        ThemeMode.SYSTEM -> "Mengikuti Sistem"
                    },
                    expanded = expandedSection == SettingsSection.APPEARANCE,
                    onToggle = { toggleSection(SettingsSection.APPEARANCE) },
                    testTag = "settings_section_appearance"
                ) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val options = listOf(
                            ThemeMode.DARK to "Gelap",
                            ThemeMode.LIGHT to "Terang",
                            ThemeMode.SYSTEM to "Sistem"
                        )
                        options.forEachIndexed { index, (mode, label) ->
                            SegmentedButton(
                                selected = currentTheme == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                                modifier = Modifier.testTag("theme_${mode.name.lowercase()}")
                            ) {
                                Text(label)
                            }
                        }
                    }
                }

                // 4. Personalization (System Prompt + Voice/TTS)
                SettingsAccordionCard(
                    icon = Icons.Rounded.Tune,
                    title = "Personalization",
                    subtitle = "System prompt default, kecepatan suara & TTS",
                    expanded = expandedSection == SettingsSection.PERSONALIZATION,
                    onToggle = { toggleSection(SettingsSection.PERSONALIZATION) },
                    testTag = "settings_section_personalization"
                ) {
                    val presets = listOf(
                        "Default" to DEFAULT_SYSTEM_PROMPT,
                        "Senior Dev" to "You are a Staff Android & Kotlin Engineer. Provide clean, idiomatic, production-ready code with clear architecture explanations.",
                        "Ringkas" to "Answer accurately and concisely in bullet points without unnecessary filler.",
                        "Translator" to "Translate naturally between Indonesian and English while preserving tone, technical terms, and nuance."
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        presets.forEach { (label, promptText) ->
                            FilterChip(
                                selected = systemPromptDraft == promptText,
                                onClick = {
                                    systemPromptDraft = promptText
                                    viewModel.updatePreferences(prefs.copy(defaultSystemPrompt = promptText))
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = systemPromptDraft,
                        onValueChange = { systemPromptDraft = it },
                        minLines = 3,
                        maxLines = 6,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    NeumorphicRaisedButton(
                        onClick = {
                            viewModel.updatePreferences(prefs.copy(defaultSystemPrompt = systemPromptDraft.trim()))
                        },
                        primaryAccent = true,
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text(
                            text = "Simpan Prompt",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Bacakan Jawaban Otomatis", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Putar suara TTS otomatis setelah AI selesai menjawab",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = prefs.ttsAutoSpeak,
                            onCheckedChange = {
                                viewModel.updatePreferences(prefs.copy(ttsAutoSpeak = it))
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Kecepatan Bicara: ${((speechRateSlider * 10).roundToInt() / 10f)}x",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Slider(
                        value = speechRateSlider,
                        onValueChange = { speechRateSlider = it },
                        onValueChangeFinished = {
                            viewModel.updatePreferences(prefs.copy(ttsSpeechRate = speechRateSlider))
                        },
                        valueRange = 0.6f..1.6f
                    )
                }

                // 5. Skills Management (External Multi-Format Import, Preview, Edit, Enable/Disable, Delete)
                SettingsAccordionCard(
                    icon = Icons.Rounded.Extension,
                    title = "Skills Management",
                    subtitle = if (skills.isEmpty()) {
                        "Impor skill (.md, .json, .yaml, .xml, .toml, .py, .zip)"
                    } else {
                        "$enabledSkillCount aktif dari ${skills.size} skill terpasang"
                    },
                    expanded = expandedSection == SettingsSection.SKILLS_MANAGEMENT,
                    onToggle = { toggleSection(SettingsSection.SKILLS_MANAGEMENT) },
                    testTag = "settings_section_skills"
                ) {
                    Text(
                        text = "Tambahkan kemampuan kustom ke konteks AI. Mendukung .md, .txt, .json, .yaml, .yml, .xml, .toml, .js, .ts, .py, dan arsip .zip (hanya dibaca sebagai instruksi aman, tidak dieksekusi).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    if (isImportingSkills) {
                        LinearProgressIndicator(
                            color = EmeraldAccent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NeumorphicRaisedButton(
                            onClick = { skillFileLauncher.launch(arrayOf("*/*")) },
                            primaryAccent = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("import_skills_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.UploadFile,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Impor File / ZIP",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }

                        NeumorphicRaisedButton(
                            onClick = {
                                val now = System.currentTimeMillis()
                                editingSkill = SkillEntity(
                                    id = "skill_${UUID.randomUUID()}",
                                    name = "",
                                    description = "",
                                    sourceFileName = "manual_skill.md",
                                    format = "MD",
                                    content = "",
                                    isEnabled = true,
                                    createdAt = now,
                                    updatedAt = now
                                )
                            },
                            modifier = Modifier.testTag("create_manual_skill_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text("Baru", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (skills.isEmpty()) {
                        NeumorphicInsetContainer(
                            cornerRadius = 14.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Belum ada skill eksternal yang diimpor. Ketuk \"Impor File / ZIP\" atau \"Baru\" untuk menambahkan skill.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            skills.forEach { skill ->
                                SkillRowCard(
                                    skill = skill,
                                    onToggleEnabled = { enabled ->
                                        viewModel.setSkillEnabled(skill.id, enabled)
                                    },
                                    onEdit = { editingSkill = skill },
                                    onDelete = { skillPendingDelete = skill }
                                )
                            }
                        }
                    }
                }

                // 6. Account
                SettingsAccordionCard(
                    icon = Icons.Rounded.Person,
                    title = "Account",
                    subtitle = if (currentUser != null) {
                        "${currentUser.displayName} • ${currentUser.email}"
                    } else {
                        "Mode Review • Login Google dinonaktifkan sementara"
                    },
                    expanded = expandedSection == SettingsSection.ACCOUNT,
                    onToggle = { toggleSection(SettingsSection.ACCOUNT) },
                    testTag = "settings_section_account"
                ) {
                    if (currentUser != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (!currentUser.photoUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = currentUser.photoUrl,
                                    contentDescription = stringResource(id = R.string.cd_user_avatar),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(EmeraldAccent.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Person, contentDescription = null, tint = EmeraldAccent)
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = currentUser.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (currentUser.email.isNotBlank()) {
                                    Text(
                                        text = currentUser.email,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            NeumorphicRaisedButton(
                                onClick = onOpenProfile,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Buka Profil", style = MaterialTheme.typography.labelLarge)
                            }
                            NeumorphicRaisedButton(
                                onClick = { showSignOutDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("logout_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Keluar",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "Mode Review Aktif (Build Debug): Google Login dinonaktifkan sementara agar seluruh halaman dan konfigurasi provider dapat diuji langsung.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        NeumorphicRaisedButton(
                            onClick = onOpenProfile,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Buka Profil", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                // 7. About NexaChat + Local Data Reset
                SettingsAccordionCard(
                    icon = Icons.Rounded.Info,
                    title = "About NexaChat",
                    subtitle = "Versi 1.0 • Enkripsi Keystore AES-256 & Riwayat Lokal",
                    expanded = expandedSection == SettingsSection.ABOUT,
                    onToggle = { toggleSection(SettingsSection.ABOUT) },
                    testTag = "settings_section_about"
                ) {
                    Text(
                        text = "NexaChat menyimpan seluruh riwayat percakapan & skills di Room Database perangkat dan mengenkripsi API Key dengan Android Keystore AES-256-GCM. Mendukung Gemini, OpenAI, Anthropic, DeepSeek, OpenRouter, Qwen, MiniMax, Custom Provider, serta Multi-Search (Tavily, Exa, Firecrawl).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    NeumorphicRaisedButton(
                        onClick = { showClearDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("clear_history_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Hapus Seluruh Riwayat Percakapan",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }

        if (editingSkill != null) {
            SkillEditorDialog(
                initialSkill = editingSkill!!,
                onDismiss = { editingSkill = null },
                onSave = { updated ->
                    viewModel.addOrUpdateSkill(updated)
                    editingSkill = null
                }
            )
        }
    }

    if (skillPendingDelete != null) {
        val target = skillPendingDelete!!
        AlertDialog(
            onDismissRequest = { skillPendingDelete = null },
            title = { Text("Hapus Skill \"${target.name}\"?") },
            text = { Text("Skill ini akan dihapus permanen dari daftar dan tidak lagi disisipkan ke konteks AI.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteSkill(target.id)
                        skillPendingDelete = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_skill_${target.id}")
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { skillPendingDelete = null }) { Text("Batal") }
            }
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Hapus Semua Percakapan?") },
            text = { Text("Semua riwayat chat dan lampiran lokal akan dihapus permanen.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearAllConversations()
                    showClearDialog = false
                }) {
                    Text("Hapus Semua", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Batal") }
            }
        )
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = { Text("Keluar dari NexaChat?") },
            text = { Text("Anda harus masuk kembali dengan Google untuk melanjutkan sesi chat.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignOutDialog = false
                        onSignOut()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_logout_button")
                ) {
                    Text("Keluar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun ModelPickerAccordion(
    label: String,
    selectedName: String,
    selectedSub: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    models: List<ModelConfigEntity>,
    includeNoneOption: Boolean,
    selectedId: String?,
    isConfigured: (ModelConfigEntity) -> Boolean,
    onSelect: (String?) -> Unit,
    testTag: String
) {
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(180),
        label = "model_picker_$testTag"
    )

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        NeumorphicInsetContainer(
            cornerRadius = 14.dp,
            isFocused = expanded,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onToggle)
                .testTag(testTag)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selectedName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (selectedSub.isNotBlank()) {
                        Text(
                            text = selectedSub,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Pilih $label",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.rotate(arrowRotation)
                )
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(tween(180)) + fadeIn(tween(140)),
            exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
        ) {
            NeumorphicFloatingCard(
                elevated = false,
                cornerRadius = 14.dp,
                contentPadding = PaddingValues(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (includeNoneOption) {
                        val isSelected = selectedId == null
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) EmeraldAccent.copy(alpha = 0.14f) else Color.Transparent)
                                .clickable { onSelect(null) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Tidak Ada (Nonaktif)",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSelected) EmeraldAccent else MaterialTheme.colorScheme.onSurface
                            )
                            if (isSelected) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = EmeraldAccent, modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    models.forEach { model ->
                        val isSelected = model.id == selectedId
                        val configured = isConfigured(model)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) EmeraldAccent.copy(alpha = 0.14f) else Color.Transparent)
                                .clickable { onSelect(model.id) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("${testTag}_option_${model.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (configured) StatusSuccess else StatusWarning)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = model.displayName,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isSelected) EmeraldAccent else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = model.modelId,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isSelected) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = EmeraldAccent, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SkillRowCard(
    skill: SkillEntity,
    onToggleEnabled: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    NeumorphicInsetContainer(
        cornerRadius = 14.dp,
        isFocused = skill.isEnabled,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("skill_card_${skill.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = skill.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = EmeraldAccent.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = skill.format,
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldAccent,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (skill.description.isNotBlank()) {
                        Text(
                            text = skill.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Switch(
                    checked = skill.isEnabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.testTag("skill_toggle_${skill.id}")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = skill.sourceFileName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("skill_edit_${skill.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Lihat & edit skill",
                            tint = EmeraldAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("skill_delete_${skill.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Hapus skill",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SkillEditorDialog(
    initialSkill: SkillEntity,
    onDismiss: () -> Unit,
    onSave: (SkillEntity) -> Unit
) {
    var name by remember(initialSkill.id) { mutableStateOf(initialSkill.name) }
    var description by remember(initialSkill.id) { mutableStateOf(initialSkill.description) }
    var content by remember(initialSkill.id) { mutableStateOf(initialSkill.content) }
    var contentFocused by remember { mutableStateOf(false) }

    BackHandler(onBack = onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onDismiss
            )
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        NeumorphicFloatingCard(
            elevated = true,
            cornerRadius = 24.dp,
            contentPadding = PaddingValues(20.dp),
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {}
                )
                .testTag("skill_editor_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (initialSkill.name.isBlank()) "Tambah Skill Baru" else "Detail & Edit Skill",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                NeumorphicField(
                    label = "Nama Skill",
                    value = name,
                    onValueChange = { name = it },
                    placeholder = "Contoh: Android Compose Architect",
                    testTag = "skill_editor_name_input"
                )
                NeumorphicField(
                    label = "Deskripsi Singkat",
                    value = description,
                    onValueChange = { description = it },
                    placeholder = "Ringkasan fungsi skill (opsional)",
                    testTag = "skill_editor_desc_input"
                )
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = "Isi / Instruksi Skill (${initialSkill.format})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    NeumorphicInsetContainer(
                        cornerRadius = 14.dp,
                        isFocused = contentFocused,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 90.dp, max = 160.dp)
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            if (content.isEmpty()) {
                                Text(
                                    text = "Tulis instruksi atau pengetahuan skill...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                )
                            }
                            BasicTextField(
                                value = content,
                                onValueChange = { content = it },
                                minLines = 3,
                                maxLines = 6,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onFocusChanged { contentFocused = it.isFocused }
                                    .testTag("skill_editor_content_input")
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Batal")
                    }
                    TextButton(
                        enabled = name.isNotBlank() && content.isNotBlank(),
                        onClick = {
                            onSave(
                                initialSkill.copy(
                                    name = name.trim(),
                                    description = description.trim().ifBlank { "Custom skill (${initialSkill.format})" },
                                    content = content.trim(),
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                        },
                        modifier = Modifier.testTag("skill_editor_save_btn")
                    ) {
                        Text("Simpan", color = EmeraldAccent)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsAccordionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    testTag: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(200),
        label = "settings_chevron_$testTag"
    )

    NeumorphicFloatingCard(
        elevated = true,
        isActive = expanded,
        cornerRadius = 20.dp,
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .testTag("${testTag}_header"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (expanded) EmeraldAccent.copy(alpha = 0.16f)
                        else MaterialTheme.colorScheme.surface
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (expanded) EmeraldAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Rounded.ExpandMore,
                contentDescription = "Buka $title",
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
                    .testTag("${testTag}_body"),
                content = content
            )
        }
    }
}
