package com.example.antifake.analyzer

import com.example.antifake.model.C2PAResult
import java.io.InputStream

internal object Mp4Analyzer {

    private val C2PA_UUID = byteArrayOf(
        0x3D, 0xF0.toByte(), 0x0D, 0x10,
        0x9C.toByte(), 0xB0.toByte(), 0x4B, 0x5B,
        0x83.toByte(), 0xB2.toByte(), 0x63, 0x96.toByte(),
        0xC4.toByte(), 0x41, 0xF1.toByte(), 0x5B
    )

    fun analyze(input: InputStream): C2PAResult {
        val sources = mutableSetOf<C2PAResult.Source>()
        val found = Mp4BoxWalker.walk(
            input = input,
            remaining = Long.MAX_VALUE,
            depth = 0,
            sources = sources
        )

        return if (found > 0) {
            C2PAResult.Found(
                sources = sources,
                count = found
            )
        } else {
            C2PAResult.NotFound
        }
    }

    internal fun checkUuidBox(input: InputStream, boxSize: Long): Boolean {
        val uuid = ByteArray(16)
        if (input.read(uuid) < 16) return false

        Mp4Utils.skip(input, boxSize - 24)
        return uuid.contentEquals(C2PA_UUID)
    }
}
