package com.example.martfon.data.network.retrofit

import com.example.martfon.data.network.api.AuthApi
import com.example.martfon.data.network.api.MessageApi
import com.example.martfon.data.network.ApiConfig
import com.example.martfon.data.network.SessionEvents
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
        // 401 на защищённом запросе = отозванная/заблокированная сессия:
        // сообщаем наверх (MainActivity), чтобы удалить только этот аккаунт.
        .addInterceptor { chain ->
            val request = chain.request()
            val response = chain.proceed(request)
            val path = request.url.encodedPath
            // 401 на публичных auth-эндпоинтах — часть флоу входа (не отзыв сессии).
            if (response.code == 401 && !path.contains("/api/auth/")) {
                val header = request.header("Authorization")
                SessionEvents.notifyUnauthorized(header?.removePrefix("Bearer ")?.trim())
            }
            response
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

    /** Боевая авторизация (код по телефону/Email, 2FA, сессии) — Step 5.1/5.2. */
    val authApi: AuthApi by lazy {
        retrofit.create(AuthApi::class.java)
    }
}
