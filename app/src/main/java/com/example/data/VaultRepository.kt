package com.example.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import androidx.core.graphics.scale
import androidx.documentfile.provider.DocumentFile
import androidx.exifinterface.media.ExifInterface
import com.example.security.EncryptedMediaDataSource
import com.example.security.VaultCryptoEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ImportProgress(
    val currentIndex: Int,
    val totalCount: Int,
    val currentFileName: String,
    val fraction: Float
)

data class ImportSummary(
    val importedItems: List<MediaItemEntity>,
    val skippedDuplicates: Int,
    val failedNames: List<String>,
    val sourceUrisImported: List<Uri>,
    val cloudWarnings: List<String>
)

enum class ExportMode {
    COPY,
    MOVE
}

data class ExportSummary(
    val exportedCount: Int,
    val failedCount: Int,
    val skippedDuplicates: Int,
    val locationLabel: String,
    val mode: ExportMode,
    val removedFromVaultCount: Int
)

data class BackupSummary(
    val fileName: String,
    val foldersCount: Int,
    val mediaCount: Int,
    val sizeBytes: Long
)

data class RestoreSummary(
    val restoredFolders: Int,
    val restoredMedia: Int,
    val skippedDuplicates: Int,
    val failedIntegrity: Int
)

data class PreviewImportFile(
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val isVideo: Boolean,
    val sizeBytes: Long
)

