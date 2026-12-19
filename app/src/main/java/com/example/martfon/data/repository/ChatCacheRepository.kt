package com.example.martfon.data.repository

import android.util.Log
import com.example.martfon.data.local.CachedChatDao
import com.example.martfon.data.local.CachedMessageDao
import com.example.martfon.data.local.toDomain
import com.example.martfon.data.local.toEntity
import com.example.martfon.domain.model.ChatPreview
import com.example.martfon.domain.model.Message

/**
 * Локальный офлайн-кэш (Room) для списка чатов и сообщений.
 *
 * Используется в стратегии Cache-First: ViewModel сначала читает из этого
 * репозитория (мгновенно), затем подтягивает свежие данные с сервера и вызывает
 * [replaceChats]/[replaceMessages], чтобы кэш совпадал с сервером (в т.ч.
 * удалялись сообщения, пропавшие на сервере).
 *
 * Все обращения к Room логируются тегом `RoomCache` (`Log.d` — успех,
 * `Log.e` — ошибка). Ошибки БД не «роняют» экран: чтение возвращает пустой
 * список, а ViewModel продолжает работать через сеть/кэш.
 */
class ChatCacheRepository(
    private val chatDao: CachedChatDao,
    private val messageDao: CachedMessageDao
) {

    private companion object {
        const val TAG = "RoomCache"
    }

    // ===== СПИСОК ЧАТОВ =====

    /**
     * Чаты владельца [ownerUid] из Room.
     *
     * `ownerUid` нормализуется через `trim()`. Если по текущему uid записей нет,
     * но в таблице есть сохранённые чаты — отдаём их по последнему сохранённому
     * `owner_uid` (fallback), чтобы кэш не терялся при холодном старте.
     */
    suspend fun getChats(ownerUid: String): List<ChatPreview> {
        val uid = ownerUid.trim()
        try {
            val own = if (uid.isNotEmpty()) chatDao.getChats(uid) else emptyList()
            Log.d(TAG, "getChats(owner='$uid') -> ${own.size}")
            if (own.isNotEmpty()) {
                return own.map { it.toDomain() }
            }

            // Fallback: по текущему uid пусто — берём кэш последнего владельца.
            val lastOwner = chatDao.getLastOwnerUid()?.trim()
            if (!lastOwner.isNullOrEmpty() && lastOwner != uid) {
                val fallback = chatDao.getChats(lastOwner)
                Log.d(TAG, "getChats(owner='$uid'): fallback owner='$lastOwner' -> ${fallback.size}")
                if (fallback.isNotEmpty()) {
                    return fallback.map { it.toDomain() }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "getChats(owner='$uid') failed", e)
        }
        return emptyList()
    }

    /** Полностью заменяет список чатов владельца [ownerUid] свежими данными. */
    suspend fun replaceChats(ownerUid: String, chats: List<ChatPreview>) {
        val uid = ownerUid.trim()
        if (uid.isEmpty()) {
            Log.e(TAG, "replaceChats: пустой ownerUid — запись пропущена")
            return
        }
        try {
            chatDao.clearChats(uid)
            if (chats.isNotEmpty()) {
                chatDao.upsertAll(chats.map { it.toEntity(uid) })
            }
            Log.d(TAG, "replaceChats(owner='$uid') <- ${chats.size}")
        } catch (e: Exception) {
            Log.e(TAG, "replaceChats(owner='$uid') failed", e)
        }
    }

    /** Удаляет чат (и его сообщения) из кэша — например, после удаления чата. */
    suspend fun deleteChat(ownerUid: String, chatId: String) {
        val uid = ownerUid.trim()
        try {
            chatDao.deleteChat(uid, chatId)
            messageDao.clearMessages(chatId)
            Log.d(TAG, "deleteChat(owner='$uid', chat=$chatId)")
        } catch (e: Exception) {
            Log.e(TAG, "deleteChat(owner='$uid', chat=$chatId) failed", e)
        }
    }

    // ===== СООБЩЕНИЯ =====

    /**
     * Сообщения чата из кэша. [currentUid] — текущий пользователь: по нему
     * вычисляется `isSentByMe` (сообщения не хранят этот флаг).
     */
    suspend fun getMessages(chatId: String, currentUid: String?): List<Message> {
        return try {
            val rows = messageDao.getMessages(chatId)
            Log.d(TAG, "getMessages(chat=$chatId) -> ${rows.size}")
            rows.map { it.toDomain(currentUid?.trim()) }
        } catch (e: Exception) {
            Log.e(TAG, "getMessages(chat=$chatId) failed", e)
            emptyList()
        }
    }

    /**
     * Полностью заменяет историю чата свежими данными с сервера. Сервер отдаёт
     * всю историю, поэтому удаляются и сообщения, пропавшие на сервере.
     */
    suspend fun replaceMessages(chatId: String, messages: List<Message>) {
        try {
            messageDao.clearMessages(chatId)
            if (messages.isNotEmpty()) {
                messageDao.upsertAll(messages.map { it.toEntity(chatId) })
            }
            Log.d(TAG, "replaceMessages(chat=$chatId) <- ${messages.size}")
        } catch (e: Exception) {
            Log.e(TAG, "replaceMessages(chat=$chatId) failed", e)
        }
    }

    /** Добавляет/обновляет отдельные сообщения (оптимистично, до синхронизации). */
    suspend fun upsertMessages(chatId: String, messages: List<Message>) {
        if (messages.isEmpty()) return
        try {
            messageDao.upsertAll(messages.map { it.toEntity(chatId) })
            Log.d(TAG, "upsertMessages(chat=$chatId) -> ${messages.size}")
        } catch (e: Exception) {
            Log.e(TAG, "upsertMessages(chat=$chatId) failed", e)
        }
    }

    /** Удаляет одно сообщение из кэша. */
    suspend fun deleteMessage(chatId: String, messageId: String) {
        try {
            messageDao.deleteMessage(chatId, messageId)
            Log.d(TAG, "deleteMessage(chat=$chatId, id=$messageId)")
        } catch (e: Exception) {
            Log.e(TAG, "deleteMessage(chat=$chatId, id=$messageId) failed", e)
        }
    }
}

