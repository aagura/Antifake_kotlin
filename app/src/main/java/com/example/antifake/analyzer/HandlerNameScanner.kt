package com.example.antifake.analyzer

import android.util.Log
import com.example.antifake.model.WeakIndicator
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset

object HandlerNameScanner {

    private const val TAG = "HandlerNameScanner"

    // Сильные маркеры toolchain/редакторов: если встретились — это реально сигнал
    private val toolchainSubstrings = listOf(
        "ffmpeg", "lavf", "libav", "x264", "x265",
        "handbrake", "vlc",
        "capcut", "inshot", "kinemaster", "alight", "youcut", "vn"
    )

    fun scan(
        boxPath: String,
        payload: ByteArray?,
        weakIndicators: MutableList<WeakIndicator>
    ) {
        val data = payload ?: run {
            Log.i(TAG, "$boxPath hdlr: empty payload")
            return
        }

        // FullBox(4) + pre_defined(4) + handler_type(4) + reserved(12) = 24
        if (data.size < 24) {
            Log.w(TAG, "$boxPath hdlr: payload too small (${data.size})")
            return
        }

        val buf = ByteBuffer.wrap(data).order(ByteOrder.BIG_ENDIAN)

        buf.int // version+flags
        buf.int // pre_defined

        val handlerType = readFourCC(buf)

        // reserved[3]
        buf.int; buf.int; buf.int

        val nameBytes = ByteArray(buf.remaining())
        buf.get(nameBytes)

        val name = decodeCName(nameBytes).trim()

        // Оставляем наблюдение (без “нетипичный”)
        Log.i(TAG, "$boxPath hdlr: type=$handlerType name='${name.ifEmpty { "<empty>" }}'")

        if (name.isEmpty()) return

        val lowered = name.lowercase()

        val hit = toolchainSubstrings.firstOrNull { lowered.contains(it) }
        if (hit != null) {
            Log.w(TAG, "Toolchain marker '$hit' найден в handler name: '$name' ($boxPath)")
            weakIndicators += WeakIndicator.HandlerToolchainDetected
        }
    }

    private fun readFourCC(buf: ByteBuffer): String {
        val b = ByteArray(4)
        buf.get(b)
        return String(b, Charset.forName("US-ASCII"))
    }

    private fun decodeCName(bytes: ByteArray): String {
        val cut = bytes.indexOf(0)
        val slice = if (cut >= 0) bytes.copyOfRange(0, cut) else bytes
        return try {
            String(slice, Charsets.UTF_8)
        } catch (_: Exception) {
            String(slice, Charsets.ISO_8859_1)
        }
    }
}
