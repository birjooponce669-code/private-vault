package com.example.ui.screens

import android.media.MediaPlayer
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.ExportMode
import com.example.data.FolderEntity
import com.example.data.MediaItemEntity
import com.example.data.VaultStorageManager
import com.example.security.EncryptedMediaDataSource
import com.example.security.VaultCryptoEngine
import com.example.ui.components.ExportModeDialog
import com.example.ui.components.FolderPickerDialog
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.delay

/**
 * Fullscreen internal video player streaming directly from AES-256-GCM encrypted chunks
 * via EncryptedMediaDataSource. Zero plaintext bytes are ever written to disk.
 */
@Composable
fun VideoPlayerScreen(
    item: MediaItemEntity,
    folders: List<FolderEntity>,
    storageManager: VaultStorageManager,
    cryptoEngine: VaultCryptoEngine,
    onClose: () -> Unit,
    onToggleFavorite: (MediaItemEntity) -> Unit,
    onMoveToFolder: (MediaItemEntity, String?) -> Unit,
    onExport: (MediaItemEntity, ExportMode) -> Unit,
    onShare: (MediaItemEntity) -> Unit,
    onTrash: (MediaItemEntity) -> Unit
) {
    BackHandler { onClose() }

    var showControls by remember { mutableStateOf(true) }
    var isPrepared by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var positionMs by remember { mutableIntStateOf(0) }
    var durationMs by remember { mutableIntStateOf(item.durationMs.toInt().coerceAtLeast(0)) }
    var volume by remember { mutableFloatStateOf(1f) }
    var isMuted by remember { mutableStateOf(false) }
    var showMoveDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }

    val mediaPlayerRef = remember { mutableStateOf<MediaPlayer?>(null) }
    val dataSourceRef = remember { mutableStateOf<EncryptedMediaDataSource?>(null) }

    LaunchedEffect(isPlaying, isPrepared) {
        while (isPrepared && isPlaying) {
            mediaPlayerRef.value?.let { mp ->
                try {
                    positionMs = mp.currentPosition
                } catch (_: Exception) {
                }
            }
            delay(250L)
        }
    }

    DisposableEffect(item.id) {
        onDispose {
            try {
                mediaPlayerRef.value?.stop()
            } catch (_: Exception) {
            }
            try {
                mediaPlayerRef.value?.release()
            } catch (_: Exception) {
            }
            mediaPlayerRef.value = null
            try {
                dataSourceRef.value?.close()
            } catch (_: Exception) {
            }
            dataSourceRef.value = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable { showControls = !showControls },
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { ctx ->
                SurfaceView(ctx).apply {
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) {
                            try {
                                mediaPlayerRef.value?.let { oldMp ->
                                    try { oldMp.stop() } catch (_: Exception) {}
                                    try { oldMp.release() } catch (_: Exception) {}
                                }
                                mediaPlayerRef.value = null
                                dataSourceRef.value?.let { oldSrc ->
                                    try { oldSrc.close() } catch (_: Exception) {}
                                }
                                dataSourceRef.value = null

                                val blob = storageManager.blobFile(item.encryptedFileName)
                                if (!blob.exists()) {
                                    errorMessage = "No se encontró el archivo cifrado del video."
                                    return
                                }
                                val resumePos = positionMs
                                val src = EncryptedMediaDataSource(blob, cryptoEngine)
                                dataSourceRef.value = src
                                val mp = MediaPlayer().apply {
                                    setDisplay(holder)
                                    setDataSource(src)
                                    setVolume(if (isMuted) 0f else volume, if (isMuted) 0f else volume)
                                    setOnPreparedListener { player ->
                                        isPrepared = true
                                        durationMs = player.duration.coerceAtLeast(0)
                                        if (resumePos in 1 until durationMs) {
                                            player.seekTo(resumePos)
                                        }
                                        player.start()
                                        isPlaying = true
                                    }
                                    setOnCompletionListener {
                                        isPlaying = false
                                        positionMs = durationMs
                                    }
                                    setOnErrorListener { _, _, _ ->
                                        errorMessage = "Este formato de video no es compatible con el reproductor de este dispositivo."
                                        isPrepared = false
                                        isPlaying = false
                                        true
                                    }
                                    prepareAsync()
                                }
                                mediaPlayerRef.value = mp
                            } catch (e: Exception) {
                                errorMessage = "No se pudo descifrar o reproducir este video: ${e.message ?: "formato no compatible"}"
                            }
                        }

                        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit

                        override fun surfaceDestroyed(holder: SurfaceHolder) {
                            try {
                                mediaPlayerRef.value?.let { mp ->
                                    if (isPrepared) positionMs = mp.currentPosition
                                    mp.pause()
                                    mp.release()
                                }
                            } catch (_: Exception) {
                            }
                            mediaPlayerRef.value = null
                            try {
                                dataSourceRef.value?.close()
                            } catch (_: Exception) {
                            }
                            dataSourceRef.value = null
                            isPrepared = false
                            isPlaying = false
                        }
                    })
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (!isPrepared && errorMessage == null) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                Text("Descifrando en memoria…", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f))
            }
        }

        errorMessage?.let { err ->
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = Color.Black.copy(alpha = 0.82f),
                modifier = Modifier.padding(24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.ErrorOutline, null, tint = Color(0xFFF87171), modifier = Modifier.size(40.dp))
                    Text(err, color = Color.White, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                }
            }
        }

        // Top Bar
        AnimatedVisibility(
            visible = showControls,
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
                        text = item.originalName,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${VaultStorageManager.formatBytes(item.plainSizeBytes)} · ${item.logicalPath}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.75f)
                    )
                }
            }
        }

        // Center playback controls
        AnimatedVisibility(visible = showControls && isPrepared, enter = fadeIn(), exit = fadeOut()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = {
                        mediaPlayerRef.value?.let { mp ->
                            val target = (mp.currentPosition - 10_000).coerceAtLeast(0)
                            mp.seekTo(target)
                            positionMs = target
                        }
                    },
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.6f),
                    modifier = Modifier.size(54.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Replay10, "Retroceder 10s", tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                }
                Surface(
                    onClick = {
                        mediaPlayerRef.value?.let { mp ->
                            if (isPlaying) {
                                mp.pause()
                                isPlaying = false
                            } else {
                                mp.start()
                                isPlaying = true
                            }
                        }
                    },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
                    modifier = Modifier.size(68.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pausar" else "Reproducir",
                            tint = Color.White,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
                Surface(
                    onClick = {
                        mediaPlayerRef.value?.let { mp ->
                            val target = (mp.currentPosition + 10_000).coerceAtMost(durationMs)
                            mp.seekTo(target)
                            positionMs = target
                        }
                    },
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.6f),
                    modifier = Modifier.size(54.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Forward10, "Adelantar 10s", tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                }
            }
        }

        // Bottom Controls + Seek + Volume + Actions
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (isPrepared && durationMs > 0) {
                    Slider(
                        value = positionMs.toFloat().coerceIn(0f, durationMs.toFloat()),
                        onValueChange = { pos ->
                            positionMs = pos.toInt()
                            mediaPlayerRef.value?.seekTo(positionMs)
                        },
                        valueRange = 0f..durationMs.toFloat(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${VaultStorageManager.formatDuration(positionMs.toLong())} / ${VaultStorageManager.formatDuration(durationMs.toLong())}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = Color.White
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    isMuted = !isMuted
                                    val v = if (isMuted) 0f else volume
                                    mediaPlayerRef.value?.setVolume(v, v)
                                }
                            ) {
                                Icon(
                                    if (isMuted || volume == 0f) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = "Silenciar",
                                    tint = Color.White
                                )
                            }
                            Slider(
                                value = if (isMuted) 0f else volume,
                                onValueChange = { v ->
                                    volume = v
                                    isMuted = v == 0f
                                    mediaPlayerRef.value?.setVolume(v, v)
                                },
                                modifier = Modifier.width(100.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    IconButton(onClick = { onToggleFavorite(item) }) {
                        Icon(
                            if (item.isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                            "Favorito",
                            tint = if (item.isFavorite) Color(0xFF38BDF8) else Color.White
                        )
                    }
                    IconButton(onClick = { showMoveDialog = true }) {
                        Icon(Icons.AutoMirrored.Filled.DriveFileMove, "Mover", tint = Color.White)
                    }
                    IconButton(onClick = { showExportDialog = true }) {
                        Icon(Icons.Default.FileUpload, "Exportar", tint = Color.White)
                    }
                    IconButton(onClick = { onShare(item) }) {
                        Icon(Icons.Default.Share, "Compartir", tint = Color.White)
                    }
                    IconButton(onClick = { onTrash(item) }) {
                        Icon(Icons.Default.Delete, "Eliminar a papelera", tint = Color(0xFFF87171))
                    }
                }
            }
        }
    }

    if (showMoveDialog) {
        FolderPickerDialog(
            title = "Mover video",
            folders = folders,
            onDismiss = { showMoveDialog = false },
            onSelect = { folderId ->
                showMoveDialog = false
                onMoveToFolder(item, folderId)
            }
        )
    }

    if (showExportDialog) {
        ExportModeDialog(
            title = "Exportar video",
            itemCountLabel = "'${item.originalName}'",
            onDismiss = { showExportDialog = false },
            onConfirm = { mode ->
                showExportDialog = false
                onExport(item, mode)
            }
        )
    }
}
