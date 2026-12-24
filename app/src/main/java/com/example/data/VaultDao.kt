package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface VaultDao {

    // ---------- Folders ----------

    @Query("SELECT * FROM folders WHERE isTrashed = 0 ORDER BY isFavorite DESC, name COLLATE NOCASE ASC")
    fun observeActiveFolders(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders WHERE isTrashed = 1 ORDER BY trashedAt DESC")
    fun observeTrashedFolders(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders WHERE isTrashed = 0")
    suspend fun getAllActiveFoldersSync(): List<FolderEntity>

    @Query("SELECT * FROM folders")
    suspend fun getAllFoldersSync(): List<FolderEntity>

    @Query("SELECT * FROM folders WHERE id = :id LIMIT 1")
    suspend fun getFolderById(id: String): FolderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolder(folder: FolderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolders(folders: List<FolderEntity>)

    @Update
    suspend fun updateFolder(folder: FolderEntity)

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun deleteFolderById(id: String)

    @Query("UPDATE folders SET isTrashed = :trashed, trashedAt = :trashedAt, updatedAt = :updatedAt WHERE id IN (:ids)")
    suspend fun setFoldersTrashed(ids: List<String>, trashed: Boolean, trashedAt: Long?, updatedAt: Long)

    @Query("UPDATE folders SET isFavorite = :favorite, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setFolderFavorite(id: String, favorite: Boolean, updatedAt: Long)

    // ---------- Media Items ----------

    @Query("SELECT * FROM media_items WHERE isTrashed = 0 ORDER BY importedAt DESC")
    fun observeActiveMedia(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE isTrashed = 1 ORDER BY trashedAt DESC")
    fun observeTrashedMedia(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE isTrashed = 0")
    suspend fun getAllActiveMediaSync(): List<MediaItemEntity>

    @Query("SELECT * FROM media_items")
    suspend fun getAllMediaSync(): List<MediaItemEntity>

    @Query("SELECT * FROM media_items WHERE id = :id LIMIT 1")
    suspend fun getMediaById(id: String): MediaItemEntity?

    @Query("SELECT * FROM media_items WHERE sha256Hash = :hash AND isTrashed = 0 LIMIT 1")
    suspend fun findActiveBySha256(hash: String): MediaItemEntity?

    @Query("SELECT * FROM media_items WHERE folderId = :folderId AND isTrashed = 0")
    suspend fun getActiveMediaInFolderSync(folderId: String): List<MediaItemEntity>

    @Query("SELECT * FROM media_items WHERE folderId IN (:folderIds) AND isTrashed = 0")
    suspend fun getActiveMediaInFoldersSync(folderIds: List<String>): List<MediaItemEntity>

    @Query("SELECT * FROM media_items WHERE folderId IN (:folderIds)")
    suspend fun getAllMediaInFoldersSync(folderIds: List<String>): List<MediaItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMedia(item: MediaItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMediaList(items: List<MediaItemEntity>)

    @Update
    suspend fun updateMedia(item: MediaItemEntity)

    @Query("UPDATE media_items SET isFavorite = :favorite WHERE id = :id")
    suspend fun setMediaFavorite(id: String, favorite: Boolean)

    @Query("UPDATE media_items SET isFavorite = :favorite WHERE id IN (:ids)")
    suspend fun setMediaListFavorite(ids: List<String>, favorite: Boolean)

    @Query("UPDATE media_items SET folderId = :folderId, logicalPath = :logicalPath WHERE id IN (:ids)")
    suspend fun moveMediaItems(ids: List<String>, folderId: String?, logicalPath: String)

    @Query("UPDATE media_items SET isTrashed = :trashed, trashedAt = :trashedAt WHERE id IN (:ids)")
    suspend fun setMediaTrashed(ids: List<String>, trashed: Boolean, trashedAt: Long?)

    @Query("DELETE FROM media_items WHERE id = :id")
    suspend fun deleteMediaById(id: String)

    @Query("DELETE FROM media_items WHERE id IN (:ids)")
    suspend fun deleteMediaByIds(ids: List<String>)

    @Query("SELECT * FROM media_items WHERE isTrashed = 1 AND trashedAt IS NOT NULL AND trashedAt < :cutoffMs")
    suspend fun getExpiredTrashedMedia(cutoffMs: Long): List<MediaItemEntity>

    @Query("SELECT * FROM folders WHERE isTrashed = 1 AND trashedAt IS NOT NULL AND trashedAt < :cutoffMs")
    suspend fun getExpiredTrashedFolders(cutoffMs: Long): List<FolderEntity>

    @Query("SELECT COUNT(*) FROM media_items")
    suspend fun getTotalMediaCount(): Int

    // ---------- Security Logs ----------

    @Query("SELECT * FROM security_logs ORDER BY timestamp DESC LIMIT 200")
    fun observeSecurityLogs(): Flow<List<SecurityLogEntity>>

    @Insert
    suspend fun insertLog(log: SecurityLogEntity)

    @Query("DELETE FROM security_logs WHERE timestamp < :cutoffMs")
    suspend fun pruneOldLogs(cutoffMs: Long)

    @Query("DELETE FROM security_logs")
    suspend fun clearLogs()
}
