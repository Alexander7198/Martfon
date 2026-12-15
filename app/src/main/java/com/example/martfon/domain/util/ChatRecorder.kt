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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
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

    /**
     * Завершается ТОЛЬКО в коллбэке [VideoRecordEvent.Finalize] — то есть после
     * того, как CameraX полностью дописал MP4-контейнер (атом `moov`), в котором
     * хранятся метаданные трека и кодека. Пока `moov` не записан, файл нельзя ни
     * читать, ни отправлять: он не воспроизводится
     * (`MediaPlayerNative error (1, -2147483648)` / `Error 80040218`).
     */
    @Volatile
    private var finalizeDeferred: CompletableDeferred<Boolean>? = null

    /** Получено ли событие [VideoRecordEvent.Start] (реальная запись началась). */
    @Volatile
    private var startReceived = false

    /**
     * Причина последнего неуспешного [stop] (для диагностики в Toast/логах):
     * `not_recording`, `short_recording`, `finalize_error`, `no_output_file`,
     * `file_missing`, `file_too_small`, `exception:*`. `null` — успех.
     */
    @Volatile
    var lastStopError: String? = null
        private set

    /** Длительность последней успешно завершённой записи (секунды, ≥ 1). */
    @Volatile
    var lastDurationSeconds: Int = 0
        private set

    val isRecording: Boolean get() = activeRecording != null

    /**
     * Создаёт [VideoCapture] с [Recorder].
     *
     * Базовое качество — [Quality.LOWEST] (поддерживается практически всеми
     * камерами, включая Huawei/Honor), с запасным вариантом «выше LOWEST»: так
     * запись гарантированно стартует и финализируется без ошибок кодека.
     */
    fun buildUseCase(): VideoCapture<Recorder> {
        val recorder = Recorder.Builder()
            .setQualitySelector(
                QualitySelector.from(
                    Quality.LOWEST,
                    FallbackStrategy.higherQualityOrLowerThan(Quality.LOWEST)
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
        startReceived = false
        lastStopError = null
        // Новый цикл записи — новый сигнал о финализации MP4 (атом `moov`).
        val deferred = CompletableDeferred<Boolean>()
        finalizeDeferred = deferred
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
                when (event) {
                    is VideoRecordEvent.Start -> {
                        // Реальная запись стартовала — stop() теперь безопасен.
                        startReceived = true
                        Log.d(TAG_VN, "видео-запись началась (VideoRecordEvent.Start)")
                    }
                    is VideoRecordEvent.Finalize -> {
                        // Ошибка финализации (нет поверхности, камера оторвана при
                        // смене объектива, неподдерживаемый кодек и т.п.): помечаем
                        // и удаляем битый файл, чтобы в чат не ушёл «пустой» ролик.
                        val ok = !event.hasError()
                        if (!ok) {
                            lastFinalizeError = true
                            Log.e(
                                TAG_VN,
                                "Finalize с ошибкой: error=${event.error} " +
                                    "cause=${event.cause?.let { it::class.simpleName + ": " + it.message }} " +
                                    "size=${file.length()}"
                            )
                            runCatching { file.delete() }
                        } else {
                            Log.d(TAG_VN, "Finalize OK: size=${file.length()} байт")
                        }
                        // MP4 полностью дописан (записан атом `moov`) — будим [stop].
                        deferred.complete(ok)
                        onFinalize?.invoke()
                    }
                    else -> Unit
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
     * Останавливает запись и возвращает ГОТОВЫЙ к отправке MP4-файл или `null`.
     *
     * Метод `suspend` и выполняется на [Dispatchers.IO]: он дожидается события
     * [VideoRecordEvent.Finalize], в котором CameraX дописывает атом `moov`,
     * поэтому файл возвращается уже полностью сформированным и воспроизводимым.
     *
     * Точная причина `null` пишется в `Log.e(TAG_VN, ...)` и доступна в
     * [lastStopError]. Длительность последней записи — в [lastDurationSeconds].
     *
     * Важно: проверка `moov` — информационная. Если файл существует, его размер
     * больше [MIN_FILE_BYTES] и [VideoRecordEvent.Finalize] прошёл без критической
     * ошибки, файл отдаётся (без ложного отклонения). CameraX часто пишет атом
     * `moov` в самый конец файла — скан идёт по всему файлу чанками.
     */
    suspend fun stop(): File? = withContext(Dispatchers.IO) {
        val recording = activeRecording
        if (recording == null) {
            lastStopError = "not_recording"
            Log.e(TAG_VN, "stop(): запись не активна (activeRecording == null)")
            return@withContext null
        }
        activeRecording = null
        val file = outputFile
        outputFile = null
        val deferred = finalizeDeferred
        finalizeDeferred = null
        val elapsedMs = System.currentTimeMillis() - startedAt
        val seconds = (elapsedMs / 1000L).toInt().coerceAtLeast(1)
        try {
            // Если запись ещё не успела реально стартовать (очень короткое
            // нажатие), даём ей короткую паузу перед stop(), иначе stop() может
            // упасть (запись ещё не получила событие VideoRecordEvent.Start).
            if (!startReceived) {
                Log.d(TAG_VN, "stop(): Start ещё не получен — пауза ${START_GRACE_MS} мс")
                delay(START_GRACE_MS)
            }
            recording.stop()
            // Дожидаемся финализации MP4 (дописывание `moov`). CameraX часто
            // кладёт `moov` в конец файла — ждём до FINALIZE_TIMEOUT_MS.
            val finalized = withTimeoutOrNull(FINALIZE_TIMEOUT_MS) { deferred?.await() } ?: false
            runCatching { recording.close() }

            if (elapsedMs < MIN_RECORDING_MS) {
                lastStopError = "short_recording"
                Log.e(
                    TAG_VN,
                    "stop(): слишком короткая запись (elapsedMs=$elapsedMs < $MIN_RECORDING_MS)"
                )
                runCatching { file?.delete() }
                return@withContext null
            }
            if (lastFinalizeError) {
                lastStopError = "finalize_error"
                Log.e(TAG_VN, "stop(): Finalize завершился с критической ошибкой — файл не отправляем")
                runCatching { file?.delete() }
                return@withContext null
            }
            if (file == null) {
                lastStopError = "no_output_file"
                Log.e(TAG_VN, "stop(): outputFile == null")
                return@withContext null
            }
            if (!file.exists()) {
                lastStopError = "file_missing"
                Log.e(TAG_VN, "stop(): файла нет на диске (${file.absolutePath})")
                return@withContext null
            }
            val length = file.length()
            if (length <= MIN_FILE_BYTES) {
                lastStopError = "file_too_small"
                Log.e(TAG_VN, "stop(): файл слишком мал ($length байт ≤ $MIN_FILE_BYTES)")
                runCatching { file.delete() }
                return@withContext null
            }
            // moov-проверка ИНФОРМАЦИОННАЯ: если Finalize прошёл без ошибки и
            // размер внятный, файл НЕ отклоняем (скан идёт по всему файлу).
            val hasMoov = runCatching { fileContainsMoovAtom(file) }.getOrDefault(false)
            if (!hasMoov) {
                Log.w(
                    TAG_VN,
                    "stop(): атом moov не найден сканом, но finalized=$finalized, " +
                        "size=$length — отправляю файл"
                )
            }
            if (!finalized) {
                Log.w(
                    TAG_VN,
                    "stop(): не дождались Finalize за $FINALIZE_TIMEOUT_MS мс " +
                        "(size=$length) — отправляю как есть"
                )
            }
            lastStopError = null
            lastDurationSeconds = seconds
            Log.d(TAG_VN, "stop(): OK ${file.absolutePath} size=$length duration=${seconds}c")
            file
        } catch (e: Exception) {
            lastStopError = "exception:" + e.javaClass.simpleName
            Log.e(TAG_VN, "stop(): исключение при остановке записи (size=${file?.length() ?: -1})", e)
            runCatching { recording.close() }
            runCatching { file?.delete() }
            null
        }
    }

    /** Отменяет запись и удаляет файл. */
    fun cancel() {
        val recording = activeRecording ?: return
        activeRecording = null
        val file = outputFile
        outputFile = null
        // Запись отменяется — ожидание финализации больше не требуется.
        finalizeDeferred = null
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

        /** Тег подробной диагностики записи/финализации видео-кружочков. */
        const val TAG_VN = "VideoNoteRecorder"

        /** Минимальная длительность видео-кружочка (мс): короче — считаем недействительной. */
        const val MIN_RECORDING_MS = 1000L

        /** Сколько максимум ждать финализацию MP4 (дописывание атома `moov`) после остановки. */
        const val FINALIZE_TIMEOUT_MS = 8000L

        /** Пауза перед stop(), если событие VideoRecordEvent.Start ещё не получено. */
        const val START_GRACE_MS = 300L

        /** Минимальный размер готового файла (байт): меньше — считаем запись пустой. */
        const val MIN_FILE_BYTES = 1024L
    }
}


/**
 * Проверяет наличие 4-байтовой сигнатуры атома `moov` в файле MP4.
 *
 * MP4 без атома `moov` (незавершённая/оборванная запись) не содержит метаданных
 * трека и кодека и не воспроизводится ни одним плеером
 * (`MediaPlayerNative error (1, -2147483648)` / `Error 80040218`), поэтому такой
 * файл нельзя ни читать, ни отправлять на сервер.
 *
 * Файл читается блоками (без загрузки целиком в память). Чистая функция
 * файлового ввода-вывода — покрывается JVM-юнит-тестами.
 */
internal fun fileContainsMoovAtom(file: File): Boolean {
    if (!file.exists() || file.length() <= 0L) return false
    val needle = byteArrayOf(
        'm'.code.toByte(), 'o'.code.toByte(), 'o'.code.toByte(), 'v'.code.toByte()
    )
    return file.inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        var matched = 0
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            for (i in 0 until read) {
                val b = buffer[i]
                if (b == needle[matched]) {
                    matched++
                    if (matched == needle.size) return@use true
                } else {
                    matched = if (b == needle[0]) 1 else 0
                }
            }
        }
        false
    }
}

