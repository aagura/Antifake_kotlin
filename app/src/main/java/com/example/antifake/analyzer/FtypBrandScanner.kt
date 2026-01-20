package com.example.antifake.analyzer

import android.util.Log
import com.example.antifake.model.WeakIndicator
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset

/**
 * Анализ ftyp: major_brand + compatible_brands
 */
object FtypBrandScanner {

    private const val TAG = "FtypBrandScanner"

    /**
     * Типичные бренды для камер и consumer-видео
     */
    private val commonBrands = setOf(
        "isom",
        "iso2",
        "mp41",
        "mp42",
        "avc1",
        "qt  "
    )

    /**
     * Бренды, часто встречающиеся у ffmpeg / генераторов
     */
    private val suspiciousBrands = setOf(
        "isom",
        "iso6",
        "dash",
        "cmfc"
    )

    fun scan(
        payload: ByteArray,
        weakIndicators: MutableList<WeakIndicator>
    ) {
        if (payload.size < 8) {
            Log.w(TAG, "ftyp payload too small")
            return
        }

        val buffer = ByteBuffer.wrap(payload).order(ByteOrder.BIG_ENDIAN)

        val majorBrand = readFourCC(buffer)
        buffer.int // minor_version

        val compatibleBrands = mutableListOf<String>()
        while (buffer.remaining() >= 4) {
            compatibleBrands += readFourCC(buffer)
        }

        Log.i(
            TAG,
            "ftyp major_brand=$majorBrand compatible=$compatibleBrands"
        )

        val hasCommon = compatibleBrands.any { it in commonBrands }
        val hasSuspiciousOnly =
            compatibleBrands.isNotEmpty() &&
                    compatibleBrands.all { it !in commonBrands }

        if (!hasCommon || hasSuspiciousOnly) {
            Log.w(
                TAG,
                "Non-typical ftyp brands detected"
            )
            weakIndicators += WeakIndicator.FtypBrandAnomaly
        }
    }

    private fun readFourCC(buffer: ByteBuffer): String {
        val bytes = ByteArray(4)
        buffer.get(bytes)
        return String(bytes, Charset.forName("US-ASCII"))
    }
}
