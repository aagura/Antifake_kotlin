package com.example.antifake.analyzer

import android.util.Log
import com.example.antifake.model.WeakIndicator
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import kotlin.math.min

/**
 * stsd (Sample Description) scanner:
 * - Собирает fourcc кодеков (avc1/mp4a/...)
 * - Для avc1/avc3: извлекает AVCProfile/Level из avcC
 * - Для mp4a: best-effort читает channelCount/sampleRate из AudioSampleEntry
 *
 * Цель: дать fingerprint, который менее "смываем" чем udta/meta.
 */
object StsdCodecScanner {

    private const val TAG = "StsdCodecScanner"

    private val knownVideo = setOf("avc1", "avc3", "hvc1", "hev1", "vp09", "av01", "mp4v")
    private val knownAudio = setOf("mp4a", "ac-3", "ec-3", "alac", "opus")

    data class AvcProfileInfo(
        val profile: Int,
        val compat: Int,
        val level: Int
    ) {
        override fun toString(): String {
            return "avcC(profile=$profile compat=$compat level=$level)"
        }
    }

    data class AudioParams(
        val channels: Int,
        val sampleRate: Int
    ) {
        override fun toString(): String {
            return "audio(ch=$channels sr=$sampleRate)"
        }
    }

    data class Accumulator(
        val videoCodecs: MutableSet<String> = mutableSetOf(),
        val audioCodecs: MutableSet<String> = mutableSetOf(),
        val otherCodecs: MutableSet<String> = mutableSetOf(),

        // Deep fingerprints
        val avcProfiles: MutableList<AvcProfileInfo> = mutableListOf(),
        val audioParams: MutableList<AudioParams> = mutableListOf()
    )

    fun scan(
        boxPath: String,
        payload: ByteArray?,
        acc: Accumulator,
        weakIndicators: MutableList<WeakIndicator>
    ) {
        val data = payload ?: return
        if (data.size < 12) return

        // stsd FullBox: version+flags (4), entry_count (4), entries...
        val bb = ByteBuffer.wrap(data).order(ByteOrder.BIG_ENDIAN)

        // version+flags
        bb.int

        val entryCount = bb.int
        if (entryCount <= 0) return

        var parsedEntries = 0
        val localEntries = mutableListOf<String>()

        while (parsedEntries < entryCount && bb.remaining() >= 8) {
            val entryStart = bb.position()

            val entrySize = bb.int
            if (entrySize < 8) {
                Log.w(TAG, "$boxPath: invalid entrySize=$entrySize")
                return
            }
            if (entryStart + entrySize > data.size) {
                Log.w(
                    TAG,
                    "$boxPath: entry overruns payload (entrySize=$entrySize, remaining=${bb.remaining() + 4})"
                )
                return
            }

            val format = readFourCC(bb)
            localEntries += format
            classifyCodec(format, acc)

            // Пробуем вытащить deep info из sample entry body
            val entryBodySize = entrySize - 8
            val entryBody = sliceBytes(data, entryStart + 8, entryBodySize)

            when (format) {
                "avc1", "avc3" -> {
                    // Внутри avc1/avc3 сначала идет VisualSampleEntry header (~78 bytes),
                    // а уже затем вложенные boxes (avcC, pasp, btrt...).
                    // Если искать с 0 — почти всегда не найдём avcC.
                    val avcC = findChildBox(entryBody, "avcC", startOffset = 78)
                        ?: findChildBox(entryBody, "avcC", startOffset = 0) // fallback на случай нестандартного layout

                    if (avcC != null) {
                        val info = parseAvcC(avcC)
                        if (info != null) {
                            acc.avcProfiles += info
                            Log.i(TAG, "$boxPath: $format $info")
                        }
                    } else {
                        // Не делаем W (шум), но можно включить если нужно дебажить:
                        // Log.d(TAG, "$boxPath: $format avcC not found (entryBody=${entryBody.size})")
                    }
                }

                "mp4a" -> {
                    // AudioSampleEntry содержит channelCount/sampleRate (fixed 16.16)
                    val ap = parseAudioSampleEntryParams(entryBody)
                    if (ap != null) {
                        acc.audioParams += ap
                        Log.i(TAG, "$boxPath: mp4a $ap")
                    }
                }
            }

            parsedEntries++

            // Переходим к следующей записи
            bb.position(entryStart + entrySize)
        }

        // Лог по текущему stsd (чтобы видеть, что именно было в нём)
        Log.i(
            TAG,
            "$boxPath: stsd entries=$entryCount parsed=$parsedEntries formats=$localEntries"
        )

        // Индикатор "нестандартный кодек"
        if (acc.otherCodecs.isNotEmpty()) {
            weakIndicators += WeakIndicator.UnusualCodec
        }
    }

