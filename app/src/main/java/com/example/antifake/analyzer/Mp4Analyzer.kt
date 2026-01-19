package com.example.antifake.analyzer

import com.example.antifake.model.AnalysisReport
import com.example.antifake.model.C2PAResult
import com.example.antifake.model.WeakIndicator
import java.io.InputStream
import android.util.Log


/**
 * Анализатор MP4 на наличие C2PA и слабых индикаторов
 */
object Mp4Analyzer {

    private const val TAG = "Mp4Analyzer"
    fun analyze(input: InputStream): AnalysisReport {

        val weakIndicators = mutableListOf<WeakIndicator>()
        val c2paSources = mutableSetOf<C2PAResult.Source>()

        Mp4BoxWalker.walk(input) { path, type, _ ->

            when (type) {

                "beam" -> {
                    Log.d(TAG, "Weak indicator detected: BEAM box at $path")
                    weakIndicators += WeakIndicator.BeamBox
                }

                "meta" -> {
                    Log.d(TAG, "Weak indicator detected: META box at $path")
                    weakIndicators += WeakIndicator.MetaBox
                }

                "uuid" -> {
                    Log.d(TAG, "UUID box found at $path")
                    c2paSources += C2PAResult.Source.UUID_BOX
                    weakIndicators += WeakIndicator.UuidBox
                }
            }
        }


        val c2pa = if (c2paSources.isNotEmpty()) {
            C2PAResult.Found(
                sources = c2paSources,
                count = c2paSources.size
            )
        } else {
            C2PAResult.NotFound
        }

        return AnalysisReport(
            c2pa = c2pa,
            weakIndicators = weakIndicators
        )
    }
}
