package com.example.martfon

import com.example.martfon.domain.util.TimeUtils
import com.example.martfon.ui.theme.ChatWallpaper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.OffsetDateTime
import java.time.ZoneId

/**
 * Юнит-тесты обоев чата (не требуют Android-платформы):
 *  - [ChatWallpaper] — 6 графических тем из `res/drawable`, тема по умолчанию,
 *    восстановление по ключу и уникальные drawable-ресурсы;
 *  - [TimeUtils.formatDayLabel] / [TimeUtils.isSameDay] — плашки даты (Сегодня/
 *    Вчера/«15 декабря») и определение смены дня.
 */
class ChatWallpaperUnitTest {

    @Test
    fun thereAreExactlySixWallpapersWithUniqueKeysTitlesAndResources() {
        assertEquals(6, ChatWallpaper.values().size)
        assertEquals(6, ChatWallpaper.values().map { it.name }.toSet().size)
        assertEquals(6, ChatWallpaper.values().map { it.title }.toSet().size)
        assertEquals(6, ChatWallpaper.values().map { it.resId }.toSet().size)
    }

    @Test
    fun defaultWallpaperIsSageDreams() {
        assertEquals(ChatWallpaper.SAGE_DREAMS, ChatWallpaper.default)
        assertEquals(ChatWallpaper.SAGE_DREAMS, ChatWallpaper.fromKey(null))
    }

    @Test
    fun fromKey_returnsMatchingWallpaperForEveryName() {
        ChatWallpaper.values().forEach { wallpaper ->
            assertEquals(wallpaper, ChatWallpaper.fromKey(wallpaper.name))
        }
    }

    @Test
    fun fromKey_unknownValueFallsBackToDefault() {
        assertEquals(ChatWallpaper.default, ChatWallpaper.fromKey(""))
        assertEquals(ChatWallpaper.default, ChatWallpaper.fromKey("not_a_wallpaper"))
    }

    @Test
    fun everyWallpaperHasDrawableResourceAndNonBlankTitle() {
        ChatWallpaper.values().forEach { wallpaper ->
            assertTrue("${wallpaper.name}: не задан drawable-ресурс", wallpaper.resId != 0)
            assertTrue("${wallpaper.name}: пустое название", wallpaper.title.isNotBlank())
        }
    }

    @Test
    fun formatDayLabel_todayAndYesterdayUseWords() {
        val zone = ZoneId.of("Europe/Moscow")
        val now = OffsetDateTime.now(zone)
        assertEquals("Сегодня", TimeUtils.formatDayLabel(now.toInstant().toEpochMilli(), zone))
        assertEquals(
            "Вчера",
            TimeUtils.formatDayLabel(now.minusDays(1).toInstant().toEpochMilli(), zone)
        )
    }

    @Test
    fun formatDayLabel_olderDateUsesRussianMonth() {
        val zone = ZoneId.of("Europe/Moscow")
        val millis = OffsetDateTime.parse("2001-12-15T12:00:00+03:00").toInstant().toEpochMilli()
        assertEquals("15 декабря", TimeUtils.formatDayLabel(millis, zone))
    }

    @Test
    fun isSameDay_detectsDayChangeWithinSameClockDay() {
        val zone = ZoneId.of("Europe/Moscow")
        val morning = OffsetDateTime.parse("2026-12-15T09:00:00+03:00").toInstant().toEpochMilli()
        val evening = OffsetDateTime.parse("2026-12-15T23:30:00+03:00").toInstant().toEpochMilli()
        val nextDay = OffsetDateTime.parse("2026-12-16T00:10:00+03:00").toInstant().toEpochMilli()
        assertTrue(TimeUtils.isSameDay(morning, evening, zone))
        assertFalse(TimeUtils.isSameDay(evening, nextDay, zone))
    }
}
