package com.example.martfon.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Кэш одного сообщения чата (история переписки).
 *
 * Первичный ключ — `id` сообщения (UUID из БД). Реакции хранятся сериализованным
 * JSON (`reactions_json`), чтобы не заводить отдельную таблицу. `created_at_millis`
 * дублирует `created_at` в миллисекундах — по нему лента сортируется и фильтруется.
 */
@Entity(tableName = "cached_messages")
data class CachedMessageEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,

    @ColumnInfo(name = "chat_id")
    val chatId: String,

    @ColumnInfo(name = "sender_id")
    val senderId: String?,

    @ColumnInfo(name = "sender_name")
    val senderName: String?,

    @ColumnInfo(name = "sender_avatar_url")
    val senderAvatarUrl: String?,

    @ColumnInfo(name = "type")
    val type: String,

    @ColumnInfo(name = "content")
    val content: String?,

    @ColumnInfo(name = "media_url")
    val mediaUrl: String?,

    @ColumnInfo(name = "file_name")
    val fileName: String?,

    @ColumnInfo(name = "file_size")
    val fileSize: Int?,

    @ColumnInfo(name = "mime_type")
    val mimeType: String?,

    @ColumnInfo(name = "duration_sec")
    val durationSec: Int?,

    @ColumnInfo(name = "created_at")
    val createdAt: String?,

    @ColumnInfo(name = "created_at_millis")
    val createdAtMillis: Long,

    @ColumnInfo(name = "is_read")
    val isRead: Boolean,

    @ColumnInfo(name = "is_edited")
    val isEdited: Boolean,

    @ColumnInfo(name = "reactions_json")
    val reactionsJson: String?
)
