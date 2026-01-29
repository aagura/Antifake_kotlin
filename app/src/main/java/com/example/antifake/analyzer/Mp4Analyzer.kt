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

        var moovOffset: Long? = null
        var mdatOffset: Long? = null

        val stsdAcc = StsdCodecScanner.Accumulator()

        val stream = context.contentResolver.openInputStream(uri)
            ?: return AnalysisReport(
                c2pa = C2PAResult.Error("Не удалось открыть файл"),
                weakIndicators = emptyList()
            )

        stream.use { input ->
            Mp4BoxWalker.walkWithOffsets(input) { path, type, payload, offset, _ ->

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

                    "moov" -> if (moovOffset == null) moovOffset = offset
                    "mdat" -> if (mdatOffset == null) mdatOffset = offset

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
                        // handler scanner уже "снижен по шуму" у тебя ранее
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

                    "keys", "ilst" -> {
                        ToolchainStringScanner.scan(
                            boxPath = path,
                            payload = payload,
                            weakIndicators = weakIndicators
                        )
                    }

                    "stsd" -> {
                        StsdCodecScanner.scan(
                            boxPath = path,
                            payload = payload,
                            acc = stsdAcc,
                            weakIndicators = weakIndicators
                        )
                    }
                }
            }
        }

        // moov placement (и индикатор MoovAfterMdat выставляется внутри сканера)
        MoovPlacementScanner.analyze(
            moovOffset = moovOffset,
            mdatOffset = mdatOffset,
            weakIndicators = weakIndicators
        )

        if (!udtaSeen) {
            Log.i(TAG, "udta absent")
            weakIndicators += WeakIndicator.UdtaAbsent
        }
        if (!metaSeen) {
            Log.i(TAG, "meta absent")
            weakIndicators += WeakIndicator.MetaAbsent
        }

        // Итог по кодекам (один лог на файл)
        Log.i(
            TAG,
            "codec summary: video=${stsdAcc.videoCodecs.sorted()} audio=${stsdAcc.audioCodecs.sorted()} other=${stsdAcc.otherCodecs.sorted()} " +
                    "avcProfiles=${stsdAcc.avcProfiles} audioParams=${stsdAcc.audioParams}"
        )

        if (stsdAcc.audioCodecs.isEmpty()) {
            weakIndicators += WeakIndicator.NoAudioTrack
            Log.w(TAG, "No audio codecs detected (NoAudioTrack)")
        }
        if (stsdAcc.videoCodecs.isEmpty()) {
            weakIndicators += WeakIndicator.NoVideoTrack
            Log.w(TAG, "No video codecs detected (NoVideoTrack)")
        }

        // Примечание: C2PA тут по-прежнему NotFound, так как мы пока не реализуем UUID/C2PA полноценный парсер.
        return AnalysisReport(
            c2pa = C2PAResult.NotFound,
            weakIndicators = weakIndicators.distinct()
        )
    }
}
