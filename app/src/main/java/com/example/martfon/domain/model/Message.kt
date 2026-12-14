package com.example.martfon.domain.model

/** Быстрые реакции, предлагаемые в контекстном меню сообщения. */
val QUICK_REACTIONS: List<String> = listOf("❤️", "👍", "😂", "😮", "😢", "🔥")

data class Message(
    val id: String,
    val text: String,
    val senderId: String,
    val timestamp: Long,
    val isSentByMe: Boolean,
    val isRead: Boolean = false,
    /** Системное сообщение группы (событие: создание/переименование/вход/выход). */
    val isSystem: Boolean = false,
    /** Имя отправителя (display_name) — для групповых чатов. */
    val senderName: String? = null,
    /** Аватар отправителя — для групповых чатов. */
    val senderAvatarUrl: String? = null,
    /** Тип сообщения из БД: `text` | `image` | `file` | `audio` | `system`. */
    val type: String = "text",
    /** Относительный путь прокси вложения (`/api/media/chat-media/...`). */
    val mediaUrl: String? = null,
    /** Имя файла вложения (для документов). */
    val fileName: String? = null,
    /** Размер вложения в байтах. */
    val fileSize: Int? = null,
    /** MIME-тип вложения (`image/png`, `application/pdf`, ...). */
    val mimeType: String? = null,
    /** Длительность записи (секунды) для голосовых/видео-кружочков. */
    val durationSec: Int? = null,
    /** Текст/подпись сообщения был(а) отредактирован(а). */
    val isEdited: Boolean = false,
    /** Агрегированные реакции (эмодзи + количество + список uid). */
    val reactions: List<MessageReaction> = emptyList()
) {
    /** Сообщение-изображение. */
    val isImage: Boolean get() = type == "image"

    /** Сообщение-документ (файл). */
    val isFile: Boolean get() = type == "file"

    /** Голосовое сообщение (записанный звук: `voice`, реже `audio`). */
    val isVoice: Boolean get() = type == "voice" || type == "audio"

    /** Видеосообщение-кружочек (`video_note`). */
    val isVideoNote: Boolean get() = type == "video_note"

    /** Есть ли у сообщения вложение (фото/файл). */
    val hasMedia: Boolean get() = isImage || isFile
}

/** Агрегированная реакция на сообщение. */
data class MessageReaction(
    val emoji: String,
    val count: Int,
    val userIds: List<String> = emptyList()
) {
    /** Реагировал ли этим эмодзи указанный пользователь. */
    fun reactedBy(uid: String?): Boolean = uid != null && userIds.contains(uid)
}

/**
 * Локальный toggle реакции в списке (используется для оптимистичного обновления
 * до ответа сервера). Добавляет эмодзи [emoji] текущему пользователю [uid], а
 * если он уже реагировал — снимает. Пустые реакции убираются из списка.
 *
 * Чистая функция — покрывается JVM-юнит-тестами.
 */
fun List<MessageReaction>.toggleReaction(emoji: String, uid: String): List<MessageReaction> {
    val result = toMutableList()
    val idx = result.indexOfFirst { it.emoji == emoji }
    if (idx < 0) {
        return result + MessageReaction(emoji = emoji, count = 1, userIds = listOf(uid))
    }
    val current = result[idx]
    val mine = current.userIds.contains(uid)
    return if (mine) {
        val users = current.userIds - uid
        if (users.isEmpty()) {
            result.apply { removeAt(idx) }
        } else {
            result.apply { this[idx] = current.copy(count = users.size, userIds = users) }
        }
    } else {
        val users = current.userIds + uid
        result.apply { this[idx] = current.copy(count = users.size, userIds = users) }
    }
}