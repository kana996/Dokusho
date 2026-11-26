package com.moyue.reader.format

import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

object TextDecoding {
    private val gb18030: Charset = runCatching { Charset.forName("GB18030") }.getOrDefault(Charsets.UTF_8)
    private val big5: Charset = runCatching { Charset.forName("Big5") }.getOrDefault(Charsets.UTF_8)

    fun decode(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }

        declaredCharset(bytes)?.let { charset ->
            decodeStrict(bytes, charset)?.let { return it }
        }

        decodeStrict(bytes, Charsets.UTF_8)?.let { return it }
        decodeStrict(bytes, gb18030)?.let { return it }
        decodeStrict(bytes, big5)?.let { return it }
        decodeStrict(bytes, Charsets.ISO_8859_1)?.let { return it }
        return String(bytes, Charsets.UTF_8)
    }

    private fun declaredCharset(bytes: ByteArray): Charset? {
        val head = runCatching { String(bytes, 0, minOf(bytes.size, 4096), Charsets.ISO_8859_1) }.getOrNull() ?: return null
        val meta = Regex("(?i)<meta[^>]+charset\\s*=\\s*[\"']?([a-zA-Z0-9_\\-]+)")
            .find(head)?.groupValues?.getOrNull(1)
        val xml = Regex("(?i)<\\?xml[^>]+encoding\\s*=\\s*[\"']([a-zA-Z0-9_\\-]+)")
            .find(head)?.groupValues?.getOrNull(1)
        val name = meta ?: xml ?: return null
        val normalized = when (name.lowercase()) {
            "gb2312", "gbk", "gb_2312", "x-gbk" -> "GB18030"
            "utf8" -> "UTF-8"
            else -> name
        }
        return runCatching { Charset.forName(normalized) }.getOrNull()
    }

    private fun decodeStrict(bytes: ByteArray, charset: Charset): String? {
        return runCatching {
            val decoder = charset.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        }.getOrNull()
    }
}
