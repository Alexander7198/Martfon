package com.example.martfon.data.local

import android.content.Context
import com.example.martfon.data.repository.ChatCacheRepository

/**
 * Точка доступа к локальному кэшу для ViewModel'ей.
 *
 * Инициализируется в [com.example.martfon.MartfonApp.onCreate] (гарантированно
 * до создания любых ViewModel). ViewModel'и создаются через `viewModel()` без
 * Application в конструкторе, поэтому получают кэш через этот process-wide
 * синглтон.
 *
 * Дополнительно хранит `applicationContext`, поэтому [repository] умеет
 * лениво доинициализироваться, если по какой-то причине `init` ещё не успел
 * отработать (безопасный fallback). Если контекста нет вовсе (JVM-тесты) —
 * [repository] вернёт `null`, и ViewModel просто работает без кэша.
 */
object LocalCache {

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var cacheRepository: ChatCacheRepository? = null

    /** Инициализирует кэш (безопасно вызывать повторно). */
    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        if (cacheRepository == null) {
            synchronized(this) {
                if (cacheRepository == null) {
                    val db = MartfonDatabase.get(app)
                    cacheRepository = ChatCacheRepository(
                        chatDao = db.cachedChatDao(),
                        messageDao = db.cachedMessageDao()
                    )
                }
            }
        }
    }

    /**
     * Репозиторий кэша. Если он ещё не создан, но есть сохранённый
     * `applicationContext` — доинициализируется на месте (fallback).
     * `null` только если контекст вообще недоступен (JVM-тесты).
     */
    val repository: ChatCacheRepository?
        get() = cacheRepository ?: appContext?.let { ctx ->
            init(ctx)
            cacheRepository
        }

    /** `applicationContext` (или `null`, если `init` ещё не вызывался). */
    val context: Context?
        get() = appContext
}

