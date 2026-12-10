package com.example.martfon.domain.model

/**
 * Контакт телефонной книги, сопоставленный с зарегистрированными
 * пользователями приложения.
 *
 * @param name имя из телефонной книги
 * @param phone номер из телефонной книги (как есть)
 * @param registeredUserId `firebase_uid` пользователя, если он зарегистрирован
 * @param registeredTitle отображаемое имя пользователя в приложении
 * @param avatarUrl аватар пользователя (если есть)
 */
data class ContactEntry(
    val name: String,
    val phone: String,
    val registeredUserId: String? = null,
    val registeredTitle: String? = null,
    val avatarUrl: String? = null
) {
    val isRegistered: Boolean get() = registeredUserId != null

    /** Заголовок строки: имя в приложении, иначе имя из книги. */
    val title: String get() = registeredTitle ?: name
}
