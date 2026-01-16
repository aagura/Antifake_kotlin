package com.example.antifake.analyzer

import android.content.Context
import android.net.Uri
import com.example.antifake.model.C2PAResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object VideoAnalyzer {

    suspend fun checkVideo(
        context: Context,
        uri: Uri
    ): C2PAResult = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.use {
            Mp4Analyzer.analyze(it)
        } ?: C2PAResult.Error("Не удалось открыть видео")
    }
}
