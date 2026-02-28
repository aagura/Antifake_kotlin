package com.example.antifake.network

import okhttp3.MultipartBody
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Query

interface AntifakeApi {
    @Multipart
    @POST("analyze")
    suspend fun analyzeVideo(
        @Part file: MultipartBody.Part,
        @Query("frames_count") framesCount: Int = 5
    ): AnalyzeResponse
}