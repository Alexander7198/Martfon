package com.example.martfon.data.network

import android.util.Base64
import org.json.JSONObject

/**
 * Разбор JWT-токена на клиенте (Step 5.2).
 *
 * Сервер выдаёт подписанный JWT (`HS256`) вида `header.payload.signature`, где в
 * payload лежит `sub` = `firebase_uid`. Клиенту достаточно прочитать `sub`, чтобы
 * знать **кто** текущий пользователь (для кэша Room, определения «своих»
 * сообщений и реакции). Подпись проверяет сервер — здесь она не нужна.
 */
object JwtUtils {

    /**
     * Возвращает `firebase_uid` (`sub`) из JWT-токена.
     *
     * Если переданный токен не является JWT (или в нём нет `sub`) — возвращает его
     * как есть: это сохраняет работоспособность со «старыми» токенами-идентификаторами
     * (`test_*` / `user_*` в тестовом режиме). `null` — если токен пуст.
     */
    fun uid(token: String?): String? {
        val raw = token?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val parts = raw.split('.')
        if (parts.size >= 2) {
            try {
                val payloadBytes = Base64.decode(
                    parts[1],
                    Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
                )
                val sub = JSONObject(String(payloadBytes, Charsets.UTF_8))
                    .optString("sub", "")
                if (sub.isNotBlank()) return sub
            } catch (_: Exception) {
                // Не JWT — обработаем как идентификатор ниже.
            }
        }
        return raw
    }

    /** Срок действия токена (`exp`, Unix-секунды) или `null`, если разобрать не удалось. */
    fun expiryEpochSeconds(token: String?): Long? {
        val raw = token?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val parts = raw.split('.')
        if (parts.size < 2) return null
        return try {
            val payloadBytes = Base64.decode(
                parts[1],
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
            )
            val exp = JSONObject(String(payloadBytes, Charsets.UTF_8)).optLong("exp", 0L)
            exp.takeIf { it > 0L }
        } catch (_: Exception) {
            null
        }
    }
}
