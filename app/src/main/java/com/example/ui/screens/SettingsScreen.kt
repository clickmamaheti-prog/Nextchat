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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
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
import com.example.data.local.ThemeMode
import com.example.ui.components.NeumorphicFloatingCard
import com.example.ui.components.NeumorphicRaisedButton
import com.example.ui.theme.EmeraldAccent
import com.example.ui.viewmodel.SettingsViewModel
import kotlin.math.roundToInt

private enum class SettingsSection {
    MODEL_MANAGEMENT,
    APPEARANCE,
    PERSONALIZATION,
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

    var expandedSection by remember { mutableStateOf<SettingsSection?>(null) }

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

    LaunchedEffect(prefs.defaultSystemPrompt) {
        systemPromptDraft = prefs.defaultSystemPrompt
    }

    val currentTheme = runCatching { ThemeMode.valueOf(prefs.themeMode) }.getOrDefault(ThemeMode.DARK)

    fun toggleSection(section: SettingsSection) {
        expandedSection = if (expandedSection == section) null else section
    }

    Scaffold(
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
                        text = "Provider AI, model, tampilan & personalisasi",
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
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. AI Providers (Navigates to dedicated LightVela-style ProvidersScreen)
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
                                text = "Gemini, OpenAI, Anthropic, DeepSeek, OpenRouter & Custom",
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

                // 2. Model Management (Single-open accordion)
                SettingsAccordionCard(
                    icon = Icons.Rounded.Psychology,
                    title = "Model Management",
                    subtitle = "$activeModelName • Temp ${(tempSlider * 10).roundToInt() / 10f}",
                    expanded = expandedSection == SettingsSection.MODEL_MANAGEMENT,
                    onToggle = { toggleSection(SettingsSection.MODEL_MANAGEMENT) },
                    testTag = "settings_section_models"
                ) {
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

                // 5. Account
                SettingsAccordionCard(
                    icon = Icons.Rounded.Person,
                    title = "Account",
                    subtitle = if (currentUser != null) {
                        "${currentUser.displayName} • ${currentUser.email}"
                    } else {
                        "Kelola akun Google & sesi"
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
                    }
                }

                // 6. About NexaChat + Local Data Reset
                SettingsAccordionCard(
                    icon = Icons.Rounded.Info,
                    title = "About NexaChat",
                    subtitle = "Versi 1.0 • Enkripsi Keystore AES-256 & Riwayat Lokal",
                    expanded = expandedSection == SettingsSection.ABOUT,
                    onToggle = { toggleSection(SettingsSection.ABOUT) },
                    testTag = "settings_section_about"
                ) {
                    Text(
                        text = "NexaChat menyimpan seluruh riwayat percakapan di Room Database perangkat dan mengenkripsi API Key dengan Android Keystore AES-256-GCM. Mendukung Gemini (Firebase AI Logic & REST), OpenAI Chat Completions & Responses API, Anthropic Messages, DeepSeek, OpenRouter, Qwen, MiniMax, serta endpoint Custom.",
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
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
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
