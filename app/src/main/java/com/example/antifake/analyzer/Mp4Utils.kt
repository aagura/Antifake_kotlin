package com.example.antifake.analyzer

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal object Mp4Utils {

    fun skip(input: InputStream, bytes: Long) {
        var left = bytes
        while (left > 0) {
            val skipped = input.skip(left)
            if (skipped <= 0) break
            left -= skipped
        }
    }

    fun readUInt32(buf: ByteArray, offset: Int): Long =
        ByteBuffer.wrap(buf, offset, 4)
            .order(ByteOrder.BIG_ENDIAN)
            .int.toLong() and 0xffffffffL

    fun readUInt64(input: InputStream): Long {
        val buf = ByteArray(8)
        input.read(buf)
        return ByteBuffer.wrap(buf)
            .order(ByteOrder.BIG_ENDIAN)
            .long
    }
}
