package com.example.martfon.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/** Доступ к кэшу списка чатов (`cached_chats`) для конкретного пользователя. */
@Dao
interface CachedChatDao {

    /** Чаты владельца [ownerUid], самые свежие сверху. */
    @Query("SELECT * FROM cached_chats WHERE owner_uid = :ownerUid ORDER BY last_message_time DESC")
    suspend fun getChats(ownerUid: String): List<CachedChatEntity>

    /**
     * Последний сохранённый `owner_uid` (по свежести записи). Нужен как fallback:
     * если по текущему uid записей нет, отдаём кэш последнего владельца, чтобы
     * данные не «терялись» при холодном старте/смене формата uid.
     */
    @Query("SELECT owner_uid FROM cached_chats ORDER BY updated_at DESC LIMIT 1")
    suspend fun getLastOwnerUid(): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(chats: List<CachedChatEntity>)

    @Query("DELETE FROM cached_chats WHERE owner_uid = :ownerUid")
    suspend fun clearChats(ownerUid: String)

    @Query("DELETE FROM cached_chats WHERE owner_uid = :ownerUid AND chat_id = :chatId")
    suspend fun deleteChat(ownerUid: String, chatId: String)
}
