package com.example.antifake.network

data class AnalyzeResponse(
    val status: String,          // "ok" | "error"
    val job_id: String? = null,
    val stored_as: String? = null,
    val elapsed_ms: Int? = null,
    val frames: FramesInfo? = null,
    val error: String? = null
)

data class FramesInfo(
    val duration_sec: Double? = null,
    val frames: List<FrameItem> = emptyList()
)

data class FrameItem(
    val index: Int? = null,
    val t_sec: Double? = null,
    val path: String? = null,
    val url: String? = null       // вида "/frames/<job_id>/frame_01.jpg"
)