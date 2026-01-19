package com.example.antifake.analyzer

import android.content.Context
import android.net.Uri
import com.example.antifake.model.AnalysisReport
import com.example.antifake.model.C2PAResult
import java.io.InputStream

object VideoAnalyzer {

    /**
     * Быстрая проверка — только C2PA (если понадобится)
     */
    suspend fun checkVideo(
        context: Context,
        uri: Uri
    ): C2PAResult {
        return analyzeFull(context, uri).c2pa
    }

    /**
     * Полный анализ: C2PA + слабые индикаторы
     */
    suspend fun analyzeFull(
        context: Context,
        uri: Uri
    ): AnalysisReport {
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                analyzeMp4(input)
            } ?: AnalysisReport(
                c2pa = C2PAResult.Error("Не удалось открыть файл"),
                weakIndicators = emptyList()
            )
        } catch (e: Exception) {
            AnalysisReport(
                c2pa = C2PAResult.Error(e.message ?: "Ошибка анализа"),
                weakIndicators = emptyList()
            )
        }
    }

    private fun analyzeMp4(input: InputStream): AnalysisReport {
        return Mp4Analyzer.analyze(input)
    }
}
