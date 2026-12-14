package com.example.martfon

import com.example.martfon.domain.util.MediaUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Юнит-тесты логики скачивания вложений (не требуют Android-платформы):
 *  - [MediaUtils.isImageMime] — картинка ли вложение (сохранение в Галерею);
 *  - [MediaUtils.extensionForMime] — расширение файла по MIME-типу;
 *  - [MediaUtils.relativeDirectoryFor] — папка сохранения (Pictures/Downloads);
 *  - [MediaUtils.fileNameOrDefault] — имя файла с гарантированным расширением.
 *
 * Проверяется чистый слой, на котором стоит сохранение через MediaStore
 * ([MediaUtils.saveToDownloads]).
 */
class ChatDownloadUnitTest {

    @Test
    fun isImageMime_detectsImagesOnly() {
        assertTrue(MediaUtils.isImageMime("image/png"))
        assertTrue(MediaUtils.isImageMime("image/jpeg"))
        assertTrue(MediaUtils.isImageMime("IMAGE/WEBP"))
        assertFalse(MediaUtils.isImageMime("application/pdf"))
        assertFalse(MediaUtils.isImageMime(null))
        assertFalse(MediaUtils.isImageMime(""))
    }

    @Test
    fun extensionForMime_commonTypes() {
        assertEquals("jpg", MediaUtils.extensionForMime("image/jpeg"))
        assertEquals("png", MediaUtils.extensionForMime("image/png"))
        assertEquals("webp", MediaUtils.extensionForMime("image/webp"))
        assertEquals("pdf", MediaUtils.extensionForMime("application/pdf"))
        assertEquals("txt", MediaUtils.extensionForMime("text/plain"))
        assertEquals("zip", MediaUtils.extensionForMime("application/zip"))
        assertEquals("mp4", MediaUtils.extensionForMime("video/mp4"))
    }

    @Test
    fun extensionForMime_unknownFallsBackToBin() {
        assertEquals("bin", MediaUtils.extensionForMime(null))
        assertEquals("bin", MediaUtils.extensionForMime("application/octet-stream"))
        // Хвост MIME берётся, только если он короткий (не «octet-stream»).
        assertEquals("bin", MediaUtils.extensionForMime("application/verylongsubtype"))
    }

    @Test
    fun relativeDirectoryFor_imagesGoToPictures() {
        assertEquals("Pictures/Martfon", MediaUtils.relativeDirectoryFor("image/jpeg"))
        assertEquals("Pictures/Martfon", MediaUtils.relativeDirectoryFor("image/png"))
    }

    @Test
    fun relativeDirectoryFor_filesGoToDownloads() {
        assertEquals("Downloads/Martfon", MediaUtils.relativeDirectoryFor("application/pdf"))
        assertEquals("Downloads/Martfon", MediaUtils.relativeDirectoryFor(null))
    }

    @Test
    fun fileNameOrDefault_keepsExistingName() {
        assertEquals("report.pdf", MediaUtils.fileNameOrDefault("report.pdf", "application/pdf"))
        assertEquals("photo.jpg", MediaUtils.fileNameOrDefault("photo.jpg", "image/jpeg"))
    }

    @Test
    fun fileNameOrDefault_addsMissingExtension() {
        // Сервер для картинок может вернуть имя без расширения — добавляем по MIME.
        assertEquals("photo.jpg", MediaUtils.fileNameOrDefault("photo", "image/jpeg"))
        assertEquals("document.pdf", MediaUtils.fileNameOrDefault("document", "application/pdf"))
    }

    @Test
    fun fileNameOrDefault_blankFallsBackToDefault() {
        assertEquals("file.pdf", MediaUtils.fileNameOrDefault(null, "application/pdf"))
        assertEquals("file.png", MediaUtils.fileNameOrDefault("   ", "image/png"))
    }
}
