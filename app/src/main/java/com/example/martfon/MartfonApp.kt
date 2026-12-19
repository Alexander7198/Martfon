package com.example.martfon

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.example.martfon.data.local.LocalCache
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Application с собственным [ImageLoader] для Coil.
 *
 * Увеличенные таймауты (30 с) на connect/read/write нужны, чтобы докачка
 * изображений по нестабильной сети или крупных файлов не падала с
 * `SocketTimeoutException`.
 */
class MartfonApp : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        // Локальный офлайн-кэш чатов/сообщений (Room) доступен ещё до открытия
        // первого экрана — ViewModel'и читают его мгновенно.
        LocalCache.init(this)
    }

    override fun newImageLoader(): ImageLoader {
        val client = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

        return ImageLoader.Builder(this)
            .okHttpClient(client)
            .crossfade(true)
            .build()
    }
}
