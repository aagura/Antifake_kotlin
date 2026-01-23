package com.example.antifake.analyzer

import android.util.Log
import com.example.antifake.model.WeakIndicator

/**
 * Определяет порядок moov / mdat (fast-start vs non-fast-start).
 */
object MoovPlacementScanner {

    private const val TAG = "MoovPlacementScanner"

    data class Result(
        val moovOffset: Long?,
        val mdatOffset: Long?,
        val moovBeforeMdat: Boolean?
    )

    fun analyze(
        moovOffset: Long?,
        mdatOffset: Long?,
        weakIndicators: MutableList<WeakIndicator>
    ): Result {

        if (moovOffset == null) {
            Log.i(TAG, "moov not found")
            return Result(null, mdatOffset, null)
        }
        if (mdatOffset == null) {
            Log.i(TAG, "mdat not found")
            return Result(moovOffset, null, null)
        }

        val moovBefore = moovOffset < mdatOffset

        Log.i(
            TAG,
            "moov offset=$moovOffset, mdat offset=$mdatOffset, moovBeforeMdat=$moovBefore"
        )

        // Опционально: фиксируем только "не fast-start" как слабый индикатор.
        if (!moovBefore) {
            weakIndicators += WeakIndicator.MoovAfterMdat
        }

        return Result(moovOffset, mdatOffset, moovBefore)
    }
}
