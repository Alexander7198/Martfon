package com.example.martfon

import com.example.martfon.domain.presentation.screens.participantsLabel
import com.example.martfon.domain.presentation.screens.senderNameColor
import com.example.martfon.domain.util.TimeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Юнит-тесты UX-хелперов экрана чата (не требуют Android-платформы):
 *  - [participantsLabel] — правильная падежная форма числа участников группы;
 *  - [senderNameColor] — постоянный цвет имени отправителя по его sender_id.
 */
class ChatUxUnitTest {

    @Test
    fun participantsLabel_usesCorrectRussianPluralForm() {
        assertEquals("1 участник", participantsLabel(1))
        assertEquals("2 участника", participantsLabel(2))
        assertEquals("4 участника", participantsLabel(4))
        assertEquals("5 участников", participantsLabel(5))
        assertEquals("11 участников", participantsLabel(11))
        assertEquals("12 участников", participantsLabel(12))
        assertEquals("21 участник", participantsLabel(21))
        assertEquals("22 участника", participantsLabel(22))
        assertEquals("0 участников", participantsLabel(0))
    }

    @Test
    fun senderNameColor_isStableForSameSender() {
        // У одного участника цвет имени всегда один и тот же.
        assertEquals(senderNameColor("test_user_123"), senderNameColor("test_user_123"))
        assertEquals(senderNameColor("test_user_456"), senderNameColor("test_user_456"))
    }

    @Test
    fun senderNameColor_differsAcrossUsers() {
        // Разные участники получают разные цвета (детерминированно по хешу id).
        val colors = listOf("test_user_123", "test_user_456", "test_user_789", "test_user_001")
            .map { senderNameColor(it) }
        assertTrue("Ожидалось больше одного цвета для разных участников", colors.toSet().size >= 2)
    }

    @Test
    fun parseIsoToMillis_handlesMicrosecondsAndOffset() {
        // Именно тот формат, что отдаёт Supabase (6 знаков микросекунд + offset).
        val raw = "2026-12-10T21:51:18.555059+00:00"
        val expected = java.time.OffsetDateTime.parse(raw).toInstant().toEpochMilli()
        assertEquals(expected, TimeUtils.parseIsoToMillis(raw))
        // 'Z' эквивалентен '+00:00'.
        assertEquals(expected, TimeUtils.parseIsoToMillis("2026-12-10T21:51:18.555059Z"))
    }

    @Test
    fun parseIsoToMillis_doesNotFallBackToNow() {
        // Регрессия: раньше парсинг падал и подставлялось текущее время устройства.
        val millis = TimeUtils.parseIsoToMillis("2026-12-10T21:51:18.555059+00:00")
        assertNotEquals(null, millis)
        assertNotEquals(System.currentTimeMillis(), millis)
    }

    @Test
    fun formatClockTime_formatsGivenInstant() {
        val millis = java.time.OffsetDateTime.parse("2026-12-10T21:51:18+00:00")
            .toInstant().toEpochMilli()
        val text = TimeUtils.formatClockTime(millis)
        assertTrue("Ожидали непустое время", text.isNotBlank())
        assertTrue("Ожидали формат HH:mm", Regex("\\d{2}:\\d{2}").matches(text))
    }

    @Test
    fun formatLastSeen_recentIsHumanReadable() {
        val fiveMinAgo = java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC)
            .minusMinutes(5).toString()
        val text = TimeUtils.formatLastSeen(fiveMinAgo)
        assertTrue(text.startsWith("был(а)"))
        assertTrue("Ожидали «минут назад», получили: $text", text.contains("мин"))
    }

    @Test
    fun formatLastSeen_nullIsDavno() {
        assertEquals("был(а) давно", TimeUtils.formatLastSeen(null))
    }

    @Test
    fun formatClockTime_noShiftInMoscow() {
        // 18:00 UTC == 21:00 в Москве (UTC+3). Никакого лишнего сдвига на +3.
        val millis = java.time.OffsetDateTime.parse("2026-12-10T18:00:00Z")
            .toInstant().toEpochMilli()
        assertEquals("21:00", TimeUtils.formatClockTime(millis, java.time.ZoneId.of("Europe/Moscow")))
    }

    @Test
    fun parseIsoToMillis_utcAndOffsetAreSameInstant() {
        // Один и тот же момент в разных записях даёт одно и то же локальное время.
        val utc = TimeUtils.parseIsoToMillis("2026-12-10T18:00:00Z")
        val moscow = TimeUtils.parseIsoToMillis("2026-12-10T21:00:00+03:00")
        assertEquals(utc, moscow)
        assertEquals("21:00", TimeUtils.formatClockTime(utc!!, java.time.ZoneId.of("Europe/Moscow")))
    }

    @Test
    fun parseIsoToMillis_naiveStringIsTreatedAsLocal() {
        // Строка без offset трактуется как локальное время — время не «уезжает» на +3.
        val naive = TimeUtils.parseIsoToMillis("2026-12-10T21:00:00")
        assertNotEquals(null, naive)
        assertEquals("21:00", TimeUtils.formatClockTime(naive!!, java.time.ZoneId.systemDefault()))
    }
}
