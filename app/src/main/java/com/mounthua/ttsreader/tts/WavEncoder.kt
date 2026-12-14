package com.mounthua.ttsreader.tts

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

object WavEncoder {

    /**
     * Wraps raw little-endian PCM bytes into a standard 44-byte RIFF/WAVE container.
     * Gemini TTS returns 24000 Hz, 16-bit signed mono PCM by default.
     */
    fun pcmToWav(
        pcmBytes: ByteArray,
        sampleRate: Int = 24000,
        channels: Int = 1,
        bitsPerSample: Int = 16
    ): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = (channels * bitsPerSample / 8).toShort()
        val dataSize = pcmBytes.size
        val chunkSize = 36 + dataSize

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put('R'.code.toByte())
            put('I'.code.toByte())
            put('F'.code.toByte())
            put('F'.code.toByte())
            putInt(chunkSize)
            put('W'.code.toByte())
            put('A'.code.toByte())
            put('V'.code.toByte())
            put('E'.code.toByte())
            put('f'.code.toByte())
            put('m'.code.toByte())
            put('t'.code.toByte())
            put(' '.code.toByte())
            putInt(16) // PCM subchunk size
            putShort(1) // PCM format
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign)
            putShort(bitsPerSample.toShort())
            put('d'.code.toByte())
            put('a'.code.toByte())
            put('t'.code.toByte())
            put('a'.code.toByte())
            putInt(dataSize)
        }.array()

        val out = ByteArrayOutputStream(44 + dataSize)
        out.write(header)
        out.write(pcmBytes)
        return out.toByteArray()
    }
}

class AudioCacheManager(
    storageRoot: File,
    private val maxCacheBytes: Long = 600L * 1024L * 1024L // 600 MB persistent audio vault
) {
    private val dir: File = File(storageRoot, "tts_vault").apply { mkdirs() }

    fun getFileForKey(key: String): File {
        val hash = sha256(key)
        return File(dir, "$hash.wav")
    }

    fun getExisting(key: String): File? {
        val file = getFileForKey(key)
        if (file.exists() && file.length() > 44L) {
            file.setLastModified(System.currentTimeMillis())
            return file
        }
        return null
    }

    fun putBytes(key: String, wavBytes: ByteArray): File {
        val target = getFileForKey(key)
        val tmp = File(dir, "${target.name}.tmp")
        tmp.writeBytes(wavBytes)
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            target.writeBytes(wavBytes)
            tmp.delete()
        }
        trimIfNeeded()
        return target
    }

    fun remove(key: String) {
        val file = getFileForKey(key)
        if (file.exists()) file.delete()
    }

    fun totalSizeBytes(): Long {
        return dir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    fun clearAll() {
        dir.listFiles()?.forEach { it.delete() }
    }

    fun trimIfNeeded() {
        val files = dir.listFiles()?.filter { it.isFile && it.name.endsWith(".wav") } ?: return
        var total = files.sumOf { it.length() }
        if (total <= maxCacheBytes) return
        val sortedOldestFirst = files.sortedBy { it.lastModified() }
        for (file in sortedOldestFirst) {
            if (total <= maxCacheBytes * 8 / 10) break
            val len = file.length()
            if (file.delete()) {
                total -= len
            }
        }
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }
}
