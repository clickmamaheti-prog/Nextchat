package com.example.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.local.AttachmentType
import com.example.data.local.EntityJsonCodec
import com.example.ui.components.NeumorphicFloatingCard
import com.example.ui.theme.EmeraldAccent
import com.example.ui.viewmodel.ChatViewModel
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class LibraryMediaItem(
    val id: String,
    val conversationId: String,
    val title: String,
    val subtitle: String,
    val localPath: String,
    val isImage: Boolean,
    val isAiGenerated: Boolean,
    val isPdf: Boolean,
    val createdAt: Long
)

@Composable
fun LibraryScreen(
    viewModel: ChatViewModel,
    onOpenConversation: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val mediaMessages by viewModel.mediaMessages.collectAsStateWithLifecycle()

    val libraryItems = remember(mediaMessages) {
        val items = mutableListOf<LibraryMediaItem>()
        mediaMessages.forEach { msg ->
            val genPath = msg.generatedImagePath
            if (!genPath.isNullOrBlank() && File(genPath).exists()) {
                items.add(
                    LibraryMediaItem(
                        id = "gen_${msg.id}",
                        conversationId = msg.conversationId,
                        title = "Gambar AI (${msg.modelId.ifBlank { "NexaChat" }})",
                        subtitle = msg.content.replace("\n", " ").take(80).ifBlank { "Gambar hasil generasi AI" },
                        localPath = genPath,
                        isImage = true,
                        isAiGenerated = true,
                        isPdf = false,
                        createdAt = msg.createdAt
                    )
                )
            }
            EntityJsonCodec.decodeAttachments(msg.attachmentsJson).forEach { att ->
                if (File(att.localPath).exists()) {
                    items.add(
                        LibraryMediaItem(
                            id = "att_${msg.id}_${att.id}",
                            conversationId = msg.conversationId,
                            title = att.displayName,
                            subtitle = "${(att.sizeBytes / 1024).coerceAtLeast(1)} KB • ${att.mimeType}",
                            localPath = att.localPath,
                            isImage = att.type == AttachmentType.IMAGE,
                            isAiGenerated = false,
                            isPdf = att.type == AttachmentType.PDF,
                            createdAt = msg.createdAt
                        )
                    )
                }
            }
        }
        items
    }

    var previewItem by remember { mutableStateOf<LibraryMediaItem?>(null) }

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
                    modifier = Modifier.testTag("library_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Library",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Gambar AI, foto & dokumen dari percakapan Anda",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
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
            if (libraryItems.isEmpty()) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 420.dp)
                        .padding(32.dp)
                        .align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    NeumorphicFloatingCard(elevated = true, cornerRadius = 24.dp, contentPadding = PaddingValues(18.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.PermMedia,
                            contentDescription = null,
                            tint = EmeraldAccent,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Library Masih Kosong",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Unggah gambar, dokumen PDF, atau buat gambar AI di halaman Chat untuk melihat arsipnya di sini.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                ) {
                    items(libraryItems, key = { it.id }) { item ->
                        NeumorphicFloatingCard(
                            elevated = true,
                            cornerRadius = 18.dp,
                            onClick = {
                                if (item.isImage) previewItem = item else onOpenConversation(item.conversationId)
                            },
                            contentPadding = PaddingValues(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (item.isImage) {
                                    AsyncImage(
                                        model = File(item.localPath),
                                        contentDescription = item.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(58.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(58.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(EmeraldAccent.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (item.isPdf) Icons.Rounded.PictureAsPdf else Icons.Rounded.Description,
                                            contentDescription = null,
                                            tint = EmeraldAccent,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (item.isAiGenerated) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = EmeraldAccent.copy(alpha = 0.16f)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.AutoAwesome,
                                                        contentDescription = null,
                                                        tint = EmeraldAccent,
                                                        modifier = Modifier.size(11.dp)
                                                    )
                                                    Text(
                                                        text = "AI",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = EmeraldAccent
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Text(
                                        text = item.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = formatDate(item.createdAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                    )
                                }

                                IconButton(
                                    onClick = { shareLibraryFile(context, File(item.localPath), item.isImage) },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = "Bagikan",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val currentPreview = previewItem
    if (currentPreview != null) {
        AlertDialog(
            onDismissRequest = { previewItem = null },
            title = {
                Text(
                    text = currentPreview.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AsyncImage(
                        model = File(currentPreview.localPath),
                        contentDescription = currentPreview.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                    Text(
                        text = currentPreview.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        previewItem = null
                        onOpenConversation(currentPreview.conversationId)
                    }
                ) {
                    Text("Buka Chat")
                }
            },
            dismissButton = {
                TextButton(onClick = { previewItem = null }) {
                    Text("Tutup")
                }
            }
        )
    }
}

private fun formatDate(ts: Long): String =
    SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(ts))

private fun shareLibraryFile(context: Context, file: File, isImage: Boolean) {
    runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = if (isImage) "image/*" else "*/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Bagikan file"))
    }
}
