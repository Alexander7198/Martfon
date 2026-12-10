package com.example.martfon.data.network.dto

import com.google.gson.annotations.SerializedName

data class ChatDto(
    @SerializedName("id")
    val id: String? = null,

    @SerializedName("name")
    val name: String?,

    @SerializedName("type")
    val type: String,

    @SerializedName("created_by")
    val createdBy: String? = null,

    @SerializedName("created_at")
    val createdAt: String? = null,

    @SerializedName("updated_at")
    val updatedAt: String? = null,

    @SerializedName("avatar_url")
    val avatarUrl: String? = null,

    @SerializedName("description")
    val description: String? = null,

    // Используется только при создании чата (POST /api/chats):
    // сервер добавляет этого пользователя вторым участником с ролью 'member'.
    @SerializedName("otherUserId")
    val otherUserId: String? = null,

    // Список собеседников при создании ГРУППОВОГО чата (POST /api/chats):
    // сервер добавит их как участников с ролью 'member', создателя — 'admin'.
    @SerializedName("participant_ids")
    val participantIds: List<String>? = null,

    // Флаг группового чата (новое поле БД; сервер также выводит его из type).
    @SerializedName("is_group")
    val isGroup: Boolean? = null,

    // ===== Поля, которые заполняет сервер в GET /api/chats =====
    /** firebase_uid собеседника (для личных чатов). */
    @SerializedName("other_user_id")
    val otherFirebaseUid: String? = null,

    /** Текст последнего сообщения чата. */
    @SerializedName("last_message")
    val lastMessage: String? = null,

    /** Время последнего сообщения чата (ISO-8601). */
    @SerializedName("last_message_at")
    val lastMessageAt: String? = null
)

/** Тело запроса POST /api/chats/direct. */
data class DirectChatRequest(
    @SerializedName("target_user_id")
    val targetUserId: String
)