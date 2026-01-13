package com.example.antifake

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Результат анализа C2PA
 */
sealed class C2PAResult {

    data class Found(
        val sources: Set<Source>,
        val count: Int
    ) : C2PAResult()

    object NotFound : C2PAResult()

    data class Error(val message: String) : C2PAResult()

    enum class Source {
        UUID_BOX,
        META_BOX
    }
}

/**
 * Анализатор видео на наличие маркеров C2PA (без CBOR)
 */
object VideoAnalyzer {

    private const val TAG = "VideoAnalyzer"

    // UUID C2PA (официальный)
    private val C2PA_UUID = byteArrayOf(
        0x3D, 0xF0.toByte(), 0x0D, 0x10,
        0x9C.toByte(), 0xB0.toByte(), 0x4B, 0x5B,
        0x83.toByte(), 0xB2.toByte(), 0x63, 0x96.toByte(),
        0xC4.toByte(), 0x41, 0xF1.toByte(), 0x5B
    )

    /**
     * Точка входа анализа
     */
    suspend fun checkVideo(
        context: Context,
        uri: Uri
    ): C2PAResult = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openInputStream(uri)?.use {
                parseMp4(it)
            } ?: C2PAResult.Error("Не удалось открыть видео")
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка анализа", e)
            C2PAResult.Error(e.message ?: "Неизвестная ошибка")
        }
    }

    /**
     * Парсинг MP4 контейнера
     */
    private fun parseMp4(input: InputStream): C2PAResult {
        val sources = mutableSetOf<C2PAResult.Source>()
        var count = 0

        val header = ByteArray(8)

        while (true) {
            if (input.read(header) < 8) break

            val size32 = readUInt32(header, 0)
            val type = String(header, 4, 4)

            val boxSize = when (size32) {
                0L -> break               // до конца файла
                1L -> readUInt64(input)   // large size
                else -> size32
            }

            if (boxSize < 8) break

            when (type) {
                "uuid" -> {
                    if (checkUuidBox(input, boxSize)) {
                        sources += C2PAResult.Source.UUID_BOX
                        count++
                    }
                }

                "meta" -> {
                    if (scanMetaBox(input, boxSize)) {
                        sources += C2PAResult.Source.META_BOX
                        count++
                    }
                }

                else -> {
                    skip(input, boxSize - 8)
                }
            }
        }

        return if (count > 0) {
            C2PAResult.Found(
                sources = sources,
                count = count
            )
        } else {
            C2PAResult.NotFound
        }
    }

    /**
     * Проверка UUID box на совпадение с C2PA
     */
    private fun checkUuidBox(input: InputStream, boxSize: Long): Boolean {
        val uuid = ByteArray(16)
        if (input.read(uuid) < 16) return false

        skip(input, boxSize - 24)
        return uuid.contentEquals(C2PA_UUID)
    }

    /**
     * Поиск C2PA в meta box
     */
    private fun scanMetaBox(input: InputStream, boxSize: Long): Boolean {
        skip(input, 4) // version + flags
        val remaining = boxSize - 12
        if (remaining <= 0) return false

        val buffer = ByteArray(remaining.toInt())
        input.read(buffer)

        return String(buffer, Charsets.ISO_8859_1)
            .contains("c2pa", ignoreCase = true)
    }

    /**
     * Безопасный skip
     */
    private fun skip(input: InputStream, bytes: Long) {
        var left = bytes
        while (left > 0) {
            val skipped = input.skip(left)
            if (skipped <= 0) break
            left -= skipped
        }
    }

    private fun readUInt32(buf: ByteArray, offset: Int): Long =
        ByteBuffer.wrap(buf, offset, 4)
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
