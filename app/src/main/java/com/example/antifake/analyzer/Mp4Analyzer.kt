package com.example.antifake.analyzer

import android.util.Log
import com.example.antifake.model.AnalysisReport
import com.example.antifake.model.C2PAResult
import com.example.antifake.model.WeakIndicator
import java.io.InputStream

object Mp4Analyzer {

    private const val TAG = "Mp4Analyzer"

    fun analyze(input: InputStream): AnalysisReport {

        val weakIndicators = mutableListOf<WeakIndicator>()
        val c2paSources = mutableSetOf<C2PAResult.Source>()

        var udtaFound = false
        var metaFound = false

        Mp4BoxWalker.walk(input) { path, type, payload ->

            when (type) {

                "beam" -> {
                    Log.i(TAG, "beam present")
                    weakIndicators += WeakIndicator.BeamBox
                }

                "uuid" -> {
                    Log.i(TAG, "uuid present")
                    weakIndicators += WeakIndicator.UuidBox
                    c2paSources += C2PAResult.Source.UUID_BOX
                }

                "udta" -> {
                    udtaFound = true
                    Log.i(TAG, "udta present")

                    UdtaMetaScanner.scan(
                        boxPath = path,
                        payload = payload,
                        weakIndicators = weakIndicators
                    )
                }

                "meta" -> {
                    metaFound = true
                    Log.i(TAG, "meta present")

                    UdtaMetaScanner.scan(
                        boxPath = path,
                        payload = payload,
                        weakIndicators = weakIndicators
                    )
                }
            }
        }

        if (!udtaFound) {
            Log.i(TAG, "udta absent")
            weakIndicators += WeakIndicator.UdtaAbsent
        }

        if (!metaFound) {
            Log.i(TAG, "meta absent")
            weakIndicators += WeakIndicator.MetaAbsent
        }

        val c2paResult =
            if (c2paSources.isNotEmpty()) {
                C2PAResult.Found(
                    sources = c2paSources,
                    count = c2paSources.size
                )
            } else {
                C2PAResult.NotFound
            }

        return AnalysisReport(
            c2pa = c2paResult,
            weakIndicators = weakIndicators.distinct()
        )
    }
}
