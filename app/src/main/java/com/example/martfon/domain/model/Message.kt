package com.example.martfon.domain.model

data class Message(
    val id: String,
    val text: String,
    val senderId: String,
    val timestamp: Long,
    val isSentByMe: Boolean,
    val isRead: Boolean = false,
    /** Системное сообщение группы (событие: создание/переименование/вход/выход). */
    val isSystem: Boolean = false,
    /** Имя отправителя (display_name) — для групповых чатов. */
    val senderName: String? = null,
    /** Аватар отправителя — для групповых чатов. */
    val senderAvatarUrl: String? = null
)