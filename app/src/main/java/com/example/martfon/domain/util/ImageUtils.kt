package com.example.martfon.domain.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Сжатие изображений перед отправкой вложением в чат.
 *
 * Тот же подход, что и при загрузке аватарки группы ([ChatInfoViewModel]):
 * уменьшаем по большей стороне и пережимаем в JPEG. Для фото в чате берём
 * более щедрые параметры (до [DEFAULT_MAX_SIZE] px, качество [DEFAULT_QUALITY]),
 * чтобы картинка оставалась детализированной, но не «весила» несколько МБ.
 */
object ImageUtils {
    private const val TAG = "ChatMedia"

    /** Максимальная сторона превью-фото в чате. */
    const val DEFAULT_MAX_SIZE = 1600

    /** Качество JPEG при сжатии фото в чате. */
    const val DEFAULT_QUALITY = 85

    /**
     * Уменьшает изображение до [maxSize] по большей стороне и сжимает в JPEG
     * с качеством [quality]. Возвращает `null`, если байты не являются картинкой
     * или декодировать их не удалось (тогда вызывающий отправит оригинал).
     */
    fun downscaleToJpeg(
        bytes: ByteArray,
        maxSize: Int = DEFAULT_MAX_SIZE,
        quality: Int = DEFAULT_QUALITY
    ): ByteArray? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            // Предварительное уменьшение степенью двойки (экономия памяти).
            var sample = 1
            val larger = max(bounds.outWidth, bounds.outHeight)
            while (larger / (sample * 2) >= maxSize) sample *= 2

            val decoded = BitmapFactory.decodeByteArray(
                bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }
            ) ?: return null

            val scale = maxSize.toFloat() / max(decoded.width, decoded.height)
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).roundToInt().coerceAtLeast(1),
                    (decoded.height * scale).roundToInt().coerceAtLeast(1),
                    true
                )
            } else {
                decoded
            }

            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            if (scaled !== decoded) scaled.recycle()
            decoded.recycle()
            out.toByteArray()
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка сжатия изображения", e)
            null
        }
    }
}
