package com.example.martfon.data.network

/**
 * Единая конфигурация адреса Python-бэкенда.
 *
 * Один источник истины для Retrofit/OkHttp-репозиториев и для компонента
 * аватарки: относительные пути `/api/...` (например, прокси аватарок
 * `/api/media/chat-avatars/...`) достраиваются до абсолютных этим хостом,
 * чтобы телефон скачивал картинки с нашего сервера по локальной сети.
 */
object ApiConfig {
    /** Адрес бэкенда без завершающего слэша (для склейки относительных путей). */
    const val BASE_HOST = "http://192.168.43.174:8080"

    /** Тот же адрес со слэшем — для Retrofit. */
    const val BASE_URL = BASE_HOST + "/"

    /**
     * Превращает относительный путь `/api/...` в абсолютный URL бэкенда.
     * Абсолютные (http/https) и пустые ссылки возвращаются без изменений.
     */
    fun resolveMedia(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return if (url.startsWith("/api/")) BASE_HOST + url else url
    }
}
