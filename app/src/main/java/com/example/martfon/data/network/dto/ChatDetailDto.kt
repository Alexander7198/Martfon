package com.example.martfon.data.network.dto

import com.google.gson.annotations.SerializedName

/** Участник чата с ролью (для экрана информации о чате). */
data class ParticipantDto(
    @SerializedName("user_firebase_uid")
    val firebaseUid: String? = null,

    @SerializedName("role")
    val role: String? = null,

    @SerializedName("display_name")
    val displayName: String? = null,

    @SerializedName("avatar_url")
    val avatarUrl: String? = null,

    @SerializedName("phone_number")
    val phoneNumber: String? = null,

    @SerializedName("status")
    val status: String? = null,

    /** Онлайн-признак участника от сервера (с учётом таймаута heartbeat). */
    @SerializedName("is_online")
    val isOnline: Boolean? = null,

    /** Время последнего визита (ISO-8601, UTC) — для «был(а) ...». */
    @SerializedName("last_seen")
    val lastSeen: String? = null
) {
    /** Участник является админом чата. */
    val isAdmin: Boolean get() = role == "admin"

    /** Отображаемое имя (или uid как запасной вариант). */
    val title: String get() = displayName ?: phoneNumber ?: firebaseUid ?: "?"
}

/** Полное представление чата (GET /api/chats/<id>): поля + участники + роль. */
data class ChatDetailDto(
    @SerializedName("id")
    val id: String? = null,

    @SerializedName("type")
    val type: String? = null,

    @SerializedName("name")
    val name: String? = null,

    @SerializedName("title")
    val title: String? = null,

    @SerializedName("avatar_url")
    val avatarUrl: String? = null,

    @SerializedName("is_group")
    val isGroup: Boolean = false,

    @SerializedName("created_by")
    val createdBy: String? = null,

    @SerializedName("my_role")
    val myRole: String? = null,

    @SerializedName("participants")
    val participants: List<ParticipantDto> = emptyList()
) {
    /** Роль текущего пользователя в чате. */
    val isAdmin: Boolean get() = myRole == "admin"

    /** Название чата (title или name). */
    val displayTitle: String get() = title ?: name ?: "Чат"

    /** Групповой это чат (флаг is_group или type == "group"). */
    val looksLikeGroup: Boolean get() = isGroup || type == "group"
}

/** Тело PATCH /api/chats/<id> — смена названия. */
data class UpdateChatRequest(
    @SerializedName("title")
    val title: String
)

/** Тело POST /api/chats/<id>/participants — добавление участника. */
data class AddParticipantRequest(
    @SerializedName("user_id")
    val userId: String
)

/** Ответ POST /api/chats/<id>/avatar. */
data class AvatarResponse(
    @SerializedName("success")
    val success: Boolean = false,

    @SerializedName("avatar_url")
    val avatarUrl: String? = null
)
