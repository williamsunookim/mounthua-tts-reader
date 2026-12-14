package com.mounthua.ttsreader.data

import java.io.BufferedInputStream
import java.io.InputStream
import java.nio.charset.Charset

object EncodingDetector {

    private val CP949: Charset = try {
        Charset.forName("x-windows-949")
    } catch (_: Exception) {
        try {
            Charset.forName("MS949")
        } catch (_: Exception) {
            Charset.forName("EUC-KR")
        }
    }

    /**
     * Detects text charset from the leading bytes of [bytes].
     * Supports UTF-8 BOM, UTF-16LE/BE BOM, strict UTF-8 validation, and Korean CP949/EUC-KR fallback.
     */
    fun detectCharset(bytes: ByteArray, length: Int = bytes.size): Charset {
        val len = length.coerceAtMost(bytes.size)
        if (len >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            return Charsets.UTF_8
        }
        if (len >= 2) {
            if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
                return Charsets.UTF_16LE
            }
            if (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
                return Charsets.UTF_16BE
            }
        }
        return if (isValidUtf8(bytes, len)) Charsets.UTF_8 else CP949
    }

    fun detectCharset(stream: BufferedInputStream, sampleSize: Int = 65536): Charset {
        stream.mark(sampleSize)
        val buffer = ByteArray(sampleSize)
        var total = 0
        while (total < sampleSize) {
            val read = stream.read(buffer, total, sampleSize - total)
            if (read <= 0) break
            total += read
        }
        stream.reset()
        return detectCharset(buffer, total)
    }

    /**
     * Validates strict UTF-8 multi-byte sequences, ignoring an incomplete sequence at the very end of the sample buffer.
     */
    fun isValidUtf8(bytes: ByteArray, length: Int): Boolean {
        var i = 0
        var sawMultiByte = false
        while (i < length) {
            val b0 = bytes[i].toInt() and 0xFF
            if (b0 <= 0x7F) {
                i++
                continue
            }
            val expectedContinuation = when {
                b0 in 0xC2..0xDF -> 1
                b0 in 0xE0..0xEF -> 2
                b0 in 0xF0..0xF4 -> 3
                else -> return false
            }
            // If truncated right at the end of sample buffer, stop gracefully
            if (i + expectedContinuation >= length) {
                break
            }
            // Check overlong / surrogate edge cases
            val b1 = bytes[i + 1].toInt() and 0xFF
            if (b0 == 0xE0 && b1 < 0xA0) return false
            if (b0 == 0xED && b1 >= 0xA0) return false
            if (b0 == 0xF0 && b1 < 0x90) return false
            if (b0 == 0xF4 && b1 >= 0x90) return false

            for (k in 1..expectedContinuation) {
                val bk = bytes[i + k].toInt() and 0xFF
                if ((bk and 0xC0) != 0x80) return false
            }
            sawMultiByte = true
            i += 1 + expectedContinuation
        }
        return sawMultiByte || true
    }

    fun openReader(inputStream: InputStream): Pair<BufferedInputStream, Charset> {
        val buffered = if (inputStream is BufferedInputStream) {
            inputStream
        } else {
            BufferedInputStream(inputStream, 131072)
        }
        val charset = detectCharset(buffered)
        return buffered to charset
    }
}
