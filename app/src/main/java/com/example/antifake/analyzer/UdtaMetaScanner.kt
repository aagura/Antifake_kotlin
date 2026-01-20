package com.example.antifake.analyzer

import android.util.Log
import com.example.antifake.model.WeakIndicator
import java.nio.charset.Charset

object UdtaMetaScanner {

    private const val TAG = "UdtaMetaScanner"

    private val keywords = listOf(
        "ai", "generated", "generation", "model", "prompt",
        "runway", "luma", "pika", "stable", "diffusion",
        "openai", "midjourney"
    )

    fun scan(
        boxPath: String,
        payload: ByteArray?,
        weakIndicators: MutableList<WeakIndicator>
    ) {
        val data = payload ?: run {
            Log.i(TAG, "$boxPath scanned: empty payload")
            return
        }

        val text = extractPrintableAscii(data)
        if (text == null) {
            Log.i(TAG, "$boxPath scanned: no printable text")
            return
        }

        val lowered = text.lowercase()
        val hits = keywords.filter { lowered.contains(it) }

        if (hits.isNotEmpty()) {
            Log.i(TAG, "$boxPath scanned: AI keywords ${hits.joinToString()}")
            weakIndicators += WeakIndicator.MetaBox
        } else {
            Log.i(TAG, "$boxPath scanned: no AI keywords")
        }
    }

    private fun extractPrintableAscii(bytes: ByteArray): String? {
        val filtered = bytes.filter {
            it in 0x20..0x7E || it == 0x0A.toByte()
        }

        if (filtered.size < 8) return null

        return try {
            String(filtered.toByteArray(), Charset.forName("UTF-8"))
        } catch (_: Exception) {
            null
        }
    }
}
