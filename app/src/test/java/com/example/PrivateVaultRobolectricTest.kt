package com.example

import android.Manifest
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.FolderEntity
import com.example.data.MediaItemEntity
import com.example.data.MediaType
import com.example.data.VaultDatabase
import com.example.data.VaultMediaLoader
import com.example.data.VaultRepository
import com.example.data.VaultStorageManager
import com.example.security.SecurityPreferences
import com.example.security.UnlockMethod
import com.example.security.VaultCryptoEngine
import com.example.security.VaultKeyProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PrivateVaultRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: VaultDatabase
    private lateinit var repo: VaultRepository
    private lateinit var cryptoEngine: VaultCryptoEngine

    private class FakeKeyProvider : VaultKeyProvider {
        private val key: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        override fun getOrCreateMasterKey(): SecretKey = key
        override fun isHardwareKeystoreAvailable(): Boolean = true
        override fun getKeyAlgorithmLabel(): String = "AES-256-GCM (Robolectric)"
    }

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, VaultDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val storage = VaultStorageManager(context)
        cryptoEngine = VaultCryptoEngine(FakeKeyProvider())
        repo = VaultRepository(context, db.vaultDao(), storage, cryptoEngine, VaultMediaLoader(storage, cryptoEngine))
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `manifest enforces strict zero internet and zero broad storage permissions`() {
        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val perms = pkgInfo.requestedPermissions?.toSet().orEmpty()
        assertFalse("App must not request INTERNET", perms.contains(Manifest.permission.INTERNET))
        assertFalse("App must not request READ_EXTERNAL_STORAGE", perms.contains(Manifest.permission.READ_EXTERNAL_STORAGE))
        assertFalse("App must not request READ_MEDIA_IMAGES", perms.contains("android.permission.READ_MEDIA_IMAGES"))
        assertFalse("App must not request READ_MEDIA_VIDEO", perms.contains("android.permission.READ_MEDIA_VIDEO"))
        assertEquals(0, context.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
    }

    @Test
    fun `hierarchical folders create, move safely, prevent cycles, trash and restore`() = runTest {
        val root = repo.createFolder("Familia", null)
        val child = repo.createFolder("Hijos", root.id)
        val other = repo.createFolder("Viajes", null)

        // Cannot move parent into its own child
        assertFalse(repo.moveFolder(root.id, child.id))

        // Move child to other root folder and check updated logicalPath
        assertTrue(repo.moveFolder(child.id, other.id))
        val updatedChild = db.vaultDao().getFolderById(child.id)
        assertNotNull(updatedChild)
        assertEquals("Viajes / Hijos", updatedChild?.logicalPath)

        // Trash recursively & restore
        repo.trashFolderRecursive(other.id)
        assertTrue(repo.trashedFolders.first().any { it.id == other.id })
        assertTrue(repo.trashedFolders.first().any { it.id == child.id })

        repo.restoreFolderRecursive(other.id)
        assertTrue(repo.activeFolders.first().any { it.id == other.id })
        assertTrue(repo.activeFolders.first().any { it.id == child.id })
    }

    @Test
    fun `filename sanitization neutralizes path traversal characters`() {
        val safe = repo.storageManager.sanitizeExportFileName("../../evil/foto:1?.jpg")
        assertFalse(safe.contains(".."))
        assertFalse(safe.contains("/"))
        assertFalse(safe.contains(":"))
        assertFalse(safe.contains("?"))
    }

    @Test
    fun `media copy duplicates encrypted blob independently and trash moves cleanly`() = runTest {
        val folderA = repo.createFolder("A", null)
        val folderB = repo.createFolder("B", null)

        val blobName = "orig-1.pvault"
        val encRes = cryptoEngine.encryptBytesToFile("hello-photo".toByteArray(), repo.storageManager.blobFile(blobName))
        val item = MediaItemEntity(
            id = "orig-1",
            originalName = "recuerdo.jpg",
            mimeType = "image/jpeg",
            mediaType = MediaType.PHOTO,
            encryptedFileName = blobName,
            plainSizeBytes = encRes.plainSizeBytes,
            encryptedSizeBytes = encRes.encryptedSizeBytes,
            sha256Hash = encRes.sha256Hex,
            originalDate = System.currentTimeMillis(),
            folderId = folderA.id,
            logicalPath = folderA.logicalPath
        )
        db.vaultDao().insertMedia(item)

        val copiedCount = repo.copyMediaToFolder(listOf(item.id), folderB.id)
        assertEquals(1, copiedCount)
        assertEquals(2, repo.activeMedia.first().size)

        repo.trashMedia(listOf(item.id))
        assertEquals(1, repo.activeMedia.first().size)
        assertEquals(1, repo.trashedMedia.first().size)

        // Delete original permanently; copy MUST remain intact and decryptable
        repo.deleteMediaPermanently(listOf(item.id))
        val remaining = repo.activeMedia.first().single()
        val decrypted = cryptoEngine.decryptToBytes(repo.storageManager.blobFile(remaining.encryptedFileName))
        assertEquals("hello-photo", String(decrypted))
    }

    @Test
    fun `starter folders seed once without any fake media items`() = runTest {
        var marked = false
        repo.seedStarterFoldersIfNeeded { marked = true }
        assertTrue(marked)
        assertTrue(repo.activeFolders.first().isNotEmpty())
        assertEquals(0, repo.activeMedia.first().size)
    }

    @Test
    fun `pattern lock saves, verifies, rejects wrong or short patterns, and switches unlock method with PIN`() {
        val prefs = SecurityPreferences(context, cryptoEngine)
        val validPattern = listOf(0, 1, 2, 5)
        prefs.savePattern(validPattern, setAsActive = true)

        var state = prefs.loadState()
        assertTrue(state.isVaultConfigured)
        assertTrue(state.isPatternConfigured)
        assertEquals(UnlockMethod.PATTERN, state.unlockMethod)
        assertTrue(prefs.verifyPattern(validPattern))
        assertFalse(prefs.verifyPattern(listOf(0, 1, 2, 4)))
        assertFalse(prefs.verifyPattern(listOf(0, 1, 2)))

        var threwShort = false
        try {
            prefs.savePattern(listOf(0, 1, 2))
        } catch (_: IllegalArgumentException) {
            threwShort = true
        }
        assertTrue(threwShort)

        prefs.savePin("2580", setAsActive = true)
        state = prefs.loadState()
        assertTrue(state.isPinConfigured)
        assertTrue(state.isPatternConfigured)
        assertEquals(4, state.pinLength)
        assertEquals(UnlockMethod.PIN, state.unlockMethod)
        assertTrue(prefs.verifyPin("2580"))
        assertFalse(prefs.verifyPin("0000"))

        prefs.setUnlockMethod(UnlockMethod.PATTERN)
        assertEquals(UnlockMethod.PATTERN, prefs.loadState().unlockMethod)
    }

    @Test
    fun `createFolder persists favorite flag immediately`() = runTest {
        val favFolder = repo.createFolder("Favorita", null, isFavorite = true)
        val fetched = db.vaultDao().getFolderById(favFolder.id)
        assertNotNull(fetched)
        assertTrue(fetched!!.isFavorite)
    }
}
