package com.example.martfon.data.network.retrofit

import com.example.martfon.data.network.api.MessageApi
import com.example.martfon.data.network.ApiConfig
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object RetrofitInstance {
    // Адрес бэкенда задаётся в одном месте — com.example.martfon.data.network.ApiConfig.
    // (127.0.0.1 работает только в эмуляторе; для устройства — IP компьютера в LAN.)
    private val baseUrl = ApiConfig.BASE_URL

    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BODY
    }

    private val okHttpClient = OkHttpClient.Builder()
        .addInterceptor(loggingInterceptor)
        .addInterceptor { chain ->
            // Добавляем логирование запросов
            val request = chain.request()
            println("📤 Request: ${request.method} ${request.url}")
            chain.proceed(request)
        }
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    val messageApi: MessageApi by lazy {
        retrofit.create(MessageApi::class.java)
    }
}
