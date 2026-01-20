package com.example.antifake.analyzer

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.antifake.model.AnalysisReport
import com.example.antifake.model.C2PAResult
import com.example.antifake.model.WeakIndicator

object Mp4Analyzer {

    private const val TAG = "Mp4Analyzer"

    fun analyze(context: Context, uri: Uri): AnalysisReport {

        val weakIndicators = mutableListOf<WeakIndicator>()

        var udtaSeen = false
        var metaSeen = false

        val stream = context.contentResolver.openInputStream(uri)
            ?: return AnalysisReport(
                c2pa = C2PAResult.Error("Не удалось открыть файл"),
                weakIndicators = emptyList()
            )

        stream.use { input ->
            // ВАЖНО: порядок аргументов Mp4BoxWalker: (path, type, payload)
            Mp4BoxWalker.walk(input) { path, type, payload ->

                when (type) {

                    "ftyp" -> {
                        Log.i(TAG, "ftyp present")
                        payload?.let { data ->
                            FtypBrandScanner.scan(
                                payload = data,
                                weakIndicators = weakIndicators
                            )
                        }
                    }

                    "beam" -> {
                        Log.i(TAG, "beam present")
                        weakIndicators += WeakIndicator.BeamBox
                    }

                    "udta" -> {
                        udtaSeen = true
                        Log.i(TAG, "udta present")

                        UdtaMetaScanner.scan(
                            boxPath = path,
                            payload = payload,
                            weakIndicators = weakIndicators
                        )

                        ToolchainStringScanner.scan(
                            boxPath = path,
                            payload = payload,
                            weakIndicators = weakIndicators
                        )
                    }

                    "meta" -> {
                        metaSeen = true
                        Log.i(TAG, "meta present")

                        UdtaMetaScanner.scan(
                            boxPath = path,
                            payload = payload,
                            weakIndicators = weakIndicators
                        )

                        ToolchainStringScanner.scan(
                            boxPath = path,
                            payload = payload,
                            weakIndicators = weakIndicators
                        )
                    }

                    "hdlr" -> {
                        HandlerNameScanner.scan(
                            boxPath = path,
                            payload = payload,
                            weakIndicators = weakIndicators
                        )

                        ToolchainStringScanner.scan(
                            boxPath = path,
                            payload = payload,
                            weakIndicators = weakIndicators
                        )
                    }

                    // Часто встречается у Apple/QuickTime metadata (внутри meta)
                    "keys", "ilst" -> {
                        ToolchainStringScanner.scan(
                            boxPath = path,
                            payload = payload,
                            weakIndicators = weakIndicators
                        )
                    }
                }
            }
        }

        if (!udtaSeen) {
            Log.i(TAG, "udta absent")
            weakIndicators += WeakIndicator.UdtaAbsent
        }

        if (!metaSeen) {
            Log.i(TAG, "meta absent")
            weakIndicators += WeakIndicator.MetaAbsent
        }

        return AnalysisReport(
            c2pa = C2PAResult.NotFound,
            weakIndicators = weakIndicators.distinct()
        )
    }
}
