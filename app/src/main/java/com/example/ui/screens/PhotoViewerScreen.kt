package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ExportMode
import com.example.data.FolderEntity
import com.example.data.MediaItemEntity
import com.example.data.VaultMediaLoader
import com.example.data.VaultStorageManager
import com.example.ui.components.ExportModeDialog
import com.example.ui.components.FolderPickerDialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PhotoViewerScreen(
    items: List<MediaItemEntity>,
    startIndex: Int,
    folders: List<FolderEntity>,
    mediaLoader: VaultMediaLoader,
    onClose: () -> Unit,
    onToggleFavorite: (MediaItemEntity) -> Unit,
    onMoveToFolder: (MediaItemEntity, String?) -> Unit,
    onExport: (MediaItemEntity, ExportMode) -> Unit,
    onShare: (MediaItemEntity) -> Unit,
    onTrash: (MediaItemEntity) -> Unit
) {
    BackHandler { onClose() }

    val pagerState = rememberPagerState(
        initialPage = startIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)),
        pageCount = { items.size }
    )
    var showChrome by remember { mutableStateOf(true) }
    var showInfoDialog by remember { mutableStateOf(false) }
    var showMoveDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }

    val currentItem = items.getOrNull(pagerState.currentPage) ?: return
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.forLanguageTag("es")) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val item = items[page]
            ZoomableEncryptedPhoto(
                item = item,
                mediaLoader = mediaLoader,
                onTap = { showChrome = !showChrome }
            )
        }

        // Top HUD
        AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Cerrar", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentItem.originalName,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${dateFormat.format(Date(currentItem.originalDate))} · ${VaultStorageManager.formatBytes(currentItem.plainSizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.75f)
                    )
                }
                IconButton(onClick = { showInfoDialog = true }) {
                    Icon(Icons.Default.Info, "Detalles", tint = Color.White)
                }
            }
        }

        // Bottom HUD
        AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.7f))
                    .navigationBarsPadding()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { onToggleFavorite(currentItem) }) {
                    Icon(
                        imageVector = if (currentItem.isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = "Favorito",
                        tint = if (currentItem.isFavorite) Color(0xFF38BDF8) else Color.White
                    )
                }
                IconButton(onClick = { showMoveDialog = true }) {
                    Icon(Icons.AutoMirrored.Filled.DriveFileMove, "Mover a carpeta", tint = Color.White)
                }
                IconButton(onClick = { showExportDialog = true }) {
                    Icon(Icons.Default.FileUpload, "Exportar", tint = Color.White)
                }
                IconButton(onClick = { onShare(currentItem) }) {
                    Icon(Icons.Default.Share, "Compartir", tint = Color.White)
                }
                IconButton(onClick = { onTrash(currentItem) }) {
                    Icon(Icons.Default.Delete, "Eliminar a papelera", tint = Color(0xFFF87171))
                }
            }
        }
    }

    if (showInfoDialog) {
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            title = { Text("Detalles del archivo cifrado") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    InfoLine("Nombre", currentItem.originalName)
                    InfoLine("Carpeta", currentItem.logicalPath)
                    InfoLine("Fecha original", dateFormat.format(Date(currentItem.originalDate)))
                    InfoLine("Fecha importación", dateFormat.format(Date(currentItem.importedAt)))
                    InfoLine("Tamaño original", VaultStorageManager.formatBytes(currentItem.plainSizeBytes))
                    InfoLine("Tamaño cifrado", VaultStorageManager.formatBytes(currentItem.encryptedSizeBytes))
                    InfoLine("Resolución", if (currentItem.width > 0) "${currentItem.width} × ${currentItem.height}" else "No disponible")
                    InfoLine("Cifrado", "${currentItem.encryptionAlgo} (v${currentItem.encryptionVersion})")
                    InfoLine("SHA-256", currentItem.sha256Hash.take(20) + "…")
                }
            },
            confirmButton = {
                TextButton(onClick = { showInfoDialog = false }) { Text("Cerrar") }
            }
        )
    }

    if (showMoveDialog) {
        FolderPickerDialog(
            title = "Mover a otra carpeta",
            folders = folders,
            onDismiss = { showMoveDialog = false },
            onSelect = { folderId ->
                showMoveDialog = false
                onMoveToFolder(currentItem, folderId)
            }
        )
    }

    if (showExportDialog) {
        ExportModeDialog(
            title = "Exportar fotografía",
            itemCountLabel = "'${currentItem.originalName}'",
            onDismiss = { showExportDialog = false },
            onConfirm = { mode ->
                showExportDialog = false
                onExport(currentItem, mode)
            }
        )
    }
}

@Composable
private fun ZoomableEncryptedPhoto(
    item: MediaItemEntity,
    mediaLoader: VaultMediaLoader,
    onTap: () -> Unit
) {
    var bitmap by remember(item.id) { mutableStateOf<Bitmap?>(null) }
    var scale by remember(item.id) { mutableFloatStateOf(1f) }
    var offset by remember(item.id) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(item.id) {
        bitmap = mediaLoader.loadFullPhoto(item)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(item.id) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = {
                        if (scale > 1.2f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.6f
                        }
                    }
                )
            }
            .pointerInput(item.id) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(1f, 5f)
                    scale = newScale
                    offset = if (newScale > 1.01f) {
                        Offset(offset.x + pan.x, offset.y + pan.y)
                    } else {
                        Offset.Zero
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val loaded = bitmap
        if (loaded != null && !loaded.isRecycled) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = item.originalName,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    )
            )
        } else {
            CircularProgressIndicator(modifier = Modifier.size(36.dp), color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall)
    }
}
