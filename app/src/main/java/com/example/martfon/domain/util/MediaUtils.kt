package com.example.martfon.domain.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.FileProvider
import com.example.martfon.data.network.ApiConfig
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Утилиты для вложений чата: формат размера файла, скачивание вложения с
 * бэкенда (с заголовком авторизации) и открытие файла системным приложением
 * через [Intent.ACTION_VIEW] + `FileProvider`.
 */
object MediaUtils {
    private const val TAG = "ChatMedia"

    /** Суффикс authority FileProvider (см. `AndroidManifest.xml`). */
    const val FILE_PROVIDER_SUFFIX = ".fileprovider"

    /** Максимальная длительность голосового/видео-кружочка (секунды). */
    const val MAX_RECORDING_SECONDS = 60

    /** MIME-тип голосового сообщения (формат .m4a / AAC). */
    const val VOICE_MIME = "audio/mp4"

    /** MIME-тип видеосообщения-кружочка (формат .mp4 / H.264). */
    const val VIDEO_NOTE_MIME = "video/mp4"

    /**
     * Формат длительности «mm:ss»: 1 → «00:01», 31 → «00:31», 65 → «01:05».
     * Отрицательные/`null` значения приводятся к «00:00».
     *
     * Чистая функция — покрывается JVM-юнит-тестами.
     */
    fun formatDuration(seconds: Int?): String {
        val total = (seconds ?: 0).coerceAtLeast(0)
        return String.format(Locale.US, "%02d:%02d", total / 60, total % 60)
    }

    /**
     * Формат таймера записи голосового «m:ss,d» (минуты:секунды,десятые):
     * 0 → «0:00,0», 1900 → «0:01,9», 65000 → «1:05,0». Отрицательные → «0:00,0».
     *
     * Чистая функция — покрывается JVM-юнит-тестами.
     */
    fun formatVoiceTimer(millis: Long): String {
        val safe = millis.coerceAtLeast(0L)
        val totalSeconds = safe / 1000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        val tenths = (safe % 1000L) / 100L
        return String.format(Locale.US, "%d:%02d,%d", minutes, seconds, tenths)
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    /**
     * Человекочитаемый размер файла: «512 Б», «12.3 КБ», «1.5 МБ».
     * Пустая строка, если размер неизвестен.
     */
    fun formatFileSize(bytes: Int?): String {
        if (bytes == null || bytes <= 0) return ""
        val kb = 1024.0
        val mb = kb * 1024.0
        return when {
            bytes < kb -> "$bytes Б"
            bytes < mb -> String.format(Locale.US, "%.1f КБ", bytes / kb)
            else -> String.format(Locale.US, "%.1f МБ", bytes / mb)
        }
    }

    /**
     * Скачивает вложение с нашего бэкенда. [relativeUrl] — относительный путь
     * прокси (`/api/media/chat-media/...`), достраивается до адреса бэкенда
     * через [ApiConfig.resolveMedia].
     */
    fun downloadBytes(token: String, relativeUrl: String): ByteArray? {
        val url = ApiConfig.resolveMedia(relativeUrl) ?: return null
        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $token")
            .build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            response.body?.bytes()
        }
    }

    /**
     * Скачивает вложение с бэкенда (с авторизацией) и кладёт его во внутренний
     * кэш `cacheDir/shared/<fileName>`. Нужно для локального воспроизведения
     * голосовых сообщений и видео-кружочков (MediaPlayer/VideoView не умеют
     * ходить за файлом с заголовком Authorization).
     *
     * Возвращает [File] или `null` при ошибке.
     */
    fun downloadToCache(
        context: Context,
        token: String,
        relativeUrl: String,
        fileName: String
    ): File? {
        val bytes = downloadBytes(token, relativeUrl) ?: return null
        return try {
            val dir = File(context.cacheDir, "shared").apply { mkdirs() }
            val file = File(dir, fileName)
            file.writeBytes(bytes)
            file
        } catch (e: Exception) {
            Log.e(TAG, "Не удалось сохранить вложение в кэш ($fileName)", e)
            null
        }
    }

    /**
     * Сохраняет байты в `cacheDir/shared` и открывает системным `ACTION_VIEW`
     * через `FileProvider`. Возвращает `true`, если интент удалось запустить.
     */
    fun openBytes(
        context: Context,
        bytes: ByteArray,
        fileName: String?,
        mimeType: String?
    ): Boolean {
        return try {
            val name = fileName?.takeIf { it.isNotBlank() } ?: "document"
            val dir = File(context.cacheDir, "shared").apply { mkdirs() }
            val file = File(dir, name)
            file.writeBytes(bytes)

            val type = mimeType?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
            val uri = FileProvider.getUriForFile(
                context, context.packageName + FILE_PROVIDER_SUFFIX, file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, type)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Не удалось открыть файл", e)
            false
        }
    }

