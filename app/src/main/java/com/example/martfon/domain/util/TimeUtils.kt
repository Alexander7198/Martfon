package com.example.martfon.domain.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Утилиты форматирования времени для сообщений и статусов.
 *
 * Supabase (PostgREST) отдаёт `timestamptz` в ISO-8601 вида
 * `2026-12-10T21:51:18.555059+00:00` — с произвольным числом знаков
 * микросекунд и смещением (`+00:00` или `Z`). Старый разбор через
 * `SimpleDateFormat("...SSSXXX")` на таких строках падал и подставлял текущее
 * время устройства — из-за чего у всех сообщений в истории было одно и то же
 * время. Здесь используем `java.time`, который понимает и микросекунды, и offset.
 */
object TimeUtils {

    private val clockFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
    private val dayMonthFormatter = DateTimeFormatter.ofPattern("dd.MM", Locale.getDefault())

    /**
     * ISO-8601 из бэкенда → epoch millis. `null`, если строку не удалось
     * разобрать (тогда вызывающий решает, что подставить).
     */
    fun parseIsoToMillis(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val s = raw.trim()
        // OffsetDateTime понимает и произвольные микросекунды, и смещение +00:00/Z.
        return try {
            OffsetDateTime.parse(s).toInstant().toEpochMilli()
        } catch (_: Exception) {
            try {
                Instant.parse(s).toEpochMilli()
            } catch (_: Exception) {
                try {
                    // Нет смещения (напр. «2026-12-10T21:51:18.555») — считаем локальное время.
                    LocalDateTime.parse(s)
                        .atZone(ZoneId.systemDefault())
                        .toInstant()
                        .toEpochMilli()
                } catch (_: Exception) {
                    null
                }
            }
        }
    }

    /**
     * Время сообщения «HH:mm». По умолчанию — в системной зоне; [zone] нужен
     * для детерминированных тестов (например, Europe/Moscow).
     */
    fun formatClockTime(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String = try {
        Instant.ofEpochMilli(epochMillis)
            .atZone(zone)
            .format(clockFormatter)
    } catch (_: Exception) {
        ""
    }

    /**
     * Человекочитаемое время последнего визита собеседника (на русском):
     * «был(а) только что», «был(а) 5 мин. назад», «был(а) 2 ч. назад»,
     * «был(а) вчера в 21:05» или «был(а) 08.12 в 21:05».
     */
    fun formatLastSeen(lastSeen: String?): String {
        val millis = parseIsoToMillis(lastSeen) ?: return "был(а) давно"
        val zone = ZoneId.systemDefault()
        val now = OffsetDateTime.now(zone)
        val diff = now.toInstant().toEpochMilli() - millis
        if (diff < 0) return "был(а) только что"

        val seen = Instant.ofEpochMilli(millis).atZone(zone)
        return when {
            diff < 60_000L -> "был(а) только что"
            diff < 60L * 60_000L -> "был(а) ${diff / 60_000L} мин. назад"
            seen.toLocalDate() == now.toLocalDate() -> "был(а) ${diff / 3_600_000L} ч. назад"
            seen.toLocalDate() == now.minusDays(1).toLocalDate() ->
                "был(а) вчера в ${seen.format(clockFormatter)}"
            else -> "был(а) ${seen.format(dayMonthFormatter)} в ${seen.format(clockFormatter)}"
        }
    }

    /** Заголовок дня в русской локали: «15 декабря» (месяц в родительном падеже). */
    private val dayHeaderFormatter = DateTimeFormatter.ofPattern("d MMMM", Locale.forLanguageTag("ru"))

    /**
     * Плашка даты над группой сообщений: «Сегодня», «Вчера» или «15 декабря».
     * [zone] нужен для детерминированных тестов.
     */
    fun formatDayLabel(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String = try {
        val date = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()
        val today = LocalDate.now(zone)
        when (date) {
            today -> "Сегодня"
            today.minusDays(1) -> "Вчера"
            else -> date.format(dayHeaderFormatter)
        }
    } catch (_: Exception) {
        ""
    }

    /** Относятся ли два момента к одному календарному дню (в зоне [zone]). */
    fun isSameDay(a: Long, b: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean = try {
        Instant.ofEpochMilli(a).atZone(zone).toLocalDate() ==
            Instant.ofEpochMilli(b).atZone(zone).toLocalDate()
    } catch (_: Exception) {
        false
    }
}
