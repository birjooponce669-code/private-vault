package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.FolderEntity
import com.example.data.MediaItemEntity
import com.example.data.MediaType
import com.example.data.VaultMediaLoader
import com.example.ui.SortOrder
import com.example.ui.components.EmptyVaultState
import com.example.ui.components.ExportModeDialog
import com.example.ui.components.FolderPickerDialog
import com.example.ui.components.MediaGridTile
import com.example.data.ExportMode

@Composable
fun MediaGridScreen(
    mediaType: String,
    allMedia: List<MediaItemEntity>,
    folders: List<FolderEntity>,
    sortOrder: SortOrder,
    searchQuery: String,
    favoritesOnly: Boolean,
    mediaLoader: VaultMediaLoader,
    onSortChange: (SortOrder) -> Unit,
    onSearchChange: (String) -> Unit,
    onFavoritesToggle: (Boolean) -> Unit,
    onOpenItem: (filteredList: List<MediaItemEntity>, index: Int) -> Unit,
    onImportClick: () -> Unit,
    onMoveBatch: (List<String>, String?) -> Unit,
    onCopyBatch: (List<String>, String?) -> Unit,
    onFavoriteBatch: (List<String>, Boolean) -> Unit,
    onTrashBatch: (List<String>) -> Unit,
    onExportBatch: (List<MediaItemEntity>, ExportMode) -> Unit
) {
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var showMoveDialog by remember { mutableStateOf(false) }
    var showCopyDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    val selectionMode = selectedIds.isNotEmpty()

    if (selectionMode) {
        BackHandler { selectedIds = emptySet() }
    }

    val isVideoScreen = mediaType == MediaType.VIDEO
    val filtered = remember(allMedia, mediaType, sortOrder, searchQuery, favoritesOnly) {
        val base = allMedia.filter { item ->
            item.mediaType == mediaType &&
                (!favoritesOnly || item.isFavorite) &&
                (searchQuery.isBlank() ||
                    item.originalName.contains(searchQuery, ignoreCase = true) ||
                    item.logicalPath.contains(searchQuery, ignoreCase = true))
        }
        when (sortOrder) {
            SortOrder.DATE_DESC -> base.sortedByDescending { it.originalDate }
            SortOrder.DATE_ASC -> base.sortedBy { it.originalDate }
            SortOrder.NAME_ASC -> base.sortedBy { it.originalName.lowercase() }
            SortOrder.SIZE_DESC -> base.sortedByDescending { it.plainSizeBytes }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header or Multi-Select Action Bar
        if (selectionMode) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { selectedIds = emptySet() }) {
                        Icon(Icons.Default.Close, "Cancelar selección")
                    }
                    Text(
                        text = "${selectedIds.size} sel.",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        selectedIds = if (selectedIds.size == filtered.size) emptySet() else filtered.map { it.id }.toSet()
                    }) {
                        Icon(Icons.Default.SelectAll, "Seleccionar todo")
                    }
                    IconButton(onClick = {
                        onFavoriteBatch(selectedIds.toList(), true)
                        selectedIds = emptySet()
                    }) {
                        Icon(Icons.Default.Favorite, "Favorito")
                    }
                    IconButton(onClick = { showMoveDialog = true }) {
                        Icon(Icons.AutoMirrored.Filled.DriveFileMove, "Mover a carpeta")
                    }
                    IconButton(onClick = { showCopyDialog = true }) {
                        Icon(Icons.Default.ContentCopy, "Copiar a carpeta")
                    }
                    IconButton(onClick = { showExportDialog = true }) {
                        Icon(Icons.Default.FileUpload, "Exportar")
                    }
                    IconButton(onClick = {
                        onTrashBatch(selectedIds.toList())
                        selectedIds = emptySet()
                    }) {
                        Icon(Icons.Default.Delete, "Mover a papelera", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isVideoScreen) "Videos (${filtered.size})" else "Fotografías (${filtered.size})",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    IconButton(
                        onClick = {
                            if (filtered.isNotEmpty()) selectedIds = setOf(filtered.first().id)
                        }
                    ) {
                        Icon(Icons.Default.SelectAll, contentDescription = "Seleccionar varios")
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text(if (isVideoScreen) "Buscar videos…" else "Buscar fotografías…") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    trailingIcon = if (searchQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Default.Close, "Limpiar búsqueda")
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("media_search_input")
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = favoritesOnly,
                            onClick = { onFavoritesToggle(!favoritesOnly) },
                            label = { Text("Favoritos") },
                            leadingIcon = {
                                Icon(
                                    if (favoritesOnly) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                                    null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                    items(SortOrder.entries) { order ->
                        FilterChip(
                            selected = sortOrder == order,
                            onClick = { onSortChange(order) },
                            label = { Text(order.labelEs) }
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyVaultState(
                    icon = if (isVideoScreen) Icons.Default.Videocam else Icons.Default.Photo,
                    title = if (searchQuery.isNotBlank() || favoritesOnly) {
                        "Sin resultados"
                    } else if (isVideoScreen) {
                        "Aún no hay videos protegidos"
                    } else {
                        "Aún no hay fotografías protegidas"
                    },
                    subtitle = if (searchQuery.isNotBlank() || favoritesOnly) {
                        "Prueba ajustando tu búsqueda o filtros."
                    } else {
                        "Importa archivos desde la galería o Google Fotos para cifrarlos localmente con AES-256-GCM."
                    },
                    actionLabel = if (searchQuery.isBlank() && !favoritesOnly) "Importar ahora" else null,
                    onAction = if (searchQuery.isBlank() && !favoritesOnly) onImportClick else null
                )
            }
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val cols = when {
                    maxWidth >= 840.dp -> 6
                    maxWidth >= 600.dp -> 4
                    else -> 3
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(cols),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 92.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(filtered, key = { _, item -> item.id }) { index, item ->
                        MediaGridTile(
                            item = item,
                            mediaLoader = mediaLoader,
                            isSelected = item.id in selectedIds,
                            selectionMode = selectionMode,
                            onClick = { onOpenItem(filtered, index) },
                            onLongClick = {
                                selectedIds = if (item.id in selectedIds) selectedIds - item.id else selectedIds + item.id
                            }
                        )
                    }
                }
            }
        }
    }

    if (showMoveDialog) {
        FolderPickerDialog(
            title = "Mover ${selectedIds.size} archivo(s)",
            folders = folders,
            onDismiss = { showMoveDialog = false },
            onSelect = { folderId ->
                showMoveDialog = false
                onMoveBatch(selectedIds.toList(), folderId)
                selectedIds = emptySet()
            }
        )
    }

    if (showCopyDialog) {
        FolderPickerDialog(
            title = "Copiar ${selectedIds.size} archivo(s)",
            folders = folders,
            onDismiss = { showCopyDialog = false },
            onSelect = { folderId ->
                showCopyDialog = false
                onCopyBatch(selectedIds.toList(), folderId)
                selectedIds = emptySet()
            }
        )
    }

    if (showExportDialog) {
        val itemsToExport = filtered.filter { it.id in selectedIds }
        ExportModeDialog(
            title = "Exportar archivos",
            itemCountLabel = "${itemsToExport.size} archivo(s)",
            onDismiss = { showExportDialog = false },
            onConfirm = { mode ->
                showExportDialog = false
                onExportBatch(itemsToExport, mode)
                selectedIds = emptySet()
            }
        )
    }
}