class VaultRepository(
    private val context: Context,
    private val dao: VaultDao,
    val storageManager: VaultStorageManager,
    val cryptoEngine: VaultCryptoEngine,
    val mediaLoader: VaultMediaLoader
) {
    val activeFolders: Flow<List<FolderEntity>> = dao.observeActiveFolders()
    val trashedFolders: Flow<List<FolderEntity>> = dao.observeTrashedFolders()
    val activeMedia: Flow<List<MediaItemEntity>> = dao.observeActiveMedia()
    val trashedMedia: Flow<List<MediaItemEntity>> = dao.observeTrashedMedia()
    val securityLogs: Flow<List<SecurityLogEntity>> = dao.observeSecurityLogs()

    suspend fun logEvent(type: String, description: String, isWarning: Boolean = false) {
        withContext(Dispatchers.IO) {
            dao.insertLog(
                SecurityLogEntity(
                    eventType = type,
                    description = description,
                    isWarning = isWarning
                )
            )
        }
    }

    suspend fun clearLogs() = withContext(Dispatchers.IO) { dao.clearLogs() }

    /**
     * Seeds helpful empty starter folders on very first launch.
     * Contains NO fake photos or videos — user content is 100% real.
     */
    suspend fun seedStarterFoldersIfNeeded(markSeeded: () -> Unit) = withContext(Dispatchers.IO) {
        if (dao.getAllFoldersSync().isNotEmpty()) {
            markSeeded()
            return@withContext
        }
        val now = System.currentTimeMillis()
        val familiaId = UUID.randomUUID().toString()
        val fotosId = UUID.randomUUID().toString()
        val videosId = UUID.randomUUID().toString()
        val docsId = UUID.randomUUID().toString()

        val starter = listOf(
            FolderEntity(familiaId, "Familia", null, "family", "#2979FF", null, "Familia", isFavorite = true, createdAt = now, updatedAt = now),
            FolderEntity(UUID.randomUUID().toString(), "Hijos", familiaId, "child", "#38BDF8", null, "Familia / Hijos", createdAt = now, updatedAt = now),
            FolderEntity(UUID.randomUUID().toString(), "Padres", familiaId, "heart", "#60A5FA", null, "Familia / Padres", createdAt = now, updatedAt = now),
            FolderEntity(UUID.randomUUID().toString(), "Reuniones", familiaId, "groups", "#818CF8", null, "Familia / Reuniones", createdAt = now, updatedAt = now),
            FolderEntity(UUID.randomUUID().toString(), "Cumpleaños", familiaId, "cake", "#38BDF8", null, "Familia / Cumpleaños", createdAt = now, updatedAt = now),

            FolderEntity(fotosId, "Fotografías", null, "photo", "#0EA5E9", null, "Fotografías", isFavorite = true, createdAt = now, updatedAt = now),
            FolderEntity(UUID.randomUUID().toString(), "Personales", fotosId, "person", "#38BDF8", null, "Fotografías / Personales", createdAt = now, updatedAt = now),
            FolderEntity(UUID.randomUUID().toString(), "Viajes", fotosId, "flight", "#22D3EE", null, "Fotografías / Viajes", createdAt = now, updatedAt = now),
            FolderEntity(UUID.randomUUID().toString(), "Recuerdos", fotosId, "star", "#60A5FA", null, "Fotografías / Recuerdos", createdAt = now, updatedAt = now),

            FolderEntity(videosId, "Videos", null, "videocam", "#6366F1", null, "Videos", createdAt = now, updatedAt = now),
            FolderEntity(UUID.randomUUID().toString(), "Familiares", videosId, "family", "#818CF8", null, "Videos / Familiares", createdAt = now, updatedAt = now),
            FolderEntity(UUID.randomUUID().toString(), "Eventos", videosId, "event", "#A78BFA", null, "Videos / Eventos", createdAt = now, updatedAt = now),

            FolderEntity(docsId, "Documentos", null, "description", "#10B981", null, "Documentos", createdAt = now, updatedAt = now),
            FolderEntity(UUID.randomUUID().toString(), "Importantes", docsId, "shield", "#34D399", null, "Documentos / Importantes", createdAt = now, updatedAt = now)
        )
        dao.insertFolders(starter)
        markSeeded()
    }

    // ---------- Folder Operations ----------

    suspend fun createFolder(
        name: String,
        parentId: String?,
        iconName: String = "folder",
        colorHex: String = "#2979FF",
        isFavorite: Boolean = false
    ): FolderEntity = withContext(Dispatchers.IO) {
        val trimmed = name.trim().take(60)
        require(trimmed.isNotEmpty()) { "El nombre de la carpeta no puede estar vacío" }
        val parent = parentId?.let { dao.getFolderById(it) }
        val path = if (parent != null) "${parent.logicalPath} / $trimmed" else trimmed
        val entity = FolderEntity(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            parentId = parent?.id,
            iconName = iconName,
            colorHex = colorHex,
            logicalPath = path,
            isFavorite = isFavorite
        )
        dao.insertFolder(entity)
        logEvent("FOLDER_CREATE", "Carpeta creada: $path")
        entity
    }

    suspend fun updateFolderAppearanceAndName(
        folderId: String,
        newName: String,
        iconName: String,
        colorHex: String,
        coverMediaId: String?,
        isFavorite: Boolean
    ) = withContext(Dispatchers.IO) {
        val folder = dao.getFolderById(folderId) ?: return@withContext
        val trimmed = newName.trim().take(60).ifEmpty { folder.name }
        val parent = folder.parentId?.let { dao.getFolderById(it) }
        val newPath = if (parent != null) "${parent.logicalPath} / $trimmed" else trimmed
        val updated = folder.copy(
            name = trimmed,
            iconName = iconName,
            colorHex = colorHex,
            coverMediaId = coverMediaId,
            isFavorite = isFavorite,
            logicalPath = newPath,
            updatedAt = System.currentTimeMillis()
        )
        dao.updateFolder(updated)
        if (newPath != folder.logicalPath) {
            refreshDescendantPaths(folderId, newPath)
        }
        logEvent("FOLDER_EDIT", "Carpeta actualizada: $newPath")
    }

    suspend fun toggleFolderFavorite(folderId: String, favorite: Boolean) = withContext(Dispatchers.IO) {
        dao.setFolderFavorite(folderId, favorite, System.currentTimeMillis())
    }

    suspend fun moveFolder(folderId: String, newParentId: String?): Boolean = withContext(Dispatchers.IO) {
        if (folderId == newParentId) return@withContext false
        val folder = dao.getFolderById(folderId) ?: return@withContext false
        val allFolders = dao.getAllFoldersSync()

        // Prevent moving a folder into one of its own descendants
        if (newParentId != null) {
            val descendants = collectDescendantFolderIds(folderId, allFolders)
            if (newParentId in descendants) return@withContext false
        }

        val newParent = newParentId?.let { dao.getFolderById(it) }
        val newPath = if (newParent != null) "${newParent.logicalPath} / ${folder.name}" else folder.name
        dao.updateFolder(
            folder.copy(
                parentId = newParent?.id,
                logicalPath = newPath,
                updatedAt = System.currentTimeMillis()
            )
        )
        refreshDescendantPaths(folderId, newPath)
        logEvent("FOLDER_MOVE", "Carpeta '${folder.name}' movida a ${newParent?.logicalPath ?: "Raíz"}")
        true
    }

    private suspend fun refreshDescendantPaths(parentId: String, parentPath: String) {
        val allFolders = dao.getAllFoldersSync()
        val mediaInParent = dao.getActiveMediaInFolderSync(parentId)
        mediaInParent.forEach { m ->
            if (m.logicalPath != parentPath) {
                dao.updateMedia(m.copy(logicalPath = parentPath))
            }
        }
        val children = allFolders.filter { it.parentId == parentId }
        children.forEach { child ->
            val childPath = "$parentPath / ${child.name}"
            dao.updateFolder(child.copy(logicalPath = childPath, updatedAt = System.currentTimeMillis()))
            refreshDescendantPaths(child.id, childPath)
        }
    }

    suspend fun trashFolderRecursive(folderId: String) = withContext(Dispatchers.IO) {
        val allFolders = dao.getAllFoldersSync()
        val ids = collectDescendantFolderIds(folderId, allFolders) + folderId
        val now = System.currentTimeMillis()
        dao.setFoldersTrashed(ids, true, now, now)
        val media = dao.getActiveMediaInFoldersSync(ids)
        if (media.isNotEmpty()) {
            dao.setMediaTrashed(media.map { it.id }, true, now)
        }
        val folderName = allFolders.firstOrNull { it.id == folderId }?.name ?: "Carpeta"
        logEvent("FOLDER_TRASH", "Carpeta enviada a papelera: $folderName (${media.size} archivos)")
    }

    suspend fun restoreFolderRecursive(folderId: String) = withContext(Dispatchers.IO) {
        val allFolders = dao.getAllFoldersSync()
        val folder = allFolders.firstOrNull { it.id == folderId } ?: return@withContext
        val ids = collectDescendantFolderIds(folderId, allFolders) + folderId
        val now = System.currentTimeMillis()
        dao.setFoldersTrashed(ids, false, null, now)
        val allMediaInTree = dao.getAllMediaInFoldersSync(ids)
        if (allMediaInTree.isNotEmpty()) {
            dao.setMediaTrashed(allMediaInTree.map { it.id }, false, null)
        }
        // If parent is still trashed, attach restored folder to root so it's visible
        if (folder.parentId != null) {
            val parent = allFolders.firstOrNull { it.id == folder.parentId }
            if (parent == null || parent.isTrashed) {
                dao.updateFolder(folder.copy(parentId = null, isTrashed = false, trashedAt = null, logicalPath = folder.name, updatedAt = now))
                refreshDescendantPaths(folder.id, folder.name)
            }
        }
        logEvent("FOLDER_RESTORE", "Carpeta restaurada: ${folder.name}")
    }

    suspend fun deleteFolderPermanently(folderId: String) = withContext(Dispatchers.IO) {
        val allFolders = dao.getAllFoldersSync()
        val ids = collectDescendantFolderIds(folderId, allFolders) + folderId
        val media = dao.getAllMediaInFoldersSync(ids)
        media.forEach { deleteEncryptedFiles(it) }
        if (media.isNotEmpty()) {
            dao.deleteMediaByIds(media.map { it.id })
        }
        ids.forEach { dao.deleteFolderById(it) }
        logEvent("FOLDER_PURGE", "Carpeta eliminada definitivamente (${media.size} archivos)", isWarning = true)
    }

    fun collectDescendantFolderIds(rootId: String, allFolders: List<FolderEntity>): List<String> {
        val childrenMap = allFolders.groupBy { it.parentId }
        val result = mutableListOf<String>()
        val queue = ArrayDeque<String>()
        queue.add(rootId)
        val visited = mutableSetOf(rootId)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            childrenMap[current].orEmpty().forEach { child ->
                if (visited.add(child.id)) {
                    result.add(child.id)
                    queue.add(child.id)
                }
            }
        }
        return result
    }

    // ---------- Media Import Inspection & Execution ----------

    suspend fun inspectImportUris(uris: List<Uri>): List<PreviewImportFile> = withContext(Dispatchers.IO) {
        val cr = context.contentResolver
        uris.map { uri ->
            var displayName = "archivo_${System.currentTimeMillis()}"
            var sizeBytes = 0L
            try {
                cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0 && !c.isNull(nameIdx)) displayName = c.getString(nameIdx)
                        if (sizeIdx >= 0 && !c.isNull(sizeIdx)) sizeBytes = c.getLong(sizeIdx)
                    }
                }
            } catch (_: Exception) {
            }
            val mime = cr.getType(uri) ?: guessMimeFromName(displayName)
            val isVideo = mime.startsWith("video/")
            PreviewImportFile(
                uri = uri,
                displayName = displayName,
                mimeType = mime,
                isVideo = isVideo,
                sizeBytes = sizeBytes
            )
        }
    }

    suspend fun importMediaUris(
        uris: List<Uri>,
        targetFolderId: String?,
        sourceOrigin: String,
        isCancelled: () -> Boolean,
        onProgress: (ImportProgress) -> Unit
    ): ImportSummary = withContext(Dispatchers.IO) {
        val cr = context.contentResolver
        val folder = targetFolderId?.let { dao.getFolderById(it) }
        val folderPath = folder?.logicalPath ?: "Raíz"
        val previews = inspectImportUris(uris)

        val imported = mutableListOf<MediaItemEntity>()
        val failed = mutableListOf<String>()
        val importedSourceUris = mutableListOf<Uri>()
        val cloudWarnings = mutableListOf<String>()
        var skippedDuplicates = 0

        previews.forEachIndexed { index, preview ->
            if (isCancelled()) return@forEachIndexed
            onProgress(
                ImportProgress(
                    currentIndex = index + 1,
                    totalCount = previews.size,
                    currentFileName = preview.displayName,
                    fraction = index.toFloat() / previews.size.coerceAtLeast(1).toFloat()
                )
            )

            try {
                val inputStream = cr.openInputStream(preview.uri)
                if (inputStream == null) {
                    failed.add(preview.displayName)
                    if (sourceOrigin == SourceOrigin.GOOGLE_PHOTOS) {
                        cloudWarnings.add("${preview.displayName}: no disponible para descarga directa en calidad original.")
                    }
                    return@forEachIndexed
                }

                val itemId = UUID.randomUUID().toString()
                val encFileName = "$itemId.pvault"
                val destBlob = storageManager.blobFile(encFileName)

                val encResult = inputStream.use { stream ->
                    cryptoEngine.encryptStream(
                        input = stream,
                        destinationFile = destBlob,
                        expectedPlainSize = preview.sizeBytes,
                        isCancelled = isCancelled
                    )
                }

                // Duplicate detection by exact SHA-256 content hash
                val existing = dao.findActiveBySha256(encResult.sha256Hex)
                if (existing != null) {
                    destBlob.delete()
                    skippedDuplicates++
                    return@forEachIndexed
                }

                // Post-import AES-256-GCM integrity verification
                val verified = cryptoEngine.verifyFileIntegrity(destBlob, encResult.sha256Hex)
                if (!verified) {
                    destBlob.delete()
                    failed.add(preview.displayName)
                    return@forEachIndexed
                }

                // Extract metadata & encrypted thumbnail directly from encrypted blob (zero plaintext on disk!)
                val mediaType = if (preview.isVideo) MediaType.VIDEO else MediaType.PHOTO
                val meta = extractMetadataAndThumb(
                    blobFile = destBlob,
                    itemId = itemId,
                    isVideo = preview.isVideo,
                    fallbackDate = queryOriginalDate(preview.uri)
                )

                val entity = MediaItemEntity(
                    id = itemId,
                    originalName = preview.displayName,
                    mimeType = preview.mimeType,
                    mediaType = mediaType,
                    encryptedFileName = encFileName,
                    thumbnailFileName = meta.thumbFileName,
                    plainSizeBytes = encResult.plainSizeBytes,
                    encryptedSizeBytes = encResult.encryptedSizeBytes,
                    sha256Hash = encResult.sha256Hex,
                    originalDate = meta.originalDate,
                    folderId = folder?.id,
                    logicalPath = folderPath,
                    width = meta.width,
                    height = meta.height,
                    durationMs = meta.durationMs,
                    sourceOrigin = sourceOrigin,
                    originalMetadataJson = meta.metadataJson,
                    isCloudOriginalVerified = if (sourceOrigin == SourceOrigin.GOOGLE_PHOTOS) encResult.plainSizeBytes > 0L else true
                )

                dao.insertMedia(entity)
                imported.add(entity)
                importedSourceUris.add(preview.uri)
            } catch (e: Exception) {
                failed.add(preview.displayName)
                if (sourceOrigin == SourceOrigin.GOOGLE_PHOTOS) {
                    cloudWarnings.add("${preview.displayName}: ${e.message ?: "error al obtener desde Google Fotos"}")
                }
            }
        }

        onProgress(ImportProgress(previews.size, previews.size, "Completado", 1f))
        if (imported.isNotEmpty() || failed.isNotEmpty()) {
            logEvent(
                "IMPORT",
                "Importación ($sourceOrigin): ${imported.size} cifrados, $skippedDuplicates duplicados, ${failed.size} errores",
                isWarning = failed.isNotEmpty()
            )
        }
        ImportSummary(imported, skippedDuplicates, failed, importedSourceUris, cloudWarnings)
    }

    private data class ExtractedMeta(
        val thumbFileName: String?,
        val width: Int,
        val height: Int,
        val durationMs: Long,
        val originalDate: Long,
        val metadataJson: String
    )

    private fun extractMetadataAndThumb(
        blobFile: File,
        itemId: String,
        isVideo: Boolean,
        fallbackDate: Long
    ): ExtractedMeta {
        var width = 0
        var height = 0
        var durationMs = 0L
        var originalDate = fallbackDate
        var thumbName: String? = null
        val json = JSONObject()

        try {
            if (isVideo) {
                val retriever = MediaMetadataRetriever()
                EncryptedMediaDataSource(blobFile, cryptoEngine).use { source ->
                    retriever.setDataSource(source)
                    width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                    height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                    durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    val rawDate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE)
                    if (!rawDate.isNullOrBlank()) {
                        json.put("videoDate", rawDate)
                    }
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)?.let {
                        json.put("containerMime", it)
                    }
                    val frame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    if (frame != null) {
                        thumbName = saveEncryptedThumbnail(frame, itemId)
                        frame.recycle()
                    }
                }
                retriever.release()
            } else {
                val bytes = cryptoEngine.decryptToBytes(blobFile, maxBytes = 40L * 1024 * 1024)
                try {
                    val exif = try {
                        ExifInterface(java.io.ByteArrayInputStream(bytes))
                    } catch (_: Exception) {
                        null
                    }
                    exif?.let {
                        it.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)?.let { dt ->
                            json.put("exifDateTime", dt)
                            parseExifDate(dt)?.let { parsed -> originalDate = parsed }
                        }
                        it.getAttribute(ExifInterface.TAG_MAKE)?.let { m -> json.put("cameraMake", m) }
                        it.getAttribute(ExifInterface.TAG_MODEL)?.let { m -> json.put("cameraModel", m) }
                        width = it.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0)
                        height = it.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0)
                    }
                    val bmp = VaultMediaLoader.decodeWithExifRotation(bytes, maxDimension = 360)
                    if (bmp != null) {
                        if (width == 0 || height == 0) {
                            width = bmp.width
                            height = bmp.height
                        }
                        thumbName = saveEncryptedThumbnail(bmp, itemId)
                        bmp.recycle()
                    }
                } finally {
                    java.util.Arrays.fill(bytes, 0.toByte())
                }
            }
        } catch (_: Exception) {
        }

        return ExtractedMeta(thumbName, width, height, durationMs, originalDate, json.toString())
    }

    private fun saveEncryptedThumbnail(bitmap: Bitmap, itemId: String): String? {
        return try {
            val scale = minOf(1f, 360f / maxOf(bitmap.width, bitmap.height).coerceAtLeast(1))
            val targetW = (bitmap.width * scale).toInt().coerceAtLeast(1)
            val targetH = (bitmap.height * scale).toInt().coerceAtLeast(1)
            val scaled = if (scale < 1f) bitmap.scale(targetW, targetH, true) else bitmap
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 78, out)
            if (scaled != bitmap) scaled.recycle()
            val fileName = "$itemId.pvthumb"
            val dest = storageManager.thumbFile(fileName)
            cryptoEngine.encryptBytesToFile(out.toByteArray(), dest)
            fileName
        } catch (_: Exception) {
            null
        }
    }

    private fun queryOriginalDate(uri: Uri): Long {
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.DATE_TAKEN, MediaStore.MediaColumns.DATE_MODIFIED),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val takenIdx = c.getColumnIndex(MediaStore.MediaColumns.DATE_TAKEN)
                    if (takenIdx >= 0 && !c.isNull(takenIdx)) {
                        val v = c.getLong(takenIdx)
                        if (v > 0L) return v
                    }
                    val modIdx = c.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                    if (modIdx >= 0 && !c.isNull(modIdx)) {
                        val v = c.getLong(modIdx)
                        if (v > 0L) return v * 1000L
                    }
                }
                System.currentTimeMillis()
            } ?: System.currentTimeMillis()
        } catch (_: Exception) {
            System.currentTimeMillis()
        }
    }

    private fun parseExifDate(raw: String): Long? {
        return try {
            SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).parse(raw)?.time
        } catch (_: Exception) {
            null
        }
    }

    // ---------- Media CRUD ----------

    suspend fun toggleMediaFavorite(ids: List<String>, favorite: Boolean) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        dao.setMediaListFavorite(ids, favorite)
    }

    suspend fun moveMediaToFolder(ids: List<String>, targetFolderId: String?) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        val folder = targetFolderId?.let { dao.getFolderById(it) }
        dao.moveMediaItems(ids, folder?.id, folder?.logicalPath ?: "Raíz")
        logEvent("MEDIA_MOVE", "${ids.size} archivo(s) movidos a ${folder?.logicalPath ?: "Raíz"}")
    }

    suspend fun copyMediaToFolder(ids: List<String>, targetFolderId: String?): Int = withContext(Dispatchers.IO) {
        val folder = targetFolderId?.let { dao.getFolderById(it) }
        val path = folder?.logicalPath ?: "Raíz"
        var copied = 0
        ids.forEach { id ->
            val src = dao.getMediaById(id) ?: return@forEach
            val srcBlob = storageManager.blobFile(src.encryptedFileName)
            if (!srcBlob.exists()) return@forEach
            val newId = UUID.randomUUID().toString()
            val newBlobName = "$newId.pvault"
            srcBlob.copyTo(storageManager.blobFile(newBlobName), overwrite = true)

            val newThumbName = src.thumbnailFileName?.let { oldThumb ->
                val oldThumbFile = storageManager.thumbFile(oldThumb)
                if (oldThumbFile.exists()) {
                    val created = "$newId.pvthumb"
                    oldThumbFile.copyTo(storageManager.thumbFile(created), overwrite = true)
                    created
                } else null
            }

            dao.insertMedia(
                src.copy(
                    id = newId,
                    encryptedFileName = newBlobName,
                    thumbnailFileName = newThumbName,
                    folderId = folder?.id,
                    logicalPath = path,
                    importedAt = System.currentTimeMillis()
                )
            )
            copied++
        }
        if (copied > 0) {
            logEvent("MEDIA_COPY", "$copied archivo(s) copiados a $path")
        }
        copied
    }

    suspend fun trashMedia(ids: List<String>) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        dao.setMediaTrashed(ids, true, System.currentTimeMillis())
        logEvent("MEDIA_TRASH", "${ids.size} archivo(s) enviados a la papelera")
    }

    suspend fun restoreMedia(ids: List<String>) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        ids.forEach { id ->
            val item = dao.getMediaById(id) ?: return@forEach
            val parent = item.folderId?.let { dao.getFolderById(it) }
            val safeFolderId = if (parent != null && !parent.isTrashed) parent.id else null
            val safePath = if (safeFolderId != null && parent != null) parent.logicalPath else "Raíz"
            dao.updateMedia(item.copy(isTrashed = false, trashedAt = null, folderId = safeFolderId, logicalPath = safePath))
        }
        logEvent("MEDIA_RESTORE", "${ids.size} archivo(s) restaurados de la papelera")
    }

    suspend fun deleteMediaPermanently(ids: List<String>) = withContext(Dispatchers.IO) {
        ids.forEach { id ->
            dao.getMediaById(id)?.let { deleteEncryptedFiles(it) }
        }
        dao.deleteMediaByIds(ids)
        logEvent("MEDIA_PURGE", "${ids.size} archivo(s) eliminados definitivamente", isWarning = true)
    }

    suspend fun emptyTrash() = withContext(Dispatchers.IO) {
        val allMedia = dao.getAllMediaSync().filter { it.isTrashed }
        allMedia.forEach { deleteEncryptedFiles(it) }
        if (allMedia.isNotEmpty()) dao.deleteMediaByIds(allMedia.map { it.id })
        val allFolders = dao.getAllFoldersSync().filter { it.isTrashed }
        allFolders.forEach { dao.deleteFolderById(it.id) }
        logEvent("TRASH_EMPTY", "Papelera vaciada (${allMedia.size} archivos, ${allFolders.size} carpetas)", isWarning = true)
    }

    suspend fun purgeExpiredTrash(retentionDays: Int) = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - retentionDays * 86_400_000L
        val expiredMedia = dao.getExpiredTrashedMedia(cutoff)
        expiredMedia.forEach { deleteEncryptedFiles(it) }
        if (expiredMedia.isNotEmpty()) {
            dao.deleteMediaByIds(expiredMedia.map { it.id })
        }
        val expiredFolders = dao.getExpiredTrashedFolders(cutoff)
        expiredFolders.forEach { dao.deleteFolderById(it.id) }
    }

    private fun deleteEncryptedFiles(item: MediaItemEntity) {
        try {
            storageManager.blobFile(item.encryptedFileName).delete()
            item.thumbnailFileName?.let { storageManager.thumbFile(it).delete() }
        } catch (_: Exception) {
        }
    }

    // ---------- Export to Device (COPY / MOVE) ----------

    suspend fun exportMediaToPublicGallery(
        items: List<MediaItemEntity>,
        mode: ExportMode,
        subFolderName: String = "PrivateVault",
        skipExistingDuplicates: Boolean = true,
        onProgress: (ImportProgress) -> Unit = {}
    ): ExportSummary = withContext(Dispatchers.IO) {
        val cr = context.contentResolver
        var exported = 0
        var failed = 0
        var skipped = 0
        var removed = 0

        items.forEachIndexed { idx, item ->
            onProgress(ImportProgress(idx + 1, items.size, item.originalName, idx.toFloat() / items.size.coerceAtLeast(1)))
            try {
                val blob = storageManager.blobFile(item.encryptedFileName)
                if (!blob.exists()) {
                    failed++
                    return@forEachIndexed
                }

                val isVideo = item.mediaType == MediaType.VIDEO
                val safeName = storageManager.sanitizeExportFileName(item.originalName)
                val baseDir = if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
                val relPath = "$baseDir/${storageManager.sanitizeExportFolderName(subFolderName)}"

                val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    if (isVideo) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    else MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                }

                if (skipExistingDuplicates && mediaStoreFileExists(collection, safeName, relPath)) {
                    skipped++
                    return@forEachIndexed
                }

                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, safeName)
                    put(MediaStore.MediaColumns.MIME_TYPE, item.mimeType)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                    if (item.originalDate > 0L) {
                        put(MediaStore.MediaColumns.DATE_TAKEN, item.originalDate)
                        put(MediaStore.MediaColumns.DATE_MODIFIED, item.originalDate / 1000L)
                    }
                }

                val outUri = cr.insert(collection, values)
                if (outUri == null) {
                    failed++
                    return@forEachIndexed
                }

                val shaWritten = try {
                    cr.openOutputStream(outUri)?.use { out ->
                        cryptoEngine.decryptToStream(blob, out, expectedSha256 = item.sha256Hash)
                    } ?: throw IllegalStateException("No se pudo abrir flujo de exportación")
                } catch (e: Exception) {
                    cr.delete(outUri, null, null)
                    throw e
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    cr.update(outUri, values, null, null)
                }

                // Verify exported content matches original hash before allowing MOVE delete
                val verifiedExport = shaWritten.equals(item.sha256Hash, ignoreCase = true)
                if (verifiedExport) {
                    exported++
                    if (mode == ExportMode.MOVE) {
                        deleteEncryptedFiles(item)
                        dao.deleteMediaById(item.id)
                        removed++
                    }
                } else {
                    failed++
                }
            } catch (_: Exception) {
                failed++
            }
        }

        onProgress(ImportProgress(items.size, items.size, "Finalizado", 1f))
        logEvent(
            "EXPORT",
            "Exportación (${if (mode == ExportMode.MOVE) "MOVER" else "COPIAR"}): $exported exportados, $skipped omitidos, $failed errores",
            isWarning = failed > 0
        )
        ExportSummary(exported, failed, skipped, "Galería / $subFolderName", mode, removed)
    }

    suspend fun exportFolderTreeToUri(
        rootFolderId: String?,
        treeUri: Uri,
        mode: ExportMode,
        onProgress: (ImportProgress) -> Unit = {}
    ): ExportSummary = withContext(Dispatchers.IO) {
        val rootDoc = DocumentFile.fromTreeUri(context, treeUri)
            ?: return@withContext ExportSummary(0, 1, 0, "Destino no accesible", mode, 0)
        val allFolders = dao.getAllActiveFoldersSync()
        val targetFolders = if (rootFolderId != null) {
            listOfNotNull(allFolders.firstOrNull { it.id == rootFolderId }) +
                collectDescendantFolderIds(rootFolderId, allFolders).mapNotNull { id -> allFolders.firstOrNull { it.id == id } }
        } else {
            allFolders
        }
        val folderIds = targetFolders.map { it.id }.toSet()
        val mediaItems = dao.getAllActiveMediaSync().filter {
            if (rootFolderId == null) true else it.folderId in folderIds
        }

        val docMap = mutableMapOf<String, DocumentFile>()
        if (rootFolderId != null) {
            val rootFolder = allFolders.firstOrNull { it.id == rootFolderId }
            if (rootFolder != null) {
                val createdRoot = findOrCreateSubDir(rootDoc, rootFolder.name) ?: rootDoc
                docMap[rootFolder.id] = createdRoot
            }
        }

        // Create nested folder structure cleanly top-down
        val remaining = targetFolders.filter { it.id != rootFolderId }.toMutableList()
        var guard = 0
        while (remaining.isNotEmpty() && guard < 100) {
            guard++
            val iterator = remaining.iterator()
            while (iterator.hasNext()) {
                val f = iterator.next()
                val parentDoc = when {
                    f.parentId == null -> rootDoc
                    docMap.containsKey(f.parentId) -> docMap[f.parentId]
                    else -> null
                }
                if (parentDoc != null) {
                    findOrCreateSubDir(parentDoc, f.name)?.let { docMap[f.id] = it }
                    iterator.remove()
                }
            }
        }

        var exported = 0
        var failed = 0
        var skipped = 0
        var removed = 0
        val cr = context.contentResolver

        mediaItems.forEachIndexed { idx, item ->
            onProgress(ImportProgress(idx + 1, mediaItems.size, item.originalName, idx.toFloat() / mediaItems.size.coerceAtLeast(1)))
            try {
                val destDir = item.folderId?.let { docMap[it] } ?: rootDoc
                val safeName = storageManager.sanitizeExportFileName(item.originalName)
                if (destDir.findFile(safeName) != null) {
                    skipped++
                    return@forEachIndexed
                }
                val targetFile = destDir.createFile(item.mimeType, safeName) ?: run {
                    failed++
                    return@forEachIndexed
                }
                val blob = storageManager.blobFile(item.encryptedFileName)
                val sha = cr.openOutputStream(targetFile.uri)?.use { out ->
                    cryptoEngine.decryptToStream(blob, out, expectedSha256 = item.sha256Hash)
                } ?: throw IllegalStateException("Error abriendo destino SAF")

                if (sha.equals(item.sha256Hash, ignoreCase = true)) {
                    exported++
                    if (mode == ExportMode.MOVE) {
                        deleteEncryptedFiles(item)
                        dao.deleteMediaById(item.id)
                        removed++
                    }
                } else {
                    targetFile.delete()
                    failed++
                }
            } catch (_: Exception) {
                failed++
            }
        }

        onProgress(ImportProgress(mediaItems.size, mediaItems.size, "Finalizado", 1f))
        logEvent(
            "EXPORT_FOLDER",
            "Estructura exportada (${if (mode == ExportMode.MOVE) "MOVER" else "COPIAR"}): $exported archivos, $skipped omitidos, $failed errores",
            isWarning = failed > 0
        )
        ExportSummary(exported, failed, skipped, rootDoc.name ?: "Carpeta seleccionada", mode, removed)
    }

    private fun findOrCreateSubDir(parent: DocumentFile, name: String): DocumentFile? {
        val safe = storageManager.sanitizeExportFolderName(name)
        return parent.findFile(safe)?.takeIf { it.isDirectory } ?: parent.createDirectory(safe)
    }

    private fun mediaStoreFileExists(collection: Uri, displayName: String, relativePath: String): Boolean {
        return try {
            val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
            } else {
                "${MediaStore.MediaColumns.DISPLAY_NAME} = ?"
            }
            val args = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                arrayOf(displayName, "$relativePath%")
            } else {
                arrayOf(displayName)
            }
            context.contentResolver.query(collection, arrayOf(MediaStore.MediaColumns._ID), selection, args, null)?.use {
                it.moveToFirst()
            } ?: false
        } catch (_: Exception) {
            false
        }
    }

    // ---------- Sharing via FileProvider ----------

    suspend fun prepareShareUri(item: MediaItemEntity): Uri? = withContext(Dispatchers.IO) {
        val blob = storageManager.blobFile(item.encryptedFileName)
        if (!blob.exists()) return@withContext null
        storageManager.clearShareTempCache()
        val safeName = storageManager.sanitizeExportFileName(item.originalName)
        val tempFile = File(storageManager.shareTempDir, safeName)
        FileOutputStream(tempFile).use { fos ->
            cryptoEngine.decryptToStream(blob, fos, expectedSha256 = item.sha256Hash)
        }
        logEvent("SHARE", "Archivo preparado para compartir: ${item.originalName}")
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tempFile)
    }

    // ---------- Encrypted Local Backup & Restore (.pvaultbak) ----------

    suspend fun createEncryptedBackup(
        destinationUri: Uri,
        password: String,
        onProgress: (ImportProgress) -> Unit = {}
    ): BackupSummary = withContext(Dispatchers.IO) {
        require(password.length >= 6) { "La contraseña del respaldo debe tener al menos 6 caracteres" }
        val folders = dao.getAllActiveFoldersSync()
        val media = dao.getAllActiveMediaSync()

        // Create temporary unencrypted zip strictly in memory-safe encrypted pipeline?
        // Actually we encrypt EACH entry with the backup key inside the ZIP envelope, so ZERO
        // plaintext photo/video bytes ever hit disk even inside the backup file!
        val salt = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val backupKey = VaultCryptoEngine.deriveBackupKey(password.toCharArray(), salt)

        val cr = context.contentResolver
        val manifestJson = JSONObject().apply {
            put("format", "PRIVATE_VAULT_BACKUP")
            put("version", 1)
            put("createdAt", System.currentTimeMillis())
            put("pbkdf2Iterations", VaultCryptoEngine.PBKDF2_ITERATIONS)
            put("saltHex", VaultCryptoEngine.bytesToHex(salt))
            put("folders", JSONArray().apply {
                folders.forEach { f ->
                    put(JSONObject().apply {
                        put("id", f.id)
                        put("name", f.name)
                        put("parentId", f.parentId ?: JSONObject.NULL)
                        put("iconName", f.iconName)
                        put("colorHex", f.colorHex)
                        put("coverMediaId", f.coverMediaId ?: JSONObject.NULL)
                        put("logicalPath", f.logicalPath)
                        put("isFavorite", f.isFavorite)
                        put("createdAt", f.createdAt)
                    })
                }
            })
            put("media", JSONArray().apply {
                media.forEach { m ->
                    put(JSONObject().apply {
                        put("id", m.id)
                        put("originalName", m.originalName)
                        put("mimeType", m.mimeType)
                        put("mediaType", m.mediaType)
                        put("plainSizeBytes", m.plainSizeBytes)
                        put("sha256Hash", m.sha256Hash)
                        put("originalDate", m.originalDate)
                        put("importedAt", m.importedAt)
                        put("folderId", m.folderId ?: JSONObject.NULL)
                        put("logicalPath", m.logicalPath)
                        put("width", m.width)
                        put("height", m.height)
                        put("durationMs", m.durationMs)
                        put("isFavorite", m.isFavorite)
                        put("originalMetadataJson", m.originalMetadataJson)
                    })
                }
            })
        }

        val tempDir = File(context.cacheDir, "bak_work").apply { mkdirs() }
        var totalWritten = 0L
        try {
            // Seal manifest with backup key
            val sealedManifestFile = File(tempDir, "manifest.enc")
            cryptoEngine.encryptBytesToFile(
                manifestJson.toString().toByteArray(Charsets.UTF_8),
                sealedManifestFile,
                backupKey
            )

            cr.openOutputStream(destinationUri)?.use { os ->
                ZipOutputStream(os).use { zos ->
                    // Store salt header unencrypted (standard practice) so restore can derive key
                    zos.putNextEntry(ZipEntry("salt.bin"))
                    zos.write(salt)
                    zos.closeEntry()

                    zos.putNextEntry(ZipEntry("manifest.enc"))
                    FileInputStream(sealedManifestFile).use { it.copyTo(zos) }
                    zos.closeEntry()

                    media.forEachIndexed { idx, item ->
                        onProgress(ImportProgress(idx + 1, media.size, item.originalName, idx.toFloat() / media.size.coerceAtLeast(1)))
                        val sourceBlob = storageManager.blobFile(item.encryptedFileName)
                        if (!sourceBlob.exists()) return@forEachIndexed

                        // Re-encrypt stream directly from master key -> backup password key via pipe/temp
                        val reEncFile = File(tempDir, "${item.id}.bakblob")
                        val pipeStream = java.io.PipedOutputStream()
                        val pipeIn = java.io.PipedInputStream(pipeStream, 128 * 1024)
                        val encryptJob = Thread {
                            try {
                                cryptoEngine.encryptStream(pipeIn, reEncFile, item.plainSizeBytes, backupKey)
                            } finally {
                                pipeIn.close()
                            }
                        }
                        encryptJob.start()
                        try {
                            cryptoEngine.decryptToStream(sourceBlob, pipeStream, expectedSha256 = item.sha256Hash)
                        } finally {
                            pipeStream.close()
                            encryptJob.join()
                        }

                        zos.putNextEntry(ZipEntry("blobs/${item.id}.pvault"))
                        FileInputStream(reEncFile).use { it.copyTo(zos) }
                        zos.closeEntry()
                        totalWritten += reEncFile.length()
                        reEncFile.delete()
                    }
                }
            } ?: throw IllegalStateException("No se pudo crear el archivo de respaldo")

            onProgress(ImportProgress(media.size, media.size, "Respaldo completado", 1f))
            logEvent("BACKUP_CREATE", "Respaldo cifrado creado: ${folders.size} carpetas, ${media.size} archivos")
            BackupSummary("respaldo_private_vault.pvaultbak", folders.size, media.size, totalWritten)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    suspend fun restoreEncryptedBackup(
        sourceUri: Uri,
        password: String,
        onProgress: (ImportProgress) -> Unit = {}
    ): RestoreSummary = withContext(Dispatchers.IO) {
        val tempDir = File(context.cacheDir, "restore_work").apply { mkdirs() }
        try {
            val cr = context.contentResolver
            var salt: ByteArray? = null
            var manifestFile: File? = null
            val extractedBlobs = mutableMapOf<String, File>()

            cr.openInputStream(sourceUri)?.use { input ->
                ZipInputStream(input).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val name = entry.name
                        // Zip Slip protection: reject any traversal path
                        if (name.contains("..") || name.startsWith("/")) {
                            throw GeneralSecurityException("Archivo de respaldo inválido")
                        }
                        when {
                            name == "salt.bin" -> salt = zis.readBytes()
                            name == "manifest.enc" -> {
                                val mf = File(tempDir, "manifest.enc")
                                FileOutputStream(mf).use { zis.copyTo(it) }
                                manifestFile = mf
                            }
                            name.startsWith("blobs/") && name.endsWith(".pvault") -> {
                                val id = File(name).nameWithoutExtension
                                val safeFile = File(tempDir, storageManager.sanitizeFileName("$id.bakblob"))
                                FileOutputStream(safeFile).use { zis.copyTo(it) }
                                extractedBlobs[id] = safeFile
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            } ?: throw IllegalStateException("No se pudo leer el respaldo")

            val actualSalt = salt ?: throw GeneralSecurityException("El archivo no es un respaldo válido de Private Vault")
            val actualManifest = manifestFile ?: throw GeneralSecurityException("Falta el manifiesto cifrado en el respaldo")
            val backupKey = VaultCryptoEngine.deriveBackupKey(password.toCharArray(), actualSalt)

            val manifestBytes = try {
                cryptoEngine.decryptToBytes(actualManifest, key = backupKey, maxBytes = 32L * 1024 * 1024)
            } catch (_: Exception) {
                throw GeneralSecurityException("Contraseña incorrecta o respaldo dañado")
            }

            val root = JSONObject(String(manifestBytes, Charsets.UTF_8))
            if (root.optString("format") != "PRIVATE_VAULT_BACKUP") {
                throw GeneralSecurityException("Formato de respaldo no reconocido")
            }

            val foldersJson = root.getJSONArray("folders")
            val mediaJson = root.getJSONArray("media")

            var restoredFolders = 0
            val folderIdMap = mutableMapOf<String, String>()
            val existingFolders = dao.getAllFoldersSync().associateBy { it.id }

            for (i in 0 until foldersJson.length()) {
                val f = foldersJson.getJSONObject(i)
                val id = f.getString("id")
                if (!existingFolders.containsKey(id)) {
                    dao.insertFolder(
                        FolderEntity(
                            id = id,
                            name = f.getString("name"),
                            parentId = if (f.isNull("parentId")) null else f.getString("parentId"),
                            iconName = f.optString("iconName", "folder"),
                            colorHex = f.optString("colorHex", "#2979FF"),
                            coverMediaId = if (f.isNull("coverMediaId")) null else f.getString("coverMediaId"),
                            logicalPath = f.getString("logicalPath"),
                            isFavorite = f.optBoolean("isFavorite", false),
                            createdAt = f.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                    restoredFolders++
                }
                folderIdMap[id] = id
            }

            var restoredMedia = 0
            var skippedDupes = 0
            var failedIntegrity = 0

            for (i in 0 until mediaJson.length()) {
                val m = mediaJson.getJSONObject(i)
                val oldId = m.getString("id")
                val origName = m.getString("originalName")
                val expectedSha = m.getString("sha256Hash")
                onProgress(ImportProgress(i + 1, mediaJson.length(), origName, i.toFloat() / mediaJson.length().coerceAtLeast(1)))

                if (dao.findActiveBySha256(expectedSha) != null) {
                    skippedDupes++
                    continue
                }
                val bakBlob = extractedBlobs[oldId] ?: run {
                    failedIntegrity++
                    continue
                }

                val newId = UUID.randomUUID().toString()
                val newEncName = "$newId.pvault"
                val destBlob = storageManager.blobFile(newEncName)

                try {
                    val pipeOut = java.io.PipedOutputStream()
                    val pipeIn = java.io.PipedInputStream(pipeOut, 128 * 1024)
                    var encRes: com.example.security.EncryptionResult? = null
                    var encError: Exception? = null
                    val t = Thread {
                        try {
                            encRes = cryptoEngine.encryptStream(pipeIn, destBlob, m.optLong("plainSizeBytes", -1L))
                        } catch (e: Exception) {
                            encError = e
                        } finally {
                            pipeIn.close()
                        }
                    }
                    t.start()
                    try {
                        cryptoEngine.decryptToStream(bakBlob, pipeOut, key = backupKey, expectedSha256 = expectedSha)
                    } finally {
                        pipeOut.close()
                        t.join()
                    }
                    val result = encRes
                    if (encError != null || result == null || result.sha256Hex != expectedSha) {
                        destBlob.delete()
                        failedIntegrity++
                        continue
                    }

                    val isVideo = m.getString("mediaType") == MediaType.VIDEO
                    val meta = extractMetadataAndThumb(destBlob, newId, isVideo, m.optLong("originalDate", System.currentTimeMillis()))

                    dao.insertMedia(
                        MediaItemEntity(
                            id = newId,
                            originalName = origName,
                            mimeType = m.getString("mimeType"),
                            mediaType = m.getString("mediaType"),
                            encryptedFileName = newEncName,
                            thumbnailFileName = meta.thumbFileName,
                            plainSizeBytes = result.plainSizeBytes,
                            encryptedSizeBytes = result.encryptedSizeBytes,
                            sha256Hash = expectedSha,
                            originalDate = m.optLong("originalDate", System.currentTimeMillis()),
                            importedAt = m.optLong("importedAt", System.currentTimeMillis()),
                            folderId = if (m.isNull("folderId")) null else m.getString("folderId"),
                            logicalPath = m.optString("logicalPath", "Raíz"),
                            width = m.optInt("width", meta.width),
                            height = m.optInt("height", meta.height),
                            durationMs = m.optLong("durationMs", meta.durationMs),
                            isFavorite = m.optBoolean("isFavorite", false),
                            sourceOrigin = SourceOrigin.BACKUP,
                            originalMetadataJson = m.optString("originalMetadataJson", meta.metadataJson)
                        )
                    )
                    restoredMedia++
                } catch (_: Exception) {
                    destBlob.delete()
                    failedIntegrity++
                }
            }

            onProgress(ImportProgress(mediaJson.length(), mediaJson.length(), "Restauración completada", 1f))
            logEvent(
                "BACKUP_RESTORE",
                "Respaldo restaurado: $restoredFolders carpetas, $restoredMedia archivos, $skippedDupes duplicados, $failedIntegrity fallos",
                isWarning = failedIntegrity > 0
            )
            RestoreSummary(restoredFolders, restoredMedia, skippedDupes, failedIntegrity)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    suspend fun getTotalMediaCount(): Int = withContext(Dispatchers.IO) { dao.getTotalMediaCount() }

    private fun guessMimeFromName(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "image/jpeg"
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buf = ByteArray(16 * 1024)
            var read = fis.read(buf)
            while (read != -1) {
                digest.update(buf, 0, read)
                read = fis.read(buf)
            }
        }
        return VaultCryptoEngine.bytesToHex(digest.digest())
    }
}
