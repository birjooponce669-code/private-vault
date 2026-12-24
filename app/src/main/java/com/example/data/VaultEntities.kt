package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

object MediaType {
    const val PHOTO = "PHOTO"
    const val VIDEO = "VIDEO"
}

object SourceOrigin {
    const val GALLERY = "GALLERY"
    const val GOOGLE_PHOTOS = "GOOGLE_PHOTOS"
    const val SHARED = "SHARED"
    const val BACKUP = "BACKUP"
}

@Entity(
    tableName = "folders",
    indices = [
        Index(value = ["parentId"]),
        Index(value = ["isTrashed"])
    ]
)
data class FolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val parentId: String? = null,
    val iconName: String = "folder",
    val colorHex: String = "#2979FF",
    val coverMediaId: String? = null,
    val logicalPath: String,
    val isFavorite: Boolean = false,
    val isTrashed: Boolean = false,
    val trashedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "media_items",
    indices = [
        Index(value = ["folderId"]),
        Index(value = ["mediaType"]),
        Index(value = ["isTrashed"]),
        Index(value = ["sha256Hash"])
    ]
)
data class MediaItemEntity(
    @PrimaryKey val id: String,
    val originalName: String,
    val mimeType: String,
    val mediaType: String,
    val encryptedFileName: String,
    val thumbnailFileName: String? = null,
    val plainSizeBytes: Long,
    val encryptedSizeBytes: Long,
    val sha256Hash: String,
    val originalDate: Long,
    val importedAt: Long = System.currentTimeMillis(),
    val folderId: String? = null,
    val logicalPath: String = "Raíz",
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0L,
    val isFavorite: Boolean = false,
    val isTrashed: Boolean = false,
    val trashedAt: Long? = null,
    val encryptionAlgo: String = "AES-256-GCM",
    val encryptionVersion: Int = 1,
    val sourceOrigin: String = SourceOrigin.GALLERY,
    val originalMetadataJson: String = "{}",
    val isCloudOriginalVerified: Boolean = true
)

@Entity(
    tableName = "security_logs",
    indices = [Index(value = ["timestamp"])]
)
data class SecurityLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val eventType: String,
    val description: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isWarning: Boolean = false
)
