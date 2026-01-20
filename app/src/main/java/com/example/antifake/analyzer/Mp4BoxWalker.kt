package com.example.antifake.analyzer

import android.util.Log
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Универсальный обход MP4 (ISO BMFF) с извлечением payload
 */
object Mp4BoxWalker {

    private const val TAG = "Mp4BoxWalker"
    private const val VERBOSE = false

    fun walk(
        input: InputStream,
        onBox: (path: String, type: String, payload: ByteArray?) -> Unit
    ) {
        walkInternal(input, "", 0, onBox)
    }

    private fun walkInternal(
        input: InputStream,
        path: String,
        depth: Int,
        onBox: (path: String, type: String, payload: ByteArray?) -> Unit
    ) {
        while (true) {

            val header = ByteArray(8)
            val read = input.read(header)
            if (read < 8) return

            val buffer = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
            val size = buffer.int.toLong()
            val typeBytes = ByteArray(4)
            buffer.get(typeBytes)
            val type = String(typeBytes, Charsets.US_ASCII)

            if (size < 8) return

            val payloadSize = size - 8
            val payload = if (payloadSize > 0) {
                input.readNBytes(payloadSize.toInt())
            } else {
                null
            }

            val fullPath = if (path.isEmpty()) type else "$path/$type"

            if (VERBOSE) {
                Log.d(TAG, "↳ $type ($size)")
            }

            onBox(fullPath, type, payload)

            if (isContainer(type) && payload != null) {
                walkInternal(
                    payload.inputStream(),
                    fullPath,
                    depth + 1,
                    onBox
                )
            }
        }
    }

    private fun isContainer(type: String): Boolean {
        return type in setOf(
            "moov",
            "trak",
            "mdia",
            "minf",
            "stbl",
            "dinf",
            "edts",
            "udta",
            "meta"
        )
    }
}
