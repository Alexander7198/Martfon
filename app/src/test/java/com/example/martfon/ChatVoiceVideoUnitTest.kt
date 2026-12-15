package com.example.martfon

import com.example.martfon.domain.model.Message
import com.example.martfon.domain.util.MediaUtils
import com.example.martfon.domain.util.fileContainsMoovAtom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Юнит-тесты логики голосовых сообщений и видео-кружочков (без Android SDK):
 *  - [MediaUtils.formatDuration] — формат длительности «mm:ss»;
 *  - [MediaUtils.MAX_RECORDING_SECONDS] — лимит записи 60 секунд;
 *  - MIME-константы голосового/видео;
 *  - [Message.isVoice]/[Message.isVideoNote] — определение типа по `type`;
 *  - [MediaUtils.isUsableMediaFile] — пустой/битый файл в плеер не отдаём;
 *  - [fileContainsMoovAtom] — финализирован ли MP4 (записан ли атом `moov`).
 */
class ChatVoiceVideoUnitTest {

    @get:Rule
    val tmp = TemporaryFolder()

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

    @Test
    fun isUsableMediaFile_missingFileIsRejected() {
        // Нет файла (null) и несуществующий путь — в плеер не отдаём.
        assertFalse(MediaUtils.isUsableMediaFile(null))
        assertFalse(MediaUtils.isUsableMediaFile(File(tmp.root, "absent.mp4")))
    }

    @Test
    fun isUsableMediaFile_emptyFileIsRejected() {
        // Пустой файл (0 байт) — источник MediaPlayerNative error (1, -2147483648).
        val empty = tmp.newFile("empty.m4a")
        assertFalse(MediaUtils.isUsableMediaFile(empty))
    }

    @Test
    fun isUsableMediaFile_nonEmptyFileIsAccepted() {
        // Непустой существующий файл годится для MediaPlayer/VideoView.
        val ok = tmp.newFile("ok.mp4")
        ok.writeBytes(byteArrayOf(0x00, 0x01, 0x02, 0x03))
        assertTrue(MediaUtils.isUsableMediaFile(ok))
    }

    @Test
    fun fileContainsMoovAtom_detectsMoovSignature() {
        // ftyp + корректный атом `moov` — контейнер финализирован, файл играется.
        val withMoov = tmp.newFile("ok.mp4")
        withMoov.writeBytes(
            byteArrayOf(0x00, 0x00, 0x00, 0x08) + "ftyp".toByteArray() +
                "moov".toByteArray() + byteArrayOf(0x00, 0x00, 0x00, 0x08)
        )
        assertTrue(fileContainsMoovAtom(withMoov))
    }

    @Test
    fun fileContainsMoovAtom_rejectsMissingMoov() {
        // ftyp + mdat без moov — именно такой «оборванный» MP4 ломал
        // воспроизведение (MediaPlayerNative error (1, -2147483648)).
        val broken = tmp.newFile("broken.mp4")
        broken.writeBytes(
            byteArrayOf(0x00, 0x00, 0x00, 0x08) + "ftyp".toByteArray() +
                "mdat".toByteArray() + ByteArray(4096)
        )
        assertFalse(fileContainsMoovAtom(broken))
    }

    @Test
    fun fileContainsMoovAtom_rejectsEmptyAndMissing() {
        assertFalse(fileContainsMoovAtom(File(tmp.root, "absent.mp4")))
        assertFalse(fileContainsMoovAtom(tmp.newFile("empty.mp4")))
    }
}
