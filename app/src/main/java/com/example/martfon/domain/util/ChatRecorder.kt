package com.example.martfon.domain.util

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.core.content.ContextCompat
import java.io.File

/**
 * Режим круглой кнопки записи в нижней панели ввода.
 *  - [Voice] — голосовое сообщение (микрофон);
 *  - [Video] — видеосообщение-кружочек (камера).
 */
enum class RecordMode { Voice, Video }

/**
 * Запись голосового сообщения через [MediaRecorder] (формат `.m4a` / AAC).
 *
 * Файлы складываются во внутренний кэш (`cacheDir/voice`). Максимальная
 * длительность задаётся через [MediaRecorder.setMaxDuration]; фактическую
 * длительность возвращает [stop] (в секундах).
 */
class AudioRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startedAt = 0L

    val isRecording: Boolean get() = recorder != null

    /** Начинает запись. Возвращает созданный файл или `null` при ошибке. */
    fun start(maxDurationMs: Int = MediaUtils.MAX_RECORDING_SECONDS * 1000): File? {
        cancel()
        return try {
            val dir = File(context.cacheDir, "voice").apply { mkdirs() }
            val file = File(dir, "voice_${System.currentTimeMillis()}.m4a")

            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(96_000)
                setAudioSamplingRate(44_100)
                setMaxDuration(maxDurationMs)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = mr
            outputFile = file
            startedAt = System.currentTimeMillis()
            file
        } catch (e: Exception) {
            Log.e(TAG, "Не удалось начать запись аудио", e)
            recorder = null
            outputFile = null
            null
        }
    }

    /**
     * Останавливает запись. Возвращает пару «файл + длительность (сек)» или
     * `null`, если запись не велась либо файл пустой.
     */
    fun stop(): Pair<File, Int>? {
        val mr = recorder ?: return null
        val file = outputFile
        val seconds = ((System.currentTimeMillis() - startedAt) / 1000L).toInt().coerceAtLeast(0)
        recorder = null
        outputFile = null
        return try {
            mr.stop()
            mr.release()
            if (file != null && file.exists() && file.length() > 0) {
                file to seconds
            } else {
                file?.delete()
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка остановки записи аудио", e)
            runCatching { mr.release() }
            runCatching { file?.delete() }
            null
        }
    }

    /** Отменяет запись и удаляет файл. */
    fun cancel() {
        val mr = recorder ?: return
        recorder = null
        val file = outputFile
        outputFile = null
        runCatching { mr.stop() }
        runCatching { mr.release() }
        runCatching { file?.delete() }
    }

    private companion object {
        const val TAG = "ChatRecorder"
    }
}

/**
 * Запись видеосообщения-кружочка через CameraX [Recorder] (формат `.mp4`).
 *
 * [buildUseCase] создаёт [VideoCapture], который затем привязывается к
 * жизненному циклу вместе с [androidx.camera.core.Preview]. Файлы — во
 * внутреннем кэше (`cacheDir/videonote`).
 */
class VideoNoteRecorder(private val context: Context) {
    private var activeRecording: Recording? = null
    private var outputFile: File? = null
    private var startedAt = 0L

    /**
     * Итог последней финализации: `true`, если CameraX сообщил об ошибке
     * ([VideoRecordEvent.Finalize.hasError]). В этом случае файл нельзя
     * отправлять — он удаляется, а [stop] вернёт `null`.
     */
    @Volatile
    private var lastFinalizeError = false

    val isRecording: Boolean get() = activeRecording != null

    /** Создаёт [VideoCapture] с [Recorder] (поток SD, при недоступности — выше/ниже). */
    fun buildUseCase(): VideoCapture<Recorder> {
        val recorder = Recorder.Builder()
            .setQualitySelector(
                QualitySelector.from(
                    Quality.SD,
                    FallbackStrategy.higherQualityOrLowerThan(Quality.SD)
                )
            )
            .build()
        return VideoCapture.withOutput(recorder)
    }

