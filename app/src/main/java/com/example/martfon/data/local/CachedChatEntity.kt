package com.example.martfon.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity

/**
 * Кэш строки списка диалогов (главный экран) для конкретного пользователя.
 *
 * Составной первичный ключ `(owner_uid, chat_id)`: у каждого аккаунта свой
 * список чатов, поэтому один и тот же чат хранится отдельно для каждого
 * владельца кэша (при смене аккаунта `⇄` данные не смешиваются).
 */
@Entity(
    tableName = "cached_chats",
    primaryKeys = ["owner_uid", "chat_id"]
)
data class CachedChatEntity(
    /** firebase_uid текущего пользователя — владельца списка. */
    @ColumnInfo(name = "owner_uid")
    val ownerUid: String,

    @ColumnInfo(name = "chat_id")
    val chatId: String,

    @ColumnInfo(name = "name")
    val name: String,

    @ColumnInfo(name = "is_group")
    val isGroup: Boolean,

    @ColumnInfo(name = "avatar_url")
    val avatarUrl: String?,

    @ColumnInfo(name = "last_message_text")
    val lastMessageText: String?,

    @ColumnInfo(name = "last_message_time")
    val lastMessageTime: Long,

    @ColumnInfo(name = "unread_count")
    val unreadCount: Int,

    @ColumnInfo(name = "is_online")
    val isOnline: Boolean,

    @ColumnInfo(name = "last_seen")
    val lastSeen: String?,

    /** firebase_uid собеседника (для личных чатов) — нужен экрану переписки. */
    @ColumnInfo(name = "other_user_id")
    val otherUserId: String?,

    /** Время последней записи в кэш (мс) — для диагностики/инвалидации. */
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
)
