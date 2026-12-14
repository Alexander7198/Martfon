package com.example.martfon

import com.example.martfon.domain.model.Message
import com.example.martfon.domain.util.MediaUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Юнит-тесты логики вложений в чате (не требуют Android-платформы):
 *  - [MediaUtils.formatFileSize] — человекочитаемый размер файла (Б/КБ/МБ);
 *  - [Message.isImage]/[Message.isFile] — определение типа вложения по `type`.
 */
class ChatMediaUnitTest {

    @Test
    fun formatFileSize_bytes() {
        assertEquals("512 Б", MediaUtils.formatFileSize(512))
    }

    @Test
    fun formatFileSize_kilobytes() {
        assertEquals("10.0 КБ", MediaUtils.formatFileSize(10 * 1024))
    }

    @Test
    fun formatFileSize_megabytes() {
        assertEquals("1.5 МБ", MediaUtils.formatFileSize(1_572_864))
    }

    @Test
    fun formatFileSize_unknownIsEmpty() {
        assertEquals("", MediaUtils.formatFileSize(null))
        assertEquals("", MediaUtils.formatFileSize(0))
        assertEquals("", MediaUtils.formatFileSize(-5))
    }

    @Test
    fun message_imageFlag() {
        val image = Message(
            id = "1", text = "", senderId = "u", timestamp = 0L, isSentByMe = false,
            type = "image", mediaUrl = "/api/media/chat-media/x.jpg", mimeType = "image/jpeg"
        )
        assertTrue(image.isImage)
        assertFalse(image.isFile)
    }

    @Test
    fun message_fileFlag() {
        val file = Message(
            id = "2", text = "", senderId = "u", timestamp = 0L, isSentByMe = false,
            type = "file", fileName = "report.pdf", fileSize = 1234, mimeType = "application/pdf"
        )
        assertTrue(file.isFile)
        assertFalse(file.isImage)
    }

    @Test
    fun message_textIsNeitherImageNorFile() {
        val text = Message(
            id = "3", text = "hello", senderId = "u", timestamp = 0L, isSentByMe = false
        )
        assertFalse(text.isImage)
        assertFalse(text.isFile)
    }
}
