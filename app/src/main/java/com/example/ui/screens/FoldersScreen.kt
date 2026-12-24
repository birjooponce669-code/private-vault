package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ExportMode
import com.example.data.FolderEntity
import com.example.data.MediaItemEntity
import com.example.data.MediaType
import com.example.data.VaultMediaLoader
import com.example.data.VaultStorageManager
import com.example.ui.components.CreateOrEditFolderDialog
import com.example.ui.components.EmptyVaultState
import com.example.ui.components.EncryptedThumbnail
import com.example.ui.components.ExportModeDialog
import com.example.ui.components.FolderPickerDialog
import com.example.ui.components.folderIconForName
import com.example.ui.components.parseColorSafe

@Composable
fun FoldersScreen(
    folders: List<FolderEntity>,
    allMedia: List<MediaItemEntity>,
    currentFolderId: String?,
    searchQuery: String,
    mediaLoader: VaultMediaLoader,
    onSearchChange: (String) -> Unit,
    onOpenFolder: (String?) -> Unit,
    onNavigateUp: () -> Unit,
    onOpenMedia: (List<MediaItemEntity>, Int) -> Unit,
    onCreateFolder: (name: String, parentId: String?, iconName: String, colorHex: String, isFavorite: Boolean) -> Unit,
    onEditFolder: (folderId: String, name: String, iconName: String, colorHex: String, coverMediaId: String?, isFavorite: Boolean) -> Unit,
    onToggleFolderFavorite: (FolderEntity) -> Unit,
    onMoveFolder: (folderId: String, newParentId: String?) -> Unit,
    onTrashFolder: (folderId: String) -> Unit,
    onExportFolderTree: (folderId: String?, mode: ExportMode) -> Unit,
    onImportHere: () -> Unit
) {
    if (currentFolderId != null) {
        BackHandler { onNavigateUp() }
    }

    var showCreateDialog by remember { mutableStateOf(false) }
    var editingFolder by remember { mutableStateOf<FolderEntity?>(null) }
    var movingFolder by remember { mutableStateOf<FolderEntity?>(null) }
    var exportingFolderId by remember { mutableStateOf<Pair<Boolean, String?>>(false to null) }

    val folderMap = remember(folders) { folders.associateBy { it.id } }

    // Breadcrumb trail from root down to currentFolderId
    val breadcrumbs = remember(folders, currentFolderId) {
        val trail = mutableListOf<FolderEntity>()
        var cursor = currentFolderId
        var guard = 0
        while (cursor != null && guard < 30) {
            val f = folderMap[cursor] ?: break
            trail.add(0, f)
            cursor = f.parentId
            guard++
        }
        trail
    }

    // Compute recursive photo/video count & size per folder
    val folderStats = remember(folders, allMedia) {
        val directMedia = allMedia.groupBy { it.folderId }
        val childrenMap = folders.groupBy { it.parentId }

        fun compute(id: String, visited: MutableSet<String>): Triple<Int, Int, Long> {
            if (!visited.add(id)) return Triple(0, 0, 0L)
            val mine = directMedia[id].orEmpty()
            var photos = mine.count { it.mediaType == MediaType.PHOTO }
            var videos = mine.count { it.mediaType == MediaType.VIDEO }
            var bytes = mine.sumOf { it.encryptedSizeBytes }
            childrenMap[id].orEmpty().forEach { child ->
                val (cp, cv, cb) = compute(child.id, visited)
                photos += cp
                videos += cv
                bytes += cb
            }
            return Triple(photos, videos, bytes)
        }

        folders.associate { f -> f.id to compute(f.id, mutableSetOf()) }
    }

    val childFolders = remember(folders, currentFolderId, searchQuery) {
        if (searchQuery.isNotBlank()) {
            folders.filter {
                it.name.contains(searchQuery, ignoreCase = true) ||
                    it.logicalPath.contains(searchQuery, ignoreCase = true)
            }
        } else {
            folders.filter { it.parentId == currentFolderId }
        }
    }

    val currentMedia = remember(allMedia, currentFolderId, searchQuery) {
        if (searchQuery.isNotBlank()) {
            allMedia.filter {
                it.originalName.contains(searchQuery, ignoreCase = true) ||
                    it.logicalPath.contains(searchQuery, ignoreCase = true)
            }
        } else {
            allMedia.filter { it.folderId == currentFolderId }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = if (currentFolderId != null) 4.dp else 16.dp, end = 8.dp, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (currentFolderId != null) {
                IconButton(onClick = onNavigateUp) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Regresar a carpeta anterior")
                }
            }
            Text(
                text = breadcrumbs.lastOrNull()?.name ?: "Carpetas",
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = { exportingFolderId = true to currentFolderId },
                modifier = Modifier.testTag("export_folder_tree_button")
            ) {
                Icon(Icons.Default.FileUpload, contentDescription = "Exportar carpeta y subcarpetas")
            }
            IconButton(
                onClick = { showCreateDialog = true },
                modifier = Modifier.testTag("create_folder_button")
            ) {
                Icon(Icons.Default.CreateNewFolder, contentDescription = "Crear carpeta o subcarpeta", tint = MaterialTheme.colorScheme.primary)
            }
        }

        // Breadcrumb bar
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            item {
                Surface(
                    onClick = { onOpenFolder(null) },
                    shape = RoundedCornerShape(8.dp),
                    color = if (currentFolderId == null) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = "Raíz",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
            items(breadcrumbs, key = { it.id }) { crumb ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Surface(
                        onClick = { onOpenFolder(crumb.id) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (crumb.id == currentFolderId) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Text(
                            text = crumb.name,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Buscar carpetas o archivos…") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = if (searchQuery.isNotEmpty()) {
                {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Default.Close, "Limpiar")
                    }
                }
            } else null,
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        )

        if (childFolders.isEmpty() && currentMedia.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyVaultState(
                    icon = Icons.Default.Folder,
                    title = "Carpeta vacía",
                    subtitle = "Crea subcarpetas para organizar tus recuerdos o importa fotografías y videos directamente aquí.",
                    actionLabel = "Crear subcarpeta",
                    onAction = { showCreateDialog = true }
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (childFolders.isNotEmpty()) {
                    item {
                        Text(
                            text = if (searchQuery.isNotBlank()) "Carpetas encontradas" else "Subcarpetas",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    items(childFolders, key = { it.id }) { folder ->
                        val (photos, videos, bytes) = folderStats[folder.id] ?: Triple(0, 0, 0L)
                        val coverItem = remember(folder.coverMediaId, allMedia) {
                            folder.coverMediaId?.let { cid -> allMedia.firstOrNull { it.id == cid } }
                                ?: allMedia.firstOrNull { it.folderId == folder.id }
                        }
                        FolderRowCard(
                            folder = folder,
                            photoCount = photos,
                            videoCount = videos,
                            sizeBytes = bytes,
                            coverItem = coverItem,
                            mediaLoader = mediaLoader,
                            onClick = { onOpenFolder(folder.id) },
                            onEdit = { editingFolder = folder },
                            onToggleFav = { onToggleFolderFavorite(folder) },
                            onMove = { movingFolder = folder },
                            onExportTree = { exportingFolderId = true to folder.id },
                            onTrash = { onTrashFolder(folder.id) }
                        )
                    }
                }

                if (currentMedia.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Archivos en esta ubicación (${currentMedia.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(onClick = onImportHere) {
                                Text("Importar aquí")
                            }
                        }
                    }
                    items(currentMedia.chunked(3)) { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEach { item ->
                                val idx = currentMedia.indexOf(item)
                                EncryptedThumbnail(
                                    item = item,
                                    mediaLoader = mediaLoader,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(112.dp)
                                        .clickable { onOpenMedia(currentMedia, idx) }
                                )
                            }
                            repeat(3 - rowItems.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateOrEditFolderDialog(
            onDismiss = { showCreateDialog = false },
            onSave = { name, icon, color, isFav ->
                showCreateDialog = false
                onCreateFolder(name, currentFolderId, icon, color, isFav)
            }
        )
    }

    editingFolder?.let { folder ->
        CreateOrEditFolderDialog(
            existing = folder,
            onDismiss = { editingFolder = null },
            onSave = { name, icon, color, isFav ->
                editingFolder = null
                onEditFolder(folder.id, name, icon, color, folder.coverMediaId, isFav)
            }
        )
    }

    movingFolder?.let { folder ->
        FolderPickerDialog(
            title = "Mover carpeta '${folder.name}'",
            folders = folders,
            excludedFolderIds = setOf(folder.id),
            onDismiss = { movingFolder = null },
            onSelect = { newParentId ->
                movingFolder = null
                onMoveFolder(folder.id, newParentId)
            }
        )
    }

    if (exportingFolderId.first) {
        val fid = exportingFolderId.second
        val label = if (fid == null) "toda la bóveda y sus subcarpetas" else "la carpeta '${folderMap[fid]?.name.orEmpty()}' y sus subcarpetas"
        ExportModeDialog(
            title = "Exportar estructura de carpetas",
            itemCountLabel = label,
            onDismiss = { exportingFolderId = false to null },
            onConfirm = { mode ->
                exportingFolderId = false to null
                onExportFolderTree(fid, mode)
            }
        )
    }
}

@Composable
private fun FolderRowCard(
    folder: FolderEntity,
    photoCount: Int,
    videoCount: Int,
    sizeBytes: Long,
    coverItem: MediaItemEntity?,
    mediaLoader: VaultMediaLoader,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onToggleFav: () -> Unit,
    onMove: () -> Unit,
    onExportTree: () -> Unit,
    onTrash: () -> Unit
) {
    val accent = parseColorSafe(folder.colorHex)
    var menuOpen by remember { mutableStateOf(false) }

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (coverItem != null) {
                EncryptedThumbnail(
                    item = coverItem,
                    mediaLoader = mediaLoader,
                    showDurationBadge = false,
                    modifier = Modifier.size(54.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = folderIconForName(folder.iconName),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = folder.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (folder.isFavorite) {
                        Icon(Icons.Default.Favorite, null, tint = accent, modifier = Modifier.size(14.dp))
                    }
                }
                Text(
                    text = "$photoCount fotos · $videoCount videos · ${VaultStorageManager.formatBytes(sizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Opciones de carpeta")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Editar / Renombrar") },
                        leadingIcon = { Icon(Icons.Default.Edit, null) },
                        onClick = { menuOpen = false; onEdit() }
                    )
                    DropdownMenuItem(
                        text = { Text(if (folder.isFavorite) "Quitar de favoritos" else "Marcar favorita") },
                        leadingIcon = { Icon(if (folder.isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder, null) },
                        onClick = { menuOpen = false; onToggleFav() }
                    )
                    DropdownMenuItem(
                        text = { Text("Mover carpeta") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.DriveFileMove, null) },
                        onClick = { menuOpen = false; onMove() }
                    )
                    DropdownMenuItem(
                        text = { Text("Exportar con subcarpetas") },
                        leadingIcon = { Icon(Icons.Default.FileUpload, null) },
                        onClick = { menuOpen = false; onExportTree() }
                    )
                    DropdownMenuItem(
                        text = { Text("Enviar a papelera", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) },
                        onClick = { menuOpen = false; onTrash() }
                    )
                }
            }
        }
    }
}
