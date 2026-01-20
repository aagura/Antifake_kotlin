package com.example.antifake.analyzer

import android.content.Context
import android.net.Uri
import com.example.antifake.model.AnalysisReport
import com.example.antifake.model.C2PAResult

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
            // Mp4Analyzer сам открывает поток по Uri
            Mp4Analyzer.analyze(context, uri)
        } catch (e: Exception) {
            AnalysisReport(
                c2pa = C2PAResult.Error(e.message ?: "Ошибка анализа"),
                weakIndicators = emptyList()
            )
        }
    }
}
