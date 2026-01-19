package com.example.antifake.model

/**
 * Полный отчёт анализа
 */
data class AnalysisReport(
    val c2pa: C2PAResult,
    val weakIndicators: List<WeakIndicator>
)
