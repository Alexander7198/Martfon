package com.example.martfon.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/** Доступ к кэшу сообщений (`cached_messages`). */
@Dao
interface CachedMessageDao {

    /** Сообщения чата в хронологическом порядке (старые → новые). */
    @Query("SELECT * FROM cached_messages WHERE chat_id = :chatId ORDER BY created_at_millis ASC")
    suspend fun getMessages(chatId: String): List<CachedMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(messages: List<CachedMessageEntity>)

    @Query("DELETE FROM cached_messages WHERE chat_id = :chatId")
    suspend fun clearMessages(chatId: String)

    @Query("DELETE FROM cached_messages WHERE chat_id = :chatId AND id = :messageId")
    suspend fun deleteMessage(chatId: String, messageId: String)
}
