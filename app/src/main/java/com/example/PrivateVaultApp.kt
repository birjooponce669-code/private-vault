package com.example

import android.app.Application
import com.example.data.VaultDatabase
import com.example.data.VaultMediaLoader
import com.example.data.VaultRepository
import com.example.data.VaultStorageManager
import com.example.security.AndroidKeyStoreKeyProvider
import com.example.security.SecurityPreferences
import com.example.security.VaultCryptoEngine
import com.example.security.VaultKeyProvider

class VaultContainer(app: Application) {
    val keyProvider: VaultKeyProvider by lazy { AndroidKeyStoreKeyProvider() }
    val cryptoEngine: VaultCryptoEngine by lazy { VaultCryptoEngine(keyProvider) }
    val securityPreferences: SecurityPreferences by lazy { SecurityPreferences(app, cryptoEngine) }
    val storageManager: VaultStorageManager by lazy { VaultStorageManager(app) }
    val database: VaultDatabase by lazy { VaultDatabase.getInstance(app) }
    val mediaLoader: VaultMediaLoader by lazy { VaultMediaLoader(storageManager, cryptoEngine) }
    val repository: VaultRepository by lazy {
        VaultRepository(
            context = app,
            dao = database.vaultDao(),
            storageManager = storageManager,
            cryptoEngine = cryptoEngine,
            mediaLoader = mediaLoader
        )
    }
}

class PrivateVaultApp : Application() {
    lateinit var container: VaultContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = VaultContainer(this)
        // Clean up any leftover temp files if a previous process terminated unexpectedly
        container.storageManager.clearShareTempCache()
        container.storageManager.deleteTempFiles()
    }
}