    /**
     * Начинает запись с автоматической остановкой на [MediaUtils.MAX_RECORDING_SECONDS].
     * Возвращает `true`, если запись стартовала.
     */
    fun start(
        videoCapture: VideoCapture<Recorder>,
        onFinalize: (() -> Unit)? = null
    ): Boolean {
        if (activeRecording != null) return true
        lastFinalizeError = false
        return try {
            val dir = File(context.cacheDir, "videonote").apply { mkdirs() }
            val file = File(dir, "vn_${System.currentTimeMillis()}.mp4")

            val options = FileOutputOptions.Builder(file)
                .setDurationLimitMillis(MediaUtils.MAX_RECORDING_SECONDS * 1000L)
                .build()

            // Звук включаем только при выданном разрешении RECORD_AUDIO: иначе
            // `withAudioEnabled()` бросил бы SecurityException, а видео-кружочек
            // всё равно пишется без звука.
            val pending = videoCapture.output.prepareRecording(context, options)
            val prepared = if (hasAudioPermission()) pending.withAudioEnabled() else pending

            val recording = prepared.start(ContextCompat.getMainExecutor(context)) { event ->
                if (event is VideoRecordEvent.Finalize) {
                    // Ошибка финализации (нет поверхности, камера оторвана при
                    // смене объектива и т.п.): помечаем и удаляем битый файл,
                    // чтобы в чат не ушёл «пустой» ролик.
                    if (event.hasError()) {
                        lastFinalizeError = true
                        Log.e(TAG, "Запись видео завершилась с ошибкой: ${event.error}")
                        runCatching { file.delete() }
                    }
                    onFinalize?.invoke()
                }
            }

            activeRecording = recording
            outputFile = file
            startedAt = System.currentTimeMillis()
            true
        } catch (e: Exception) {
            Log.e(TAG, "Не удалось начать запись видео", e)
            activeRecording = null
            outputFile = null
            false
        }
    }

    /**
     * Останавливает запись. Возвращает пару «файл + длительность (сек)» или
     * `null`, если запись не велась либо файл пустой.
     */
    fun stop(): Pair<File, Int>? {
        val recording = activeRecording ?: return null
        activeRecording = null
        val file = outputFile
        outputFile = null
        val elapsedMs = System.currentTimeMillis() - startedAt
        val seconds = (elapsedMs / 1000L).toInt()
        return try {
            recording.stop()
            recording.close()
            // Слишком короткая запись (< 1 c) или ошибка финализации — файл не
            // отправляем и удаляем, чтобы в чат не ушёл битый/пустой ролик.
            if (elapsedMs < MIN_RECORDING_MS || lastFinalizeError) {
                runCatching { file?.delete() }
                return null
            }
            if (file != null && file.exists() && file.length() > 0) {
                file to seconds.coerceAtLeast(1)
            } else {
                runCatching { file?.delete() }
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка остановки записи видео (возможно, уже финализирована)", e)
            runCatching { recording.close() }
            // Запись могла быть остановлена лимитом длительности (01:00) — если
            // файл валиден и это не была ошибка, отдаём его.
            if (!lastFinalizeError && elapsedMs >= MIN_RECORDING_MS &&
                file != null && file.exists() && file.length() > 0
            ) {
                file to seconds.coerceAtLeast(1)
            } else {
                runCatching { file?.delete() }
                null
            }
        }
    }

    /** Отменяет запись и удаляет файл. */
    fun cancel() {
        val recording = activeRecording ?: return
        activeRecording = null
        val file = outputFile
        outputFile = null
        runCatching { recording.stop() }
        runCatching { recording.close() }
        runCatching { file?.delete() }
    }

    /** Выдано ли разрешение на запись звука (иначе видео пишется без звука). */
    private fun hasAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.RECORD_AUDIO
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED

    private companion object {
        const val TAG = "ChatRecorder"

        /** Минимальная длительность видео-кружочка (мс): короче — считаем недействительной. */
        const val MIN_RECORDING_MS = 1000L
    }
}