    private fun classifyCodec(codec: String, acc: Accumulator) {
        when {
            codec in knownVideo -> acc.videoCodecs += codec
            codec in knownAudio -> acc.audioCodecs += codec
            isPlausibleFourCC(codec) -> acc.otherCodecs += codec
        }
    }

    private fun isPlausibleFourCC(s: String): Boolean {
        if (s.length != 4) return false
        return s.all { it.code in 0x20..0x7E }
    }

    private fun readFourCC(bb: ByteBuffer): String {
        val b = ByteArray(4)
        bb.get(b)
        return String(b, Charset.forName("US-ASCII"))
    }

    private fun sliceBytes(src: ByteArray, offset: Int, len: Int): ByteArray {
        val safeLen = min(len, maxOf(0, src.size - offset))
        if (safeLen <= 0) return ByteArray(0)
        return src.copyOfRange(offset, offset + safeLen)
    }

    /**
     * Поиск вложенного бокса (size+type+payload) внутри sample-entry body.
     * Это best-effort walker для вложенных ISO boxes.
     *
     * startOffset позволяет начинать поиск "после заголовка структуры" (например, avc1/mp4a headers).
     */
    private fun findChildBox(entryBody: ByteArray, wantedType: String, startOffset: Int = 0): ByteArray? {
        var pos = startOffset.coerceIn(0, entryBody.size)

        while (pos + 8 <= entryBody.size) {
            val size = readU32(entryBody, pos).toInt()
            val type = readFourCC(entryBody, pos + 4)

            // Если это не похоже на валидный box, сдвигаемся на 1 байт и пробуем снова.
            // Это резко снижает "ложные стопы" на мусоре/структурах до списка child boxes.
            if (size < 8 || pos + size > entryBody.size) {
                pos += 1
                continue
            }

            if (type == wantedType) {
                // payload только (без 8 байт заголовка)
                return entryBody.copyOfRange(pos + 8, pos + size)
            }
            pos += size
        }
        return null
    }

    private fun readU32(b: ByteArray, off: Int): Long {
        return ((b[off].toLong() and 0xFF) shl 24) or
                ((b[off + 1].toLong() and 0xFF) shl 16) or
                ((b[off + 2].toLong() and 0xFF) shl 8) or
                (b[off + 3].toLong() and 0xFF)
    }

    private fun readFourCC(b: ByteArray, off: Int): String {
        if (off + 4 > b.size) return "????"
        return String(b.copyOfRange(off, off + 4), Charset.forName("US-ASCII"))
    }

    /**
     * avcC payload:
     * [0] configurationVersion
     * [1] AVCProfileIndication
     * [2] profile_compatibility
     * [3] AVCLevelIndication
     */
    private fun parseAvcC(avcCPayload: ByteArray): AvcProfileInfo? {
        if (avcCPayload.size < 4) return null
        val profile = avcCPayload[1].toInt() and 0xFF
        val compat = avcCPayload[2].toInt() and 0xFF
        val level = avcCPayload[3].toInt() and 0xFF
        return AvcProfileInfo(profile, compat, level)
    }

    /**
     * AudioSampleEntry (mp4a) layout (ISO/IEC 14496-12):
     * - 6 bytes reserved + 2 bytes data_reference_index
     * - 8 bytes reserved
     * - 2 bytes channelcount
     * - 2 bytes samplesize
     * - 2 bytes pre_defined
     * - 2 bytes reserved
     * - 4 bytes samplerate (16.16 fixed)
     *
     * Мы читаем только channelCount и sampleRate.
     */
    private fun parseAudioSampleEntryParams(entryBody: ByteArray): AudioParams? {
        // Минимально нужно добраться до samplerate: offset ~ 6+2+8+2+2+2+2+4 = 30 байт
        if (entryBody.size < 28) return null

        val channelCountOff = 16
        val sampleRateOff = 24

        if (sampleRateOff + 4 > entryBody.size) return null

        val channels = readU16(entryBody, channelCountOff)
        val srFixed = readU32(entryBody, sampleRateOff).toInt()
        val sampleRate = srFixed ushr 16 // 16.16 fixed -> integer part

        if (channels <= 0 || channels > 16) return null
        if (sampleRate <= 0 || sampleRate > 384000) return null

        return AudioParams(channels, sampleRate)
    }

    private fun readU16(b: ByteArray, off: Int): Int {
        if (off + 2 > b.size) return 0
        return ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)
    }
}
