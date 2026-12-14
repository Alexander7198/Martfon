package com.example.martfon

import com.example.martfon.domain.model.Message
import com.example.martfon.domain.util.MediaUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Юнит-тесты логики голосовых сообщений и видео-кружочков (без Android SDK):
 *  - [MediaUtils.formatDuration] — формат длительности «mm:ss»;
 *  - [MediaUtils.MAX_RECORDING_SECONDS] — лимит записи 60 секунд;
 *  - MIME-константы голосового/видео;
 *  - [Message.isVoice]/[Message.isVideoNote] — определение типа по `type`.
 */
class ChatVoiceVideoUnitTest {

    @Test
    fun formatDuration_mmss() {
        assertEquals("00:00", MediaUtils.formatDuration(0))
        assertEquals("00:01", MediaUtils.formatDuration(1))
        assertEquals("00:31", MediaUtils.formatDuration(31))
        assertEquals("01:00", MediaUtils.formatDuration(60))
        assertEquals("01:05", MediaUtils.formatDuration(65))
    }

    @Test
    fun formatDuration_nullAndNegativeAreZero() {
        assertEquals("00:00", MediaUtils.formatDuration(null))
        assertEquals("00:00", MediaUtils.formatDuration(-10))
    }

    @Test
    fun maxRecordingIs60Seconds() {
        assertEquals(60, MediaUtils.MAX_RECORDING_SECONDS)
    }

    @Test
    fun formatVoiceTimer_mssTenths() {
        // Формат капсулы записи голосового: «m:ss,d» (как в Telegram).
        assertEquals("0:00,0", MediaUtils.formatVoiceTimer(0))
        assertEquals("0:01,9", MediaUtils.formatVoiceTimer(1_900))
        assertEquals("0:31,5", MediaUtils.formatVoiceTimer(31_500))
        assertEquals("1:00,0", MediaUtils.formatVoiceTimer(60_000))
        assertEquals("1:05,0", MediaUtils.formatVoiceTimer(65_000))
        assertEquals("0:00,0", MediaUtils.formatVoiceTimer(-5))
    }

    @Test
    fun voiceAndVideoMimeConstants() {
        assertEquals("audio/mp4", MediaUtils.VOICE_MIME)
        assertEquals("video/mp4", MediaUtils.VIDEO_NOTE_MIME)
    }

    @Test
    fun message_voiceFlag() {
        val voice = Message(
            id = "v1", text = "", senderId = "u", timestamp = 0L, isSentByMe = false,
            type = "voice", mediaUrl = "/api/media/chat-media/v.m4a", durationSec = 12
        )
        assertTrue(voice.isVoice)
        assertFalse(voice.isVideoNote)
        assertFalse(voice.isImage)
        assertFalse(voice.isFile)
        assertEquals(12, voice.durationSec)
    }

    @Test
    fun message_audioCountsAsVoice() {
        val audio = Message(
            id = "a1", text = "", senderId = "u", timestamp = 0L, isSentByMe = false,
            type = "audio"
        )
        assertTrue(audio.isVoice)
    }

    @Test
    fun message_videoNoteFlag() {
        val note = Message(
            id = "n1", text = "", senderId = "u", timestamp = 0L, isSentByMe = false,
            type = "video_note", mediaUrl = "/api/media/chat-media/v.mp4", durationSec = 31
        )
        assertTrue(note.isVideoNote)
        assertFalse(note.isVoice)
        assertFalse(note.isImage)
        assertFalse(note.isFile)
        assertEquals(31, note.durationSec)
    }
}
