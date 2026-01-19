package com.example.antifake.analyzer

import android.util.Log
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Низкоуровневый обход MP4-боксов (ISO BMFF)
 */
object Mp4BoxWalker {

    private const val TAG = "Mp4BoxWalker"

    fun walk(
        input: InputStream,
        onBox: (path: String, type: String, size: Long) -> Unit
    ) {
        walkInternal(input, 0, "", onBox)
    }

    private fun walkInternal(
        input: InputStream,
        depth: Int,
        path: String,
        onBox: (path: String, type: String, size: Long) -> Unit
    ) {
        while (true) {
            val header = ByteArray(8)
            val read = input.read(header)
            if (read < 8) return

            val buffer = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
            val size32 = buffer.int.toLong()
            val typeBytes = ByteArray(4)
            buffer.get(typeBytes)
            val type = String(typeBytes, Charsets.US_ASCII)

            if (size32 < 8) return

            val fullPath = if (path.isEmpty()) type else "$path/$type"

            Log.d(TAG, "${"  ".repeat(depth)}↳ $type ($size32)")
            onBox(fullPath, type, size32)

            val payloadSize = size32 - 8
            if (payloadSize <= 0) continue

            if (isContainer(type)) {
                val limited = input.readNBytes(payloadSize.toInt())
                walkInternal(
                    limited.inputStream(),
                    depth + 1,
                    fullPath,
                    onBox
                )
            } else {
                input.skip(payloadSize)
            }
        }
    }

    private fun isContainer(type: String): Boolean {
        return type in setOf(
            "moov", "trak", "mdia", "minf", "stbl",
            "dinf", "edts", "udta", "meta"
        )
    }
}
