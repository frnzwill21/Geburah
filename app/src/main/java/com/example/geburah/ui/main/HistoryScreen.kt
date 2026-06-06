package com.example.geburah.ui.main

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.example.geburah.data.db.DownloadEntity
import com.example.geburah.theme.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun HistoryScreen(
    viewModel: MainScreenViewModel,
    modifier: Modifier = Modifier
) {
    val allDownloads by viewModel.allDownloads.collectAsState()
    val completedDownloads = allDownloads.filter { it.status == "COMPLETED" || it.status == "FAILED" }

    var selectedPlayerMedia by remember { mutableStateOf<DownloadEntity?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        if (completedDownloads.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "No download history found",
                    color = TextMuted,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Downloads will appear here after completion",
                    color = TextMuted.copy(alpha = 0.6f),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(completedDownloads) { download ->
                    HistoryItemRow(
                        download = download,
                        onPlayClick = { selectedPlayerMedia = download },
                        onDeleteClick = { viewModel.deleteDownload(download.id, download.filePath) }
                    )
                }
            }
        }

        // Built-in Player overlay
        selectedPlayerMedia?.let { download ->
            if (File(download.filePath).exists()) {
                MediaPlayerDialog(
                    filePath = download.filePath,
                    mimeType = download.mimeType,
                    onDismiss = { selectedPlayerMedia = null }
                )
            } else {
                AlertDialog(
                    onDismissRequest = { selectedPlayerMedia = null },
                    title = { Text("File not found", color = TextWhite) },
                    text = { Text("The local file was deleted or moved.", color = TextMuted) },
                    confirmButton = {
                        TextButton(onClick = {
                            viewModel.deleteDownload(download.id, "")
                            selectedPlayerMedia = null
                        }) {
                            Text("Remove from History", color = Color.Red)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { selectedPlayerMedia = null }) {
                            Text("Cancel", color = TextWhite)
                        }
                    },
                    containerColor = DarkSurface
                )
            }
        }
    }
}

@Composable
fun HistoryItemRow(
    download: DownloadEntity,
    onPlayClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val context = LocalContext.current
    val isFailed = download.status == "FAILED"
    
    val platformColor = when (download.platform) {
        "youtube" -> YoutubeRed
        "instagram" -> InstagramPink
        "tiktok" -> TiktokCyan
        else -> NeonIndigo
    }

    val formattedDate = remember(download.timestamp) {
        val sdf = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
        sdf.format(Date(download.timestamp))
    }

    val formattedSize = remember(download.fileSize) {
        val kb = download.fileSize / 1024f
        val mb = kb / 1024f
        if (mb >= 1f) {
            String.format(Locale.US, "%.2f MB", mb)
        } else {
            String.format(Locale.US, "%.1f KB", kb)
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, DarkBorder, RoundedCornerShape(14.dp)),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Thumbnail / Icon
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .background(DarkBorder, RoundedCornerShape(8.dp))
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !isFailed) { onPlayClick() }
            ) {
                if (isFailed) {
                    Text(
                        text = "!",
                        color = Color.Red,
                        fontWeight = FontWeight.Bold,
                        fontSize = 24.sp,
                        modifier = Modifier.align(Alignment.Center)
                    )
                } else if (download.thumbnailUrl != null) {
                    AsyncImage(
                        model = download.thumbnailUrl,
                        contentDescription = "Thumbnail",
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Play",
                        tint = platformColor,
                        modifier = Modifier
                            .size(32.dp)
                            .align(Alignment.Center)
                    )
                }
            }

            // Info column
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .background(platformColor.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                            .border(0.5.dp, platformColor, RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = download.platform.uppercase(),
                            color = platformColor,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    
                    Text(
                        text = formattedDate,
                        fontSize = 11.sp,
                        color = TextMuted
                    )
                }

                Text(
                    text = download.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (!isFailed) {
                    Text(
                        text = formattedSize,
                        fontSize = 12.sp,
                        color = TextMuted
                    )
                } else {
                    Text(
                        text = "Download Failed",
                        fontSize = 12.sp,
                        color = Color.Red,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Action Buttons
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isFailed) {
                    // Share Button
                    IconButton(
                        onClick = { shareFile(context, download.filePath, download.mimeType) },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Share File",
                            tint = NeonIndigo,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Delete Button
                IconButton(
                    onClick = onDeleteClick,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete Item",
                        tint = Color.Red.copy(alpha = 0.8f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

private fun shareFile(context: Context, filePath: String, mimeType: String) {
    try {
        val file = File(filePath)
        if (!file.exists()) return

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )

        val shareIntent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_STREAM, uri)
            type = mimeType
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        context.startActivity(Intent.createChooser(shareIntent, "Share Media"))
    } catch (e: Exception) {
        e.printStackTrace()
    }
}
