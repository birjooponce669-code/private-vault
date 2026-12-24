package com.example.security

import android.media.MediaDataSource
import android.util.LruCache
import java.io.File
import java.io.RandomAccessFile
import java.util.Arrays
import javax.crypto.SecretKey

/**
 * Random-access MediaDataSource that decrypts AES-256-GCM chunks on demand strictly in RAM.
 * Zero bytes of unencrypted video ever touch the filesystem.
 */
class EncryptedMediaDataSource(
    encryptedFile: File,
    private val cryptoEngine: VaultCryptoEngine,
    private val key: SecretKey = cryptoEngine.masterKey()
) : MediaDataSource() {

    private val lock = Any()
    private val raf = RandomAccessFile(encryptedFile, "r")
    private val indexPair = cryptoEngine.buildChunkIndex(encryptedFile)
    private val header = indexPair.first
    private val chunkOffsets = indexPair.second

    // Keep at most 2 decrypted chunks (~2 MiB) in RAM for smooth sequential playback & seeking.
    private val chunkCache = object : LruCache<Int, ByteArray>(2) {
        override fun entryRemoved(evicted: Boolean, key: Int, oldValue: ByteArray, newValue: ByteArray?) {
            Arrays.fill(oldValue, 0.toByte())
        }
    }

    @Volatile
    private var closed = false

    override fun getSize(): Long = header.plaintextSize

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (closed || size <= 0) return if (closed) -1 else 0
        if (position < 0 || position >= header.plaintextSize) return -1

        synchronized(lock) {
            if (closed) return -1
            var remaining = minOf(size.toLong(), header.plaintextSize - position).toInt()
            var totalRead = 0
            var currentPos = position

            while (remaining > 0) {
                val chunkIndex = (currentPos / header.chunkSize).toInt()
                if (chunkIndex < 0 || chunkIndex >= chunkOffsets.size) break

                val inChunkOffset = (currentPos % header.chunkSize).toInt()
                val chunkData = getDecryptedChunk(chunkIndex)
                val available = chunkData.size - inChunkOffset
                if (available <= 0) break

                val toCopy = minOf(remaining, available)
                System.arraycopy(chunkData, inChunkOffset, buffer, offset + totalRead, toCopy)

                totalRead += toCopy
                currentPos += toCopy
                remaining -= toCopy
            }

            return if (totalRead == 0) -1 else totalRead
        }
    }

    private fun getDecryptedChunk(chunkIndex: Int): ByteArray {
        chunkCache.get(chunkIndex)?.let { return it }
        val decrypted = cryptoEngine.readAuthenticatedChunk(
            raf = raf,
            header = header,
            chunkOffset = chunkOffsets[chunkIndex],
            chunkIndex = chunkIndex,
            key = key
        )
        chunkCache.put(chunkIndex, decrypted)
        return decrypted
    }

    override fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            chunkCache.evictAll()
            try {
                raf.close()
            } catch (_: Exception) {
            }
        }
    }
}
