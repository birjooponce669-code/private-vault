package com.example.data

import android.content.Context
import android.os.StatFs
import java.io.File
import java.util.Locale

data class DeviceStorageStats(
    val totalDeviceBytes: Long,
    val availableDeviceBytes: Long,
    val vaultUsedBytes: Long,
    val photosEncryptedBytes: Long,
    val videosEncryptedBytes: Long,
    val thumbnailsEncryptedBytes: Long,
    val metadataBytes: Long
) {
    val isLowSpace: Boolean get() = availableDeviceBytes < 500L * 1024L * 1024L
    val vaultFractionOfDevice: Float
        get() = if (totalDeviceBytes > 0L) (vaultUsedBytes.toFloat() / totalDeviceBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * Owns strictly private internal storage folders inside context.filesDir.
 * No files are ever placed on shared/external storage except during explicit user export.
 */
class VaultStorageManager(private val context: Context) {

    val blobsDir: File = File(context.filesDir, "vault_blobs").apply { mkdirs() }
    val thumbsDir: File = File(context.filesDir, "vault_thumbs").apply { mkdirs() }
    val shareTempDir: File = File(context.cacheDir, "share_temp").apply { mkdirs() }

    fun blobFile(encryptedFileName: String): File = File(blobsDir, sanitizeFileName(encryptedFileName))

    fun thumbFile(thumbFileName: String): File = File(thumbsDir, sanitizeFileName(thumbFileName))

    fun sanitizeFileName(name: String): String {
        val base = File(name).name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return if (base.isBlank() || base == "." || base == "..") "vault_item.pvault" else base
    }

    fun sanitizeExportFileName(name: String): String {
        val cleaned = name
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .replace(Regex("\\.{2,}"), "_")
            .trim()
            .trimStart('.')
            .take(120)
        return if (cleaned.isBlank() || cleaned == "." || cleaned == "..") "archivo_vault" else cleaned
    }

    fun sanitizeExportFolderName(name: String): String {
        val cleaned = name
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .replace(Regex("\\.{2,}"), "_")
            .trim()
            .trimStart('.')
            .take(80)
        return if (cleaned.isBlank() || cleaned == "." || cleaned == "..") "Carpeta" else cleaned
    }

    fun computeStorageStats(
        photosBytes: Long,
        videosBytes: Long
    ): DeviceStorageStats {
        val statFs = StatFs(context.filesDir.absolutePath)
        val total = statFs.totalBytes
        val avail = statFs.availableBytes
        val thumbsBytes = thumbsDir.listFiles()?.sumOf { it.length() } ?: 0L
        val dbFile = context.getDatabasePath("private_vault_local.db")
        val dbWal = File("${dbFile.absolutePath}-wal")
        val dbShm = File("${dbFile.absolutePath}-shm")
        val metaBytes = listOf(dbFile, dbWal, dbShm).filter { it.exists() }.sumOf { it.length() }
        val actualBlobs = blobsDir.listFiles { f -> f.isFile && f.extension == "pvault" }?.sumOf { it.length() } ?: 0L
        val totalVault = maxOf(actualBlobs, photosBytes + videosBytes) + thumbsBytes + metaBytes

        return DeviceStorageStats(
            totalDeviceBytes = total,
            availableDeviceBytes = avail,
            vaultUsedBytes = totalVault,
            photosEncryptedBytes = photosBytes,
            videosEncryptedBytes = videosBytes,
            thumbnailsEncryptedBytes = thumbsBytes,
            metadataBytes = metaBytes
        )
    }

    fun clearShareTempCache() {
        shareTempDir.listFiles()?.forEach { file ->
            try {
                file.delete()
            } catch (_: Exception) {
            }
        }
    }

    fun deleteTempFiles() {
        blobsDir.listFiles { f -> f.isFile && f.name.endsWith(".tmp") }?.forEach { it.delete() }
        thumbsDir.listFiles { f -> f.isFile && f.name.endsWith(".tmp") }?.forEach { it.delete() }
    }

    companion object {
        fun formatBytes(bytes: Long): String {
            if (bytes < 1024L) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024.0) return String.format(Locale.getDefault(), "%.1f KB", kb)
            val mb = kb / 1024.0
            if (mb < 1024.0) return String.format(Locale.getDefault(), "%.1f MB", mb)
            val gb = mb / 1024.0
            return String.format(Locale.getDefault(), "%.2f GB", gb)
        }

        fun formatDuration(durationMs: Long): String {
            val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
            val hours = totalSeconds / 3600L
            val minutes = (totalSeconds % 3600L) / 60L
            val seconds = totalSeconds % 60L
            return if (hours > 0L) {
                String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
            }
        }
    }
}
