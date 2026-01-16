package com.example.antifake.analyzer

import android.util.Log
import com.example.antifake.model.C2PAResult

import java.io.InputStream

internal object Mp4BoxWalker {

    private const val TAG = "Mp4BoxWalker"

    fun walk(
        input: InputStream,
        remaining: Long,
        depth: Int,
        sources: MutableSet<C2PAResult.Source>
    ): Int {
        var bytesLeft = remaining
        var found = 0
        val header = ByteArray(8)
        val indent = "  ".repeat(depth)

        while (bytesLeft >= 8) {
            if (input.read(header) < 8) break

            val size32 = Mp4Utils.readUInt32(header, 0)
            val type = String(header, 4, 4)

            val boxSize = when (size32) {
                0L -> break
                1L -> Mp4Utils.readUInt64(input)
                else -> size32
            }

            Log.d(TAG, "$indent↳ $type ($boxSize)")

            val payloadSize = boxSize - 8
            if (payloadSize <= 0 || payloadSize > bytesLeft) break

            when (type) {
                "uuid" -> {
                    if (Mp4Analyzer.checkUuidBox(input, boxSize)) {
                        sources += C2PAResult.Source.UUID_BOX
                        found++
                    }
                }

                "meta", "udta", "moov", "trak", "mdia", "minf", "stbl" -> {
                    if (type == "meta") Mp4Utils.skip(input, 4)
                    found += walk(
                        input,
                        payloadSize,
                        depth + 1,
                        sources
                    )
                }

                else -> Mp4Utils.skip(input, payloadSize)
            }

            bytesLeft -= boxSize
        }

        return found
    }
}
