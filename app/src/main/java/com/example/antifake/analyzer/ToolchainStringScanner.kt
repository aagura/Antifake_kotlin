package com.example.antifake.analyzer

import android.util.Log
import com.example.antifake.model.WeakIndicator
import java.nio.charset.Charset

/**
 * Поиск строк toolchain/редакторов в payload метаданных MP4 (forensic).
 * Важно: НЕ сканируем mdat (слишком большой и шумный).
 */
object ToolchainStringScanner {

    private const val TAG = "ToolchainStringScanner"

    // Сигнатуры, которые реально полезны как "следы сборки/транскода/редактора"
    private val markers = listOf(
        "ffmpeg", "lavf", "libav", "avformat",
        "x264", "x265", "libx264", "libx265",
        "handbrake", "vlc",
        "mediacodec", "android",
        "quicktime", "apple",
        "capcut", "inshot", "kinemaster", "alight", "youcut", "vn"
    )

    // Чтобы не логировать одно и то же 10 раз на одном файле
    private const val MAX_HITS_TO_LOG = 5

    /**
     * Сканирование payload на маркеры. Логирует ОДИН раз на boxPath, если что-то нашлось.
     */
    fun scan(
        boxPath: String,
        payload: ByteArray?,
        weakIndicators: MutableList<WeakIndicator>
    ) {
        val data = payload ?: return
        if (data.isEmpty()) return

        // Делаем "печатаемый" текст (ASCII-подмножество), как в UdtaMetaScanner,
        // но чуть более permissive: оставляем 0x09 \t и 0x0D \r тоже.
        val filtered = data.filter { b ->
            val v = b.toInt() and 0xFF
            v in 0x20..0x7E || v == 0x0A || v == 0x0D || v == 0x09
        }
        if (filtered.size < 12) return

        val text = try {
            String(filtered.toByteArray(), Charset.forName("UTF-8"))
        } catch (_: Exception) {
            return
        }

        val lowered = text.lowercase()

        val hits = markers.asSequence()
            .filter { lowered.contains(it) }
            .distinct()
            .take(MAX_HITS_TO_LOG)
            .toList()

        if (hits.isEmpty()) return

        Log.w(TAG, "$boxPath: toolchain markers found: ${hits.joinToString()}")

        // Сильный индикатор: найден явный маркер toolchain
        weakIndicators += WeakIndicator.ToolchainMarkersFound
    }
}
