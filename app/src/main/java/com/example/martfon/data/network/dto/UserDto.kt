package com.example.martfon.data.network.dto

import com.google.gson.annotations.SerializedName

data class UserDto(
    @SerializedName("id")
    val id: String? = null,

    @SerializedName("firebase_uid")
    val firebaseUid: String? = null,

    @SerializedName("phone_number")
    val phoneNumber: String? = null,

    @SerializedName("display_name")
    val displayName: String? = null,

    @SerializedName("avatar_url")
    val avatarUrl: String? = null,

    /** Текст «О себе» (bio) — личное описание пользователя (Этап 3). */
    @SerializedName("bio")
    val bio: String? = null,

    @SerializedName("status")
    val status: String? = null,

    @SerializedName("last_seen")
    val lastSeen: String? = null,

    /** Онлайн-признак от сервера (учитывает таймаут неактивности heartbeat). */
    @SerializedName("is_online")
    val isOnline: Boolean? = null,

    @SerializedName("created_at")
    val createdAt: String? = null,

    /**
     * Общие групповые чаты с этим пользователем. Заполняет только эндпоинт
     * публичного профиля `GET /api/users/<user_id>` (в списках — пусто).
     */
    @SerializedName("common_groups")
    val commonGroups: List<CommonGroupDto> = emptyList()
) {
    /** Онлайн: явный флаг сервера, иначе — по полю `status`. */
    val online: Boolean get() = isOnline ?: (status == "online")
}

/** Краткая карточка общего группового чата (вкладка «Общие группы» профиля). */
data class CommonGroupDto(
    @SerializedName("id")
    val id: String? = null,

    @SerializedName("title")
    val title: String? = null,

    @SerializedName("avatar_url")
    val avatarUrl: String? = null,

    @SerializedName("is_group")
    val isGroup: Boolean = false
) {
    /** Отображаемое название группы (или «Группа»). */
    val displayTitle: String get() = title?.takeIf { it.isNotBlank() } ?: "Группа"
}

// Дополнительный data class для ответа от сервера
data class StatusResponse(
    @SerializedName("success")
    val success: Boolean,

    @SerializedName("status")
    val status: String
)

// Для запроса обновления статуса
data class StatusRequest(
    @SerializedName("status")
    val status: String
)

/** Тело PATCH /api/users/me — смена имени и текста «О себе». */
data class ProfileUpdateRequest(
    @SerializedName("display_name")
    val displayName: String,

    @SerializedName("bio")
    val bio: String
)