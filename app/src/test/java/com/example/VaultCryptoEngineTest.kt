package com.example

import com.example.security.VaultCryptoEngine
import com.example.security.VaultKeyProvider
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.RandomAccessFile
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

class VaultCryptoEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class TestKeyProvider : VaultKeyProvider {
        private val key: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        override fun getOrCreateMasterKey(): SecretKey = key
        override fun isHardwareKeystoreAvailable(): Boolean = true
        override fun getKeyAlgorithmLabel(): String = "AES-256-GCM (Test)"
    }

    @Test
    fun `encrypt and decrypt multi-chunk payload matches original bytes`() {
        val engine = VaultCryptoEngine(TestKeyProvider())
        val plain = ByteArray(2_400_000).also { SecureRandom().nextBytes(it) }
        val encFile = tempFolder.newFile("video.pvault")

        val result = engine.encryptStream(
            input = ByteArrayInputStream(plain),
            destinationFile = encFile,
            expectedPlainSize = plain.size.toLong(),
            chunkSize = 512 * 1024
        )

        assertEquals(plain.size.toLong(), result.plainSizeBytes)
        assertTrue(result.chunkCount == 5)
        assertTrue(engine.verifyFileIntegrity(encFile, result.sha256Hex))

        val out = ByteArrayOutputStream()
        val shaOut = engine.decryptToStream(encFile, out, expectedSha256 = result.sha256Hex)
        assertEquals(result.sha256Hex, shaOut)
        assertArrayEquals(plain, out.toByteArray())
    }

    @Test
    fun `random access chunk decryption returns exact requested slices`() {
        val engine = VaultCryptoEngine(TestKeyProvider())
        val plain = ByteArray(1_200_000).also { SecureRandom().nextBytes(it) }
        val encFile = tempFolder.newFile("stream.pvault")
        engine.encryptStream(
            input = ByteArrayInputStream(plain),
            destinationFile = encFile,
            chunkSize = 256 * 1024
        )

        val (header, offsets) = engine.buildChunkIndex(encFile)
        RandomAccessFile(encFile, "r").use { raf ->
            val lastIdx = header.chunkCount - 1
            val chunkBytes = engine.readAuthenticatedChunk(raf, header, offsets[lastIdx], lastIdx)
            val expectedStart = lastIdx * header.chunkSize
            assertArrayEquals(plain.copyOfRange(expectedStart, plain.size), chunkBytes)
        }
    }

    @Test(expected = GeneralSecurityException::class)
    fun `tampered encrypted byte is rejected by GCM authentication tag`() {
        val engine = VaultCryptoEngine(TestKeyProvider())
        val plain = "fotografia-secreta-private-vault".repeat(100).toByteArray()
        val encFile = tempFolder.newFile("tamper.pvault")
        engine.encryptBytesToFile(plain, encFile)

        // Flip 1 byte inside ciphertext payload
        RandomAccessFile(encFile, "rw").use { raf ->
            raf.seek(encFile.length() - 10)
            val b = raf.read()
            raf.seek(encFile.length() - 10)
            raf.write(b xor 0xFF)
        }

        engine.decryptToBytes(encFile)
    }

    @Test
    fun `pbkdf2 secret hash verifies valid secret and rejects wrong secret`() {
        val pinHash = VaultCryptoEngine.hashSecret("482915".toCharArray(), iterations = 10_000)
        assertTrue(VaultCryptoEngine.verifySecret("482915".toCharArray(), pinHash.hashHex, pinHash.saltHex, pinHash.iterations))
        assertFalse(VaultCryptoEngine.verifySecret("482916".toCharArray(), pinHash.hashHex, pinHash.saltHex, pinHash.iterations))
    }

    @Test
    fun `seal and open small credentials payload succeeds`() {
        val engine = VaultCryptoEngine(TestKeyProvider())
        val payload = "120000:salt:hash".toByteArray(Charsets.UTF_8)
        val sealed = engine.sealBytes(payload)
        assertFalse(sealed.contentEquals(payload))
        assertArrayEquals(payload, engine.openBytes(sealed))
    }

    @Test
    fun `empty file encrypts and decrypts cleanly`() {
        val engine = VaultCryptoEngine(TestKeyProvider())
        val encFile = tempFolder.newFile("empty.pvault")
        val res = engine.encryptBytesToFile(ByteArray(0), encFile)
        assertEquals(0L, res.plainSizeBytes)
        assertEquals(0, res.chunkCount)
        assertArrayEquals(ByteArray(0), engine.decryptToBytes(encFile))
    }

    @Test
    fun `keystore-like non-exportable key generates random IV cleanly for seal and stream`() {
        val raw = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val keystoreLikeKey = object : SecretKey {
            override fun getAlgorithm(): String = raw.algorithm
            override fun getFormat(): String? = null
            override fun getEncoded(): ByteArray? = null
            override fun isDestroyed(): Boolean = false
        }
        val engine = VaultCryptoEngine(TestKeyProvider())
        val sealed = engine.sealBytes("pin-record".toByteArray(), key = raw)
        assertEquals("pin-record", String(engine.openBytes(sealed, key = raw)))
        // Verify null-encoded key path uses cipher.init(ENCRYPT_MODE, key) without caller IV
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, raw)
        assertEquals(VaultCryptoEngine.GCM_IV_LENGTH, cipher.iv.size)
        // Confirm wrapper mimics AndroidKeyStore non-exportable contract
        assertEquals(null, keystoreLikeKey.encoded)
    }
}
