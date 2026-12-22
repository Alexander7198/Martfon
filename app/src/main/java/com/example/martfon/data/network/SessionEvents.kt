package com.example.martfon.data.network

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Глобальная шина событий сессии (Step 5.3, мультиаккаунт).
 *
 * Сетевой слой ([com.example.martfon.data.network.retrofit.RetrofitInstance])
 * через OkHttp-interceptor сообщает сюда о каждом ответе `401` на защищённый
 * запрос — вместе с токеном, которым запрос был сделан. `MainActivity` слушает
 * поток и, если `401` прилетел именно по токену **активного** аккаунта,
 * удаляет только этот невалидный аккаунт из [com.example.martfon.data.local.TokenStorage]:
 * при наличии других аккаунтов мгновенно переключается на следующий, иначе
 * открывает экран входа.
 */
object SessionEvents {

    private val _unauthorized = MutableSharedFlow<String>(extraBufferCapacity = 8)

    /** Поток токенов, по которым сервер вернул `401` (сессия отозвана/заблокирована). */
    val unauthorized: SharedFlow<String> = _unauthorized.asSharedFlow()

    /** Уведомляет о `401` для токена [token] (пустой токен игнорируется). */
    fun notifyUnauthorized(token: String?) {
        val clean = token?.trim().orEmpty()
        if (clean.isEmpty()) return
        // publish без блокировки: подписчик (MainActivity) уже активен.
        _unauthorized.tryEmit(clean)
    }
}
