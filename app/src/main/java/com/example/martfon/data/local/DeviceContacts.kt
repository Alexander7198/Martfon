package com.example.martfon.data.local

import android.content.Context
import android.provider.ContactsContract

/** Контакт из телефонной книги устройства. */
data class DeviceContact(
    val name: String,
    val phone: String,
    /** Номер, нормализованный до последних 10 цифр — для сравнения с сервером. */
    val normalizedPhone: String
)

/**
 * Чтение телефонной книги устройства через [ContactsContract].
 */
object DeviceContacts {

    /**
     * Нормализует номер телефона: оставляет только цифры и берёт последние 10.
     * Пример: "+7 (999) 123-45-67" → "9991234567".
     */
    fun normalize(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return if (digits.length > 10) digits.takeLast(10) else digits
    }

    /** Считывает все контакты с номерами телефонов. */
    fun read(context: Context): List<DeviceContact> {
        val result = mutableListOf<DeviceContact>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )

        val cursor = try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
            )
        } catch (_: Exception) {
            null
        } ?: return emptyList()

        cursor.use { c ->
            val nameIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numberIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            if (nameIdx < 0 || numberIdx < 0) return emptyList()

            val seen = HashSet<String>()
            while (c.moveToNext()) {
                val name = c.getString(nameIdx) ?: continue
                val number = c.getString(numberIdx) ?: continue
                val normalized = normalize(number)
                if (normalized.isEmpty()) continue
                // Пропускаем дубликаты (у одного человека может быть несколько записей).
                if (!seen.add(normalized)) continue
                result.add(
                    DeviceContact(
                        name = name.trim().ifEmpty { number.trim() },
                        phone = number.trim(),
                        normalizedPhone = normalized
                    )
                )
            }
        }
        return result
    }
}
