package com.example.martfon.data.network

import com.example.martfon.BuildConfig

/**
 * Единая конфигурация адреса Python-бэкенда.
 *
 * Один источник истины для Retrofit/OkHttp-репозиториев и для компонента
 * аватарки: относительные пути `/api/...` (например, прокси аватарок
 * `/api/media/chat-avatars/...`) достраиваются до абсолютных этим хостом,
 * чтобы телефон скачивал картинки с нашего сервера.
 *
 * Сам адрес задаётся на этапе сборки через `BuildConfig.API_BASE_URL`
 * (см. `app/build.gradle.kts`, `buildTypes`):
 *   * **debug** — локальный адрес разработки `http://192.168.43.174:8080`;
 *   * **release** — прод `https://api.martfon.ru` (переопределяется параметром
 *     сборки `-PAPI_BASE_URL=...` без правки кода).
 */
object ApiConfig {
    /** Адрес бэкенда без завершающего слэша (для склейки относительных путей). */
    val BASE_HOST: String = BuildConfig.API_BASE_URL

    /** Тот же адрес со слэшем — для Retrofit. */
    val BASE_URL: String = BASE_HOST + "/"

    /**
     * Превращает относительный путь `/api/...` в абсолютный URL бэкенда.
     * Абсолютные (http/https) и пустые ссылки возвращаются без изменений.
     */
    fun resolveMedia(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return if (url.startsWith("/api/")) BASE_HOST + url else url
    }
}
