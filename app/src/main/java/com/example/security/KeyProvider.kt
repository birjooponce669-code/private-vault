package com.example.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

interface VaultKeyProvider {
    fun getOrCreateMasterKey(): SecretKey
    fun isHardwareKeystoreAvailable(): Boolean
    fun getKeyAlgorithmLabel(): String
}

/**
 * Production key provider backed exclusively by AndroidKeyStore.
 * The AES-256 master key never leaves the secure keystore boundary.
 */
class AndroidKeyStoreKeyProvider(
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) : VaultKeyProvider {

    companion object {
        const val DEFAULT_KEY_ALIAS = "private_vault_master_aes256_v1"
        private const val ANDROID_KEY_STORE = "AndroidKeyStore"
    }

    @Volatile
    private var cachedKey: SecretKey? = null

    override fun getOrCreateMasterKey(): SecretKey {
        cachedKey?.let { return it }
        synchronized(this) {
            cachedKey?.let { return it }
            val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
            val existingEntry = keyStore.getEntry(keyAlias, null)
            if (existingEntry is KeyStore.SecretKeyEntry) {
                return existingEntry.secretKey.also { cachedKey = it }
            }

            val keyGenerator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES,
                ANDROID_KEY_STORE
            )
            val spec = KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()

            keyGenerator.init(spec)
            return keyGenerator.generateKey().also { cachedKey = it }
        }
    }

    override fun isHardwareKeystoreAvailable(): Boolean {
        return try {
            val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
            keyStore.containsAlias(keyAlias)
        } catch (_: Exception) {
            false
        }
    }

    override fun getKeyAlgorithmLabel(): String = "AES-256-GCM (Android Keystore)"
}