    // ===== СКАЧИВАНИЕ В ПАМЯТЬ УСТРОЙСТВА (Загрузки / Галерея) =====

    /** Похоже ли вложение на изображение (галерея) по MIME-типу. */
    fun isImageMime(mimeType: String?): Boolean =
        (mimeType ?: "").trim().lowercase(Locale.US).startsWith("image/")

    /**
     * Расширение файла по MIME-типу (без точки): «jpg», «png», «pdf», …
     * Неизвестный тип → «bin».
     */
    fun extensionForMime(mimeType: String?): String {
        return when ((mimeType ?: "").trim().lowercase(Locale.US)) {
            "image/jpeg", "image/jpg" -> "jpg"
            "image/png" -> "png"
            "image/gif" -> "gif"
            "image/webp" -> "webp"
            "image/bmp" -> "bmp"
            "image/heic", "image/heif" -> "heic"
            "application/pdf" -> "pdf"
            "text/plain" -> "txt"
            "application/zip" -> "zip"
            "video/mp4" -> "mp4"
            "audio/mpeg" -> "mp3"
            else -> {
                val sub = (mimeType ?: "").substringAfter('/', "")
                sub.takeIf { it.isNotBlank() && it.length <= 5 }?.lowercase(Locale.US) ?: "bin"
            }
        }
    }

    /**
     * Относительная папка сохранения: картинки — «Pictures/Martfon» (Галерея),
     * остальные файлы — «Downloads/Martfon» (Загрузки).
     *
     * Значения — обычные строки, чтобы функцию можно было проверять JVM-тестами
     * (без обращения к Android SDK).
     */
    fun relativeDirectoryFor(mimeType: String?): String =
        if (isImageMime(mimeType)) "Pictures/Martfon" else "Downloads/Martfon"

    /**
     * Имя файла для сохранения: берём исходное, а если расширения нет —
     * добавляем его по MIME-типу. Пустое имя → «file<.ext>».
     */
    fun fileNameOrDefault(fileName: String?, mimeType: String?): String {
        val clean = fileName?.trim()?.takeIf { it.isNotBlank() && it != "." }
        val ext = extensionForMime(mimeType)
        if (clean == null) return "file.$ext"
        return if (clean.contains('.')) clean else "$clean.$ext"
    }

    /**
     * Сохраняет вложение в память устройства, чтобы его было видно в системном
     * файловом менеджере («Загрузки») или в Галерее (для картинок).
     *
     * На Android 10+ (API 29+, а minSdk = 29) используется MediaStore — это не
     * требует разрешений и корректно индексируется системой. Для совместимости
     * оставлен запасной путь через [Environment.DIRECTORY_DOWNLOADS].
     *
     * Возвращает `true`, если файл успешно записан.
     */
    fun saveToDownloads(
        context: Context,
        bytes: ByteArray,
        fileName: String?,
        mimeType: String?
    ): Boolean {
        if (bytes.isEmpty()) return false
        val name = fileNameOrDefault(fileName, mimeType)
        val type = mimeType?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                saveViaMediaStore(context, bytes, name, type)
            } else {
                saveLegacy(bytes, name)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Не удалось сохранить вложение ($name)", e)
            false
        }
    }

    /** Запись через MediaStore (Android 10+) в «Загрузки»/«Галерею». */
    private fun saveViaMediaStore(
        context: Context,
        bytes: ByteArray,
        name: String,
        mimeType: String
    ): Boolean {
        val collection = if (isImageMime(mimeType)) {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        } else {
            MediaStore.Downloads.EXTERNAL_CONTENT_URI
        }
        val resolver = context.contentResolver

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativeDirectoryFor(mimeType))
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val uri = resolver.insert(collection, values) ?: return false
        resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return false

        // Снимаем флаг IS_PENDING — запись становится видимой системе.
        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return true
    }

    /** Запасной путь для старых версий: прямая запись в DIRECTORY_DOWNLOADS. */
    @Suppress("DEPRECATION")
    private fun saveLegacy(bytes: ByteArray, name: String): Boolean {
        val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (!dir.exists() && !dir.mkdirs()) return false
        File(dir, name).writeBytes(bytes)
        return true
    }
}
