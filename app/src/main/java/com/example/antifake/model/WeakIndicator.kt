package com.example.antifake.model

/**
 * Слабые forensic-индикаторы происхождения видео
 * Не являются доказательством, только наблюдения
 */
enum class WeakIndicator(val description: String) {

    // ───── Структурные ─────
    BeamBox("Нестандартный BEAM box"),
    UuidBox("UUID box (возможный C2PA)"),

    // ───── Метаданные ─────
    MetaBox("AI-ключевые слова в meta/udta"),

    // ───── Отсутствие ожидаемых данных ─────
    UdtaAbsent("Отсутствует udta (нет пользовательских метаданных)"),
    MetaAbsent("Отсутствует meta (нет ISO metadata)"),
    FtypBrandAnomaly(
    "Нетипичные бренды ftyp (возможен ffmpeg / AI pipeline)"
    ),
    HandlerToolchainDetected("В handler name обнаружены признаки toolchain/редактора (ffmpeg/lavf/x264/...)"),
    ToolchainMarkersFound("Найдены строки toolchain/редакторов (ffmpeg/lavf/x264/...)"),
    MoovAfterMdat("moov расположен после mdat (non-fast-start)"),
    NoAudioTrack("В контейнере не обнаружен аудио-трек (по stsd)"),
    NoVideoTrack("В контейнере не обнаружен видео-трек (по stsd)"),
    UnusualCodec("Обнаружены нетипичные/неопознанные кодеки (по stsd)")



}
