package com.example.antifake

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

sealed class C2PAResult {
    object Found : C2PAResult()
    object NotFound : C2PAResult()
    data class Error(val message: String) : C2PAResult()
}


object VideoAnalyzer {

    private const val TAG = "VideoAnalyzer"

    // Официальный UUID C2PA box
    private val C2PA_UUID = byteArrayOf(
        0x3D, 0xF0.toByte(), 0x0D, 0x10,
        0x9C.toByte(), 0xB0.toByte(), 0x4B, 0x5B,
        0x83.toByte(), 0xB2.toByte(), 0x63, 0x96.toByte(),
        0xC4.toByte(), 0x41, 0xF1.toByte(), 0x5B
    )

    suspend fun checkVideo(context: Context, uri: Uri): C2PAResult {
        return withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openInputStream(uri)?.use {
                    parseMp4(it)
                } ?: C2PAResult.Error("Не удалось открыть видео")
            } catch (e: Exception) {
                Log.e(TAG, "Ошибка анализа", e)
                C2PAResult.Error(e.message ?: "Неизвестная ошибка")
            }
        }
    }

    private fun parseMp4(input: InputStream): C2PAResult {
        val header = ByteArray(8)

        while (true) {
            if (input.read(header) < 8) break

            val size32 = readUInt32(header, 0)
            val type = String(header, 4, 4)

            val boxSize = when (size32) {
                0L -> return C2PAResult.NotFound // до конца файла
                1L -> readUInt64(input)          // large size
                else -> size32
            }

            if (boxSize < 8) {
                return C2PAResult.Error("Некорректный размер box")
            }

            when (type) {
                "uuid" -> {
                    if (checkUuidBox(input, boxSize)) {
                        return C2PAResult.Found
                    }
                }

                "meta" -> {
                    if (scanMetaBox(input, boxSize)) {
                        return C2PAResult.Found
                    }
                }

                else -> {
                    skip(input, boxSize - 8)
                }
            }
        }
        return C2PAResult.NotFound
    }

    private fun checkUuidBox(input: InputStream, boxSize: Long): Boolean {
        val uuid = ByteArray(16)
        if (input.read(uuid) < 16) return false

        val remaining = boxSize - 8 - 16

        return if (uuid.contentEquals(C2PA_UUID)) {
            Log.d(TAG, "C2PA UUID найден")
            true
        } else {
            skip(input, remaining)
            false
        }
    }

    private fun scanMetaBox(input: InputStream, boxSize: Long): Boolean {
        // пропускаем version/flags
        skip(input, 4)

        val remaining = boxSize - 12
        val buffer = ByteArray(remaining.toInt())
        input.read(buffer)

        val text = String(buffer, Charsets.ISO_8859_1)
        return text.contains("c2pa", ignoreCase = true)
    }

    private fun skip(input: InputStream, bytes: Long) {
        var left = bytes
        while (left > 0) {
            val skipped = input.skip(left)
            if (skipped <= 0) break
            left -= skipped
        }
    }

    private fun readUInt32(buffer: ByteArray, offset: Int): Long =
        ByteBuffer.wrap(buffer, offset, 4)
            .order(ByteOrder.BIG_ENDIAN)
            .int.toLong() and 0xffffffffL

    private fun readUInt64(input: InputStream): Long {
        val buf = ByteArray(8)
        input.read(buf)
        return ByteBuffer.wrap(buf)
            .order(ByteOrder.BIG_ENDIAN)
            .long
    }
}
