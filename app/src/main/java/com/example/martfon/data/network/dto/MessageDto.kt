package com.example.martfon.data.network.dto

import com.google.gson.annotations.SerializedName

/**
 * DTO сообщения в том виде, в каком его отдаёт бэкенд (snake_case).
 *
 * Аннотации [SerializedName] расставлены явно, чтобы поля JSON
 * (`sender_firebase_uid`, `created_at`, `is_read` и т.д.) гарантированно
 * попадали в нужные свойства и Gson не возвращал null — иначе сообщения
 * «исчезают» (например, теряется текст или время).
 */
data class MessageDto(
    @SerializedName("id")
    val id: String? = null,

    @SerializedName("chat_id")
    val chat_id: String,

    @SerializedName("sender_firebase_uid")
    val sender_firebase_uid: String? = null,

    @SerializedName("type")
    val type: String = "text",

    @SerializedName("content")
    val content: String? = null,

    @SerializedName("media_url")
    val media_url: String? = null,

    @SerializedName("file_name")
    val file_name: String? = null,

    @SerializedName("file_size")
    val file_size: Int? = null,

    @SerializedName("created_at")
    val created_at: String? = null,

    @SerializedName("is_read")
    val is_read: Boolean = false,

    @SerializedName("is_edited")
    val is_edited: Boolean = false,

    @SerializedName("is_deleted")
    val is_deleted: Boolean = false
)