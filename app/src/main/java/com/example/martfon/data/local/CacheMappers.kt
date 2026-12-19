package com.example.martfon.data.local

import com.example.martfon.domain.model.ChatPreview
import com.example.martfon.domain.model.Message
import com.example.martfon.domain.model.MessageReaction
import com.google.gson.Gson

/**
 * Мапперы между доменными моделями и сущностями Room.
 *
 * Реакции сообщения сериализуются в JSON (`reactions_json`) — так обходимся без
 * отдельной таблицы. `isSentByMe` НЕ хранится: оно вычисляется при чтении по
 * текущему пользователю ([CachedMessageEntity.toDomain] с `currentUid`), поэтому
 * при смене аккаунта `⇄` «свои» сообщения пересчитываются корректно.
 */
private val cacheGson = Gson()

/** Доменная модель элемента списка чатов → сущность кэша. */
fun ChatPreview.toEntity(ownerUid: String, now: Long = System.currentTimeMillis()): CachedChatEntity =
    CachedChatEntity(
        ownerUid = ownerUid,
        chatId = id,
        name = title,
        isGroup = isGroup,
        avatarUrl = avatarUrl,
        lastMessageText = lastMessage,
        lastMessageTime = timeMillis,
        unreadCount = unreadCount,
        isOnline = isOnline,
        lastSeen = null,
        otherUserId = otherUserId,
        updatedAt = now
    )

/** Сущность кэша → доменная модель элемента списка чатов. */
fun CachedChatEntity.toDomain(): ChatPreview = ChatPreview(
    id = chatId,
    title = name,
    avatarUrl = avatarUrl,
    lastMessage = lastMessageText.orEmpty(),
    timeMillis = lastMessageTime,
    unreadCount = unreadCount,
    isOnline = isOnline,
    isGroup = isGroup,
    otherUserId = otherUserId
)

/** Доменная модель сообщения → сущность кэша (reactions — в JSON). */
fun Message.toEntity(chatId: String): CachedMessageEntity = CachedMessageEntity(
    id = id,
    chatId = chatId,
    senderId = senderId,
    senderName = senderName,
    senderAvatarUrl = senderAvatarUrl,
    type = type,
    content = text,
    mediaUrl = mediaUrl,
    fileName = fileName,
    fileSize = fileSize,
    mimeType = mimeType,
    durationSec = durationSec,
    createdAt = null,
    createdAtMillis = timestamp,
    isRead = isRead,
    isEdited = isEdited,
    reactionsJson = cacheGson.toJson(reactions)
)

/**
 * Сущность кэша → доменная модель сообщения.
 *
 * [currentUid] — firebase_uid текущего пользователя: по нему определяется
 * «своё» сообщение (`isSentByMe`). Системные сообщения «своими» не считаются.
 */
fun CachedMessageEntity.toDomain(currentUid: String?): Message {
    val isSystem = type == "system"
    return Message(
        id = id,
        text = content.orEmpty(),
        senderId = senderId ?: "unknown",
        timestamp = createdAtMillis,
        isSentByMe = !isSystem && currentUid != null && senderId == currentUid,
        isRead = isRead,
        isSystem = isSystem,
        senderName = senderName,
        senderAvatarUrl = senderAvatarUrl,
        type = type,
        mediaUrl = mediaUrl,
        fileName = fileName,
        fileSize = fileSize,
        mimeType = mimeType,
        durationSec = durationSec,
        isEdited = isEdited,
        reactions = parseReactions(reactionsJson)
    )
}

/** Разбор JSON-массива реакций (устойчив к null/мусору — вернёт пустой список). */
private fun parseReactions(json: String?): List<MessageReaction> {
    if (json.isNullOrBlank() || json == "[]") return emptyList()
    return try {
        cacheGson.fromJson(json, Array<MessageReaction>::class.java)?.toList().orEmpty()
    } catch (_: Exception) {
        emptyList()
    }
}
