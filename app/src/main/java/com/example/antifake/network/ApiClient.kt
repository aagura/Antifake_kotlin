package com.example.antifake.network

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

object ApiClient {

    private const val SERVER_HOST = "192.168.1.234"
    private const val SERVER_PORT = 8000
    private const val BASE_URL = "http://$SERVER_HOST:$SERVER_PORT/"

    private val moshi: Moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory()) // <-- КЛЮЧЕВОЕ
        .build()

    private val okHttp: OkHttpClient = OkHttpClient.Builder()
        .build()

    private val retrofit: Retrofit = Retrofit.Builder()
        .baseUrl(BASE_URL)
        .client(okHttp)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()

    val api: AntifakeApi = retrofit.create(AntifakeApi::class.java)

    fun baseUrl(): String = BASE_URL.trimEnd('/')
}