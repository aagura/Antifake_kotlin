package com.example.antifake.analyzer

import android.util.Log
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.EOFException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import kotlin.math.min

object Mp4BoxWalker {

    private const val TAG = "Mp4BoxWalker"

    private const val DEFAULT_MAX_PAYLOAD_BYTES = 256 * 1024 // 256 KB

    fun walk(
        input: InputStream,
        onBox: (path: String, type: String, payload: ByteArray?) -> Unit
    ) {
        walkWithOffsets(input) { path, type, payload, _, _ ->
            onBox(path, type, payload)
        }
    }

    fun walkWithOffsets(
        input: InputStream,
        maxPayloadBytes: Int = DEFAULT_MAX_PAYLOAD_BYTES,
        onBox: (path: String, type: String, payload: ByteArray?, offset: Long, size: Long) -> Unit
    ) {
        val bin = if (input is BufferedInputStream) input else BufferedInputStream(input)

        try {
            parseStream(
                stream = bin,
                basePath = "",
                baseOffset = 0L,
                bytesAvailable = null,
                depth = 0,
                maxPayloadBytes = maxPayloadBytes,
                onBox = onBox
            )
        } catch (e: EOFException) {
            Log.w(TAG, "Unexpected EOF at top-level: ${e.message}")
        } catch (e: Exception) {
            Log.w(TAG, "Mp4BoxWalker stopped: ${e.message}")
        }
    }

    private fun parseStream(
        stream: InputStream,
        basePath: String,
        baseOffset: Long,
        bytesAvailable: Long?,
        depth: Int,
        maxPayloadBytes: Int,
        onBox: (path: String, type: String, payload: ByteArray?, offset: Long, size: Long) -> Unit
    ) {
        var consumed = 0L

        while (true) {
            if (bytesAvailable != null && consumed >= bytesAvailable) return

            val headerStartOffset = baseOffset + consumed

            val header = tryReadBoxHeader(stream) ?: return
            consumed += header.headerBytesRead

            val boxType = header.type
            val boxSize = header.boxSize
            val headerSize = header.headerSize

            // size==0 (до EOF) — внутри контейнера можно вычислить по bytesAvailable,
            // на top-level неизвестно => останавливаемся, чтобы не ловить EOF
            if (boxSize == 0L) {
                if (bytesAvailable != null) {
                    val remaining = (bytesAvailable - consumed).coerceAtLeast(0L)
                    val inferredSize = headerSize.toLong() + remaining
                    val path = if (basePath.isEmpty()) boxType else "$basePath/$boxType"

                    val indent = "  ".repeat(depth)
                    Log.d(TAG, "$indent↳ $boxType (size=EOF -> inferred=$inferredSize)")

                    // считаем, что payload = remaining, но не читаем (слишком рискованно)
                    onBox(path, boxType, null, headerStartOffset, inferredSize)
                } else {
                    Log.w(TAG, "Box size=0 at $headerStartOffset for type=$boxType; stopping parsing (unknown file length).")
                }
                return
            }

            if (boxSize < headerSize) {
                Log.w(TAG, "Invalid box size: type=$boxType size=$boxSize header=$headerSize at $headerStartOffset")
                return
            }

            val payloadSize = boxSize - headerSize

            // Если мы внутри контейнера с известной длиной — не даём выйти за пределы
            if (bytesAvailable != null && consumed + payloadSize > bytesAvailable) {
                Log.w(TAG, "Box overruns container bounds: $boxType wants $payloadSize bytes, remaining=${bytesAvailable - consumed}. Stop.")
                return
            }

            val path = if (basePath.isEmpty()) boxType else "$basePath/$boxType"
            val indent = "  ".repeat(depth)
            Log.d(TAG, "$indent↳ $boxType ($boxSize)")

            // mdat не читаем
            if (boxType == "mdat") {
                safeSkip(stream, payloadSize)
                consumed += payloadSize
                onBox(path, boxType, null, headerStartOffset, boxSize)
                continue
            }

            val isContainer = isContainerBox(boxType)

            val payload: ByteArray? =
                if (payloadSize <= 0L) {
                    ByteArray(0)
                } else if (payloadSize > maxPayloadBytes) {
                    safeSkip(stream, payloadSize)
                    consumed += payloadSize
                    null
                } else {
                    val b = safeRead(stream, payloadSize.toInt()) ?: run {
                        // EOF во время чтения payload — просто выходим
                        Log.w(TAG, "Unexpected EOF while reading payload for $path (wanted=$payloadSize)")
                        return
                    }
                    consumed += payloadSize
                    b
                }

            onBox(path, boxType, payload, headerStartOffset, boxSize)

            if (isContainer && payload != null) {
                if (boxType == "meta" && payload.size >= 4) {
                    val childPayload = payload.copyOfRange(4, payload.size)
                    parseChildContainer(
                        childPayload = childPayload,
                        childBasePath = path,
                        childBaseOffset = headerStartOffset + headerSize + 4L,
                        depth = depth + 1,
                        maxPayloadBytes = maxPayloadBytes,
                        onBox = onBox
                    )
                } else {
                    parseChildContainer(
                        childPayload = payload,
                        childBasePath = path,
                        childBaseOffset = headerStartOffset + headerSize,
                        depth = depth + 1,
                        maxPayloadBytes = maxPayloadBytes,
                        onBox = onBox
                    )
                }
            }
        }
    }

    private fun parseChildContainer(
        childPayload: ByteArray,
        childBasePath: String,
        childBaseOffset: Long,
        depth: Int,
        maxPayloadBytes: Int,
        onBox: (path: String, type: String, payload: ByteArray?, offset: Long, size: Long) -> Unit
    ) {
        try {
            val childStream = ByteArrayInputStream(childPayload)
            parseStream(
                stream = childStream,
                basePath = childBasePath,
                baseOffset = childBaseOffset,
                bytesAvailable = childPayload.size.toLong(),
                depth = depth,
                maxPayloadBytes = maxPayloadBytes,
                onBox = onBox
            )
        } catch (e: EOFException) {
            Log.w(TAG, "Unexpected EOF inside container $childBasePath: ${e.message}")
        } catch (e: Exception) {
            Log.w(TAG, "Child container parse stopped at $childBasePath: ${e.message}")
        }
    }

    private data class HeaderInfo(
        val boxSize: Long,
        val type: String,
        val headerSize: Int,
        val headerBytesRead: Long
    )

    private fun tryReadBoxHeader(stream: InputStream): HeaderInfo? {
        val first8 = safeRead(stream, 8) ?: return null
        if (first8.size < 8) return null

        val bb = ByteBuffer.wrap(first8).order(ByteOrder.BIG_ENDIAN)
        val size32 = bb.int.toLong() and 0xFFFFFFFFL
        val type = readFourCC(bb)

        return when (size32) {
            0L -> {
                // extends to EOF (unknown) — special-case in parseStream
                HeaderInfo(boxSize = 0L, type = type, headerSize = 8, headerBytesRead = 8)
            }
            1L -> {
                val extra8 = safeRead(stream, 8) ?: throw EOFException("EOF while reading largesize for $type")
                val bb2 = ByteBuffer.wrap(extra8).order(ByteOrder.BIG_ENDIAN)
                HeaderInfo(boxSize = bb2.long, type = type, headerSize = 16, headerBytesRead = 16)
            }
            else -> {
                HeaderInfo(boxSize = size32, type = type, headerSize = 8, headerBytesRead = 8)
            }
        }
    }

    private fun readFourCC(bb: ByteBuffer): String {
        val b = ByteArray(4)
        bb.get(b)
        return String(b, Charset.forName("US-ASCII"))
    }

    private fun isContainerBox(type: String): Boolean {
        return type in setOf(
            "moov", "trak", "mdia", "minf", "stbl", "edts", "dinf",
            "udta", "meta", "ilst",
            "moof", "traf", "mvex",
            "iprp", "ipco", "sinf", "schi"
        )
    }

    private fun safeRead(stream: InputStream, n: Int): ByteArray? {
        val buf = ByteArray(n)
        var off = 0
        while (off < n) {
            val r = stream.read(buf, off, n - off)
            if (r == -1) {
                return if (off == 0) null else buf.copyOf(off)
            }
            off += r
        }
        return buf
    }

    private fun safeSkip(stream: InputStream, n: Long) {
        var remaining = n
        val tmp = ByteArray(16 * 1024)
        while (remaining > 0) {
            val toRead = min(tmp.size.toLong(), remaining).toInt()
            val r = stream.read(tmp, 0, toRead)
            if (r == -1) {
                // мягко прекращаем skip
                throw EOFException("EOF while skipping $n bytes (remaining=$remaining)")
            }
            remaining -= r.toLong()
        }
    }
}
