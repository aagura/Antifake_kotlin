package com.example.antifake.analyzer

import android.util.Log
import com.example.antifake.model.WeakIndicator
import java.nio.charset.Charset

/**
 * Поиск строк происхождения/пайплайна в payload метаданных MP4 (forensic).
 *
 * Разделение:
 * - ENV (платформа/среда): android/apple/quicktime — логируем как INFO и НЕ ставим индикатор
 * - TOOLCHAIN (инструменты/редакторы/кодировщики): ffmpeg/lavf/x264/... — логируем как WARN и ставим индикатор
 *
 * Важно: НЕ сканируем mdat (слишком большой и шумный).
 */
object ToolchainStringScanner {

    private const val TAG = "ToolchainStringScanner"

    // Платформа/среда — полезно знать, но не "подозрительно"
    private val envMarkers = listOf(
        "android",
        "apple",
        "quicktime"
    )

    // Инструменты/редакторы/кодировщики — это уже сильный forensic-сигнал
    private val toolchainMarkers = listOf(
        "ffmpeg", "lavf", "libav", "avformat",
        "x264", "x265", "libx264", "libx265",
        "handbrake", "vlc",
        "mediacodec",
        "capcut", "inshot", "kinemaster", "alight", "youcut", "vn"
    )

    // Чтобы не логировать слишком много маркеров за раз
    private const val MAX_HITS_TO_LOG = 6

    fun scan(
        boxPath: String,
        payload: ByteArray?,
        weakIndicators: MutableList<WeakIndicator>
    ) {
        val data = payload ?: return
        if (data.isEmpty()) return

        val text = extractPrintableText(data) ?: return
        val lowered = text.lowercase()

        val envHits = envMarkers.asSequence()
            .filter { lowered.contains(it) }
            .distinct()
            .take(MAX_HITS_TO_LOG)
            .toList()

        val toolHits = toolchainMarkers.asSequence()
            .filter { lowered.contains(it) }
            .distinct()
            .take(MAX_HITS_TO_LOG)
            .toList()

        if (envHits.isNotEmpty()) {
            Log.i(TAG, "$boxPath: env markers: ${envHits.joinToString()}")
        }

        if (toolHits.isNotEmpty()) {
            Log.w(TAG, "$boxPath: toolchain markers: ${toolHits.joinToString()}")
            weakIndicators += WeakIndicator.ToolchainMarkersFound
        }
    }

    /**
     * Извлекаем "читаемый" текст из бинарного payload.
     * Держим умеренно строгий фильтр, чтобы не ловить мусор.
     */
    private fun extractPrintableText(bytes: ByteArray): String? {
        val filtered = bytes.filter { b ->
            val v = b.toInt() and 0xFF
            v in 0x20..0x7E || v == 0x0A || v == 0x0D || v == 0x09
        }

        if (filtered.size < 12) return null

        return try {
            String(filtered.toByteArray(), Charset.forName("UTF-8"))
        } catch (_: Exception) {
            null
        }
    }
}
