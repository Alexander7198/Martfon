package com.example.martfon.domain.model

/**
 * Элемент списка диалогов на главном экране.
 *
 * @param id идентификатор чата (используется для перехода в диалог)
 * @param title имя чата / собеседника
 * @param avatarUrl ссылка на аватар (если есть)
 * @param lastMessage превью последнего сообщения
 * @param timeMillis время последнего сообщения (миллисекунды)
 * @param unreadCount число непрочитанных сообщений (0 — бейдж не показывается)
 * @param isOnline собеседник в сети
 * @param isGroup групповой чат
 */
data class ChatPreview(
    val id: String,
    val title: String,
    val avatarUrl: String? = null,
    val lastMessage: String = "",
    val timeMillis: Long = System.currentTimeMillis(),
    val unreadCount: Int = 0,
    val isOnline: Boolean = false,
    val isGroup: Boolean = false,
    // firebase_uid собеседника (для личных чатов) — нужен экрану переписки.
    val otherUserId: String? = null
)
