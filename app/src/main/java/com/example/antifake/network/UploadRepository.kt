package com.example.antifake.network

import android.content.Context
import android.net.Uri
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okio.BufferedSink

class UploadRepository(
    private val api: AntifakeApi
) {

    suspend fun uploadForAnalysis(context: Context, uri: Uri, framesCount: Int = 5): AnalyzeResponse {
        val cr = context.contentResolver
        val mimeType = cr.getType(uri) ?: "video/*"

        val body = object : RequestBody() {
            override fun contentType() = mimeType.toMediaTypeOrNull()

            override fun writeTo(sink: BufferedSink) {
                cr.openInputStream(uri).use { input ->
                    requireNotNull(input) { "Cannot open input stream for uri: $uri" }
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        sink.write(buffer, 0, read)
                    }
                }
            }
        }

        val part = MultipartBody.Part.createFormData(
            name = "file",
            filename = "video_upload.mp4",
            body = body
        )

        return api.analyzeVideo(file = part, framesCount = framesCount)
    }
}