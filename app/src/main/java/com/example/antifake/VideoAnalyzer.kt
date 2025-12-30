package com.example.antifake

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

object VideoAnalyzer {

    // Основной UUID C2PA box (пример из спецификации)
    private val C2PA_UUID = byteArrayOf(
        0x3D, 0xF0.toByte(), 0x0D, 0x10, 0x9C.toByte(), 0xB0.toByte(), 0x4B, 0x5B,
        0x83.toByte(), 0xB2.toByte(), 0x63, 0x96.toByte(), 0xC4.toByte(), 0x41, 0xF1.toByte(), 0x5B
    )

    /**
     * Проверяет видео на наличие C2PA манифеста.
     */
    suspend fun checkVideoForMarkers(context: Context, videoUri: Uri): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openInputStream(videoUri)?.use { input ->
                    parseC2PABoxes(input)
                } ?: false
            } catch (e: Exception) {
                Log.e("VideoAnalyzer", "Ошибка при анализе видео", e)
                false
            }
        }
    }

    /**
     * Парсит MP4 контейнер и ищет UUID box с C2PA
     */
    private fun parseC2PABoxes(input: InputStream): Boolean {
        val headerBuffer = ByteArray(8)
        while (true) {
            val readHeader = input.read(headerBuffer)
            if (readHeader < 8) break

            val size = ByteBuffer.wrap(headerBuffer, 0, 4).order(ByteOrder.BIG_ENDIAN).int
            val type = String(headerBuffer, 4, 4)

            if (size < 8) break

            if (type == "uuid") {
                val uuidBytes = ByteArray(16)
                val readUUID = input.read(uuidBytes)
                if (readUUID < 16) break

                if (uuidBytes.contentEquals(C2PA_UUID)) {
                    // нашли C2PA box, читаем CBOR-манифест (не распарсиваем для простоты)
                    val remaining = size - 8 - 16
                    if (remaining > 0) {
                        val manifest = ByteArray(remaining)
                        input.read(manifest)
                        // здесь можно распарсить CBOR, например с помощью com.upokecenter.cbor
                        return true
                    }
                } else {
                    input.skip((size - 8 - 16).toLong())
                }
            } else {
                input.skip((size - 8).toLong())
            }
        }
        return false
    }
}
