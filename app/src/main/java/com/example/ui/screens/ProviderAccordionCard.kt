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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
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
import com.example.ui.viewmodel.ModelFetchState
import com.example.ui.viewmodel.ProviderListItem

@Composable
fun ProviderAccordionCard(
    item: ProviderListItem,
    isExpanded: Boolean,
    isFallback: Boolean = false,
    fetchedModels: List<String>,
    testState: ConnectionTestState,
    fetchState: ModelFetchState,
    onToggleExpand: () -> Unit,
    onActivate: () -> Unit,
    onTest: (baseUrl: String, modelId: String, protocol: CompatibleProtocol, apiKey: String?) -> Unit,
    onFetchModels: (baseUrl: String, protocol: CompatibleProtocol, apiKey: String?) -> Unit,
    onSave: (name: String, baseUrl: String, modelId: String, protocol: CompatibleProtocol, apiKey: String?, vision: Boolean, streaming: Boolean) -> Unit,
    onDelete: (() -> Unit)?
) {
    val cfg = item.config
    val initialProtocol = cfg.resolvedProtocol()
    val providerType = cfg.resolvedProviderType()
    val isBuiltInFirebase = initialProtocol == CompatibleProtocol.FIREBASE_AI_LOGIC

    var nameDraft by remember(cfg.id, cfg.displayName) { mutableStateOf(cfg.displayName) }
    var baseUrlDraft by remember(cfg.id, cfg.baseUrl) { mutableStateOf(cfg.baseUrl) }
    var modelIdDraft by remember(cfg.id, cfg.modelId) { mutableStateOf(cfg.modelId) }
    var protocolDraft by remember(cfg.id, cfg.protocol) { mutableStateOf(initialProtocol) }
    var apiKeyDraft by remember(cfg.id) { mutableStateOf("") }
    var showApiKey by remember { mutableStateOf(false) }
    var visionDraft by remember(cfg.id, cfg.supportsVision) { mutableStateOf(cfg.supportsVision) }
    var streamingDraft by remember(cfg.id, cfg.supportsStreaming) { mutableStateOf(cfg.supportsStreaming) }
    var modelDropdownExpanded by remember { mutableStateOf(false) }
    var protocolDropdownExpanded by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(isExpanded) {
        if (!isExpanded) {
            modelDropdownExpanded = false
            protocolDropdownExpanded = false
        }
    }

    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = tween(220),
        label = "accordion_chevron_${cfg.id}"
    )

    NeumorphicFloatingCard(
        isActive = cfg.isActive,
        elevated = true,
        cornerRadius = 20.dp,
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("provider_card_${cfg.id}")
    ) {
        // Minimalist Accordion Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpand)
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .testTag("provider_header_${cfg.id}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (cfg.isActive) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = providerBrandDrawable(providerType)),
                    contentDescription = cfg.displayName,
                    tint = if (cfg.isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = cfg.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (cfg.isActive) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = EmeraldAccent.copy(alpha = 0.18f)
                        ) {
                            Text(
                                text = "Aktif",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = EmeraldAccent,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    } else if (isFallback) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "Fallback",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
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
                            .background(if (item.isConfigured) StatusSuccess else StatusWarning)
                    )
                    Text(
                        text = "${protocolDraft.shortLabel} • ${cfg.modelId}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Icon(
                imageVector = Icons.Rounded.ExpandMore,
                contentDescription = stringResource(id = R.string.cd_expand_provider),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(24.dp)
                    .rotate(chevronRotation)
            )
        }

        // Expandable Accordion Content (Default Collapsed)
        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically(animationSpec = tween(220)) + fadeIn(animationSpec = tween(180)),
            exit = shrinkVertically(animationSpec = tween(200)) + fadeOut(animationSpec = tween(140))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                    .testTag("provider_body_${cfg.id}"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))

                if (!isBuiltInFirebase) {
                    NeumorphicField(
                        label = "Provider Name",
                        value = nameDraft,
                        onValueChange = { nameDraft = it },
                        placeholder = "Contoh: OpenAI / Groq",
                        testTag = "provider_name_input_${cfg.id}"
                    )

                    NeumorphicField(
                        label = "Base URL",
                        value = baseUrlDraft,
                        onValueChange = { baseUrlDraft = it },
                        placeholder = "https://api.openai.com/v1",
                        testTag = "provider_url_input_${cfg.id}"
                    )

                    ProtocolDropdownField(
                        selected = protocolDraft,
                        expanded = protocolDropdownExpanded,
                        onExpandedChange = { protocolDropdownExpanded = it },
                        onSelect = { chosen ->
                            protocolDraft = chosen
                            protocolDropdownExpanded = false
                        },
                        availableProtocols = listOf(
                            CompatibleProtocol.OPENAI_CHAT_COMPLETIONS,
                            CompatibleProtocol.OPENAI_RESPONSES,
                            CompatibleProtocol.ANTHROPIC_MESSAGES,
                            CompatibleProtocol.GEMINI_API
                        ),
                        testTag = "provider_protocol_dropdown_${cfg.id}"
                    )

                    NeumorphicField(
                        label = if (item.maskedKey != null) "API Key (${item.maskedKey})" else "API Key",
                        value = apiKeyDraft,
                        onValueChange = { apiKeyDraft = it },
                        placeholder = if (item.maskedKey != null) "Kosongkan jika tetap" else "Masukkan API key...",
                        isSecret = !showApiKey,
                        trailingContent = {
                            IconButton(
                                onClick = { showApiKey = !showApiKey },
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("provider_toggle_key_btn_${cfg.id}")
                            ) {
                                Icon(
                                    imageVector = if (showApiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "Tampilkan API Key",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        testTag = "provider_key_input_${cfg.id}"
                    )
                }

                // Model ID + In-tree Fetched Models Selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    NeumorphicField(
                        label = "Model ID",
                        value = modelIdDraft,
                        onValueChange = { modelIdDraft = it },
                        placeholder = "gpt-4o-mini",
                        trailingContent = if (fetchedModels.isNotEmpty()) {
                            {
                                val modelArrowRotation by animateFloatAsState(
                                    targetValue = if (modelDropdownExpanded) 180f else 0f,
                                    animationSpec = tween(180),
                                    label = "model_arrow_${cfg.id}"
                                )
                                IconButton(
                                    onClick = { modelDropdownExpanded = !modelDropdownExpanded },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "Pilih dari daftar model",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.rotate(modelArrowRotation)
                                    )
                                }
                            }
                        } else null,
                        testTag = "provider_model_input_${cfg.id}"
                    )

                    FetchedModelsInlinePicker(
                        expanded = modelDropdownExpanded && fetchedModels.isNotEmpty(),
                        models = fetchedModels,
                        selectedModelId = modelIdDraft,
                        onSelectModel = { modelName ->
                            modelIdDraft = modelName
                            modelDropdownExpanded = false
                        }
                    )

                    if (!isBuiltInFirebase) {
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
                            Switch(checked = visionDraft, onCheckedChange = { visionDraft = it })
                        }
                    }
                }

                // Live status banners for Test Connection / Model Fetch
                ConnectionAndFetchFeedback(
                    providerId = cfg.id,
                    testState = testState,
                    fetchState = fetchState
                )

                // Compact one-hand action buttons
                if (!isBuiltInFirebase) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NeumorphicRaisedButton(
                            onClick = {
                                onFetchModels(
                                    baseUrlDraft,
                                    protocolDraft,
                                    apiKeyDraft.takeIf { it.isNotBlank() }
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("fetch_models_btn_${cfg.id}")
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
                                Text(
                                    text = "Fetch Models",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        NeumorphicRaisedButton(
                            onClick = {
                                onTest(
                                    baseUrlDraft,
                                    modelIdDraft,
                                    protocolDraft,
                                    apiKeyDraft.takeIf { it.isNotBlank() }
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("test_connection_btn_${cfg.id}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.NetworkCheck,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Test",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isBuiltInFirebase) {
                        NeumorphicRaisedButton(
                            onClick = {
                                onSave(
                                    nameDraft,
                                    baseUrlDraft,
                                    modelIdDraft,
                                    protocolDraft,
                                    apiKeyDraft.takeIf { it.isNotBlank() },
                                    visionDraft,
                                    streamingDraft
                                )
                                apiKeyDraft = ""
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("save_provider_btn_${cfg.id}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Save,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text("Save Provider", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                        }
                    } else {
                        NeumorphicRaisedButton(
                            onClick = { onTest(baseUrlDraft, modelIdDraft, protocolDraft, null) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text("Test", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    NeumorphicRaisedButton(
                        onClick = onActivate,
                        enabled = !cfg.isActive,
                        primaryAccent = !cfg.isActive,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("activate_provider_btn_${cfg.id}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (cfg.isActive) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = EmeraldAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = if (cfg.isActive) "Aktif" else "Aktifkan",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (cfg.isActive) EmeraldAccent else MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }

                    if (onDelete != null) {
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("delete_provider_btn_${cfg.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Hapus provider",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm && onDelete != null) {
        val statusNote = when {
            cfg.isActive -> "Provider ini sedang menjadi Primary Model aktif dan akan dialihkan otomatis ke Gemini 3.8 Flash."
            isFallback -> "Provider ini sedang dipilih sebagai Fallback Model dan akan dikosongkan jika dihapus."
            else -> "API Key terenkripsi milik provider ini juga akan dihapus dari Keystore."
        }
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Hapus ${cfg.displayName}?") },
            text = {
                Text("Anda yakin ingin menghapus custom provider ini? $statusNote")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_provider_btn_${cfg.id}")
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirm = false },
                    modifier = Modifier.testTag("cancel_delete_provider_btn_${cfg.id}")
                ) {
                    Text("Batal")
                }
            },
            modifier = Modifier.testTag("confirm_delete_provider_dialog")
        )
    }
}

fun providerBrandDrawable(type: ProviderType): Int = when (type) {
    ProviderType.FIREBASE_GEMINI,
    ProviderType.GEMINI_API -> R.drawable.ic_provider_gemini
    ProviderType.OPENAI -> R.drawable.ic_provider_openai
    ProviderType.ANTHROPIC -> R.drawable.ic_provider_anthropic
    ProviderType.DEEPSEEK -> R.drawable.ic_provider_deepseek
    ProviderType.OPENROUTER -> R.drawable.ic_provider_openrouter
    ProviderType.QWEN -> R.drawable.ic_provider_qwen
    ProviderType.MINIMAX -> R.drawable.ic_provider_minimax
    ProviderType.OPENAI_COMPATIBLE -> R.drawable.ic_provider_custom
}

@Composable
fun NeumorphicField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    isSecret: Boolean = false,
    trailingContent: (@Composable () -> Unit)? = null,
    testTag: String? = null
) {
    var focused by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        NeumorphicInsetContainer(
            cornerRadius = 14.dp,
            isFocused = focused,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        singleLine = true,
                        visualTransformation = if (isSecret) PasswordVisualTransformation() else VisualTransformation.None,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { focused = it.isFocused }
                            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                    )
                }
                if (trailingContent != null) {
                    Spacer(modifier = Modifier.width(6.dp))
                    trailingContent()
                }
            }
        }
    }
}

@Composable
fun ProtocolDropdownField(
    selected: CompatibleProtocol,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelect: (CompatibleProtocol) -> Unit,
    availableProtocols: List<CompatibleProtocol>,
    testTag: String? = null
) {
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(180),
        label = "protocol_arrow"
    )

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Compatible Protocol",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        NeumorphicInsetContainer(
            cornerRadius = 14.dp,
            isFocused = expanded,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable { onExpandedChange(!expanded) }
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = selected.label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Pilih protokol",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(arrowRotation)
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
                availableProtocols.forEach { protocol ->
                    val isSelected = protocol == selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isSelected) EmeraldAccent.copy(alpha = 0.14f)
                                else androidx.compose.ui.graphics.Color.Transparent
                            )
                            .clickable { onSelect(protocol) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = protocol.label,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isSelected) EmeraldAccent else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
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

@Composable
fun FetchedModelsInlinePicker(
    expanded: Boolean,
    models: List<String>,
    selectedModelId: String,
    onSelectModel: (String) -> Unit
) {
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
                    .heightIn(max = 200.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                models.take(40).forEach { modelName ->
                    val isSelected = modelName == selectedModelId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isSelected) EmeraldAccent.copy(alpha = 0.14f)
                                else androidx.compose.ui.graphics.Color.Transparent
                            )
                            .clickable { onSelectModel(modelName) }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = modelName,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isSelected) EmeraldAccent else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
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

@Composable
fun ConnectionAndFetchFeedback(
    providerId: String,
    testState: ConnectionTestState,
    fetchState: ModelFetchState
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when (testState) {
            is ConnectionTestState.Testing -> if (testState.providerId == providerId) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = EmeraldAccent)
                    Text("Menguji koneksi ke provider...", style = MaterialTheme.typography.bodySmall)
                }
            }
            is ConnectionTestState.Success -> if (testState.providerId == providerId) {
                Text(testState.message, style = MaterialTheme.typography.bodySmall, color = StatusSuccess)
            }
            is ConnectionTestState.Failure -> if (testState.providerId == providerId) {
                Text(testState.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            ConnectionTestState.Idle -> Unit
        }

        when (fetchState) {
            is ModelFetchState.Loading -> if (fetchState.providerId == providerId) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = EmeraldAccent)
                    Text("Mengambil daftar model...", style = MaterialTheme.typography.bodySmall)
                }
            }
            is ModelFetchState.Loaded -> if (fetchState.providerId == providerId) {
                Text(
                    text = "${fetchState.models.size} model tersedia — ketuk panah dropdown di kolom Model ID untuk memilih.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusSuccess
                )
            }
            is ModelFetchState.Error -> if (fetchState.providerId == providerId) {
                Text(fetchState.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            ModelFetchState.Idle -> Unit
        }
    }
}
