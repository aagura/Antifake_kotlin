package com.example.antifake.analyzer

import android.content.Context
import android.net.Uri
import com.example.antifake.model.AnalysisReport
import com.example.antifake.model.C2PAResult
import java.io.InputStream

object VideoAnalyzer {

    /**
     * Точка входа для UI.
     * Открывает video URI и анализирует контейнер MP4.
     */
    suspend fun checkVideo(
        context: Context,
        uri: Uri
    ): C2PAResult {
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val report = analyzeMp4(input)
                report.c2pa
            } ?: C2PAResult.Error("Не удалось открыть файл")
        } catch (e: Exception) {
            C2PAResult.Error(e.message ?: "Неизвестная ошибка")
        }
    }

    /**
     * Расширенный анализ (если позже понадобится UI-отчёт)
     */
    suspend fun analyzeFull(
        context: Context,
        uri: Uri
    ): AnalysisReport {
        context.contentResolver.openInputStream(uri)?.use { input ->
            return analyzeMp4(input)
        }
        return AnalysisReport(
            c2pa = C2PAResult.Error("Не удалось открыть файл"),
            weakIndicators = emptyList()
        )
    }

    /**
     * Анализ MP4 потока
     */
    private fun analyzeMp4(input: InputStream): AnalysisReport {
        return Mp4Analyzer.analyze(input)
    }
}
