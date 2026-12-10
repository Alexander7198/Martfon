package com.example.martfon.domain.presentation.viewmodels

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.martfon.data.network.dto.AddParticipantRequest
import com.example.martfon.data.network.dto.ChatDetailDto
import com.example.martfon.data.network.dto.UpdateChatRequest
import com.example.martfon.data.network.dto.UserDto
import com.example.martfon.data.network.retrofit.RetrofitInstance
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Состояние экрана информации о чате: подробности чата + участники с ролями,
 * а также админские операции (переименование, аватар, добавить/удалить участника).
 */
class ChatInfoViewModel : ViewModel() {

    private val api = RetrofitInstance.messageApi
    private var token: String? = null
    private var chatId: String? = null

    private val _detail = MutableStateFlow<ChatDetailDto?>(null)
    val detail: StateFlow<ChatDetailDto?> = _detail.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** Идёт загрузка аватарки (для индикатора прогресса). */
    private val _isUploading = MutableStateFlow(false)
    val isUploading: StateFlow<Boolean> = _isUploading.asStateFlow()

    /** Пользователи, которых ещё нет в чате (для диалога «Добавить участника»). */
    private val _candidates = MutableStateFlow<List<UserDto>>(emptyList())
    val candidates: StateFlow<List<UserDto>> = _candidates.asStateFlow()

    /** Пользователь успешно покинул чат (для навигации назад на главный экран). */
    private val _left = MutableStateFlow(false)
    val left: StateFlow<Boolean> = _left.asStateFlow()

    fun setAuthToken(authToken: String) { token = authToken }
    fun setChatId(id: String) { chatId = id }

    fun refresh() {
        val t = token ?: return
        val cid = chatId ?: return
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            try {
                val resp = api.getChatDetail("Bearer $t", cid)
                if (resp.isSuccessful) {
                    _detail.value = resp.body()
                } else {
                    _error.value = "Не удалось загрузить (${resp.code()})"
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Ошибка сети"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun updateTitle(newTitle: String) {
        val t = token ?: return
        val cid = chatId ?: return
        val title = newTitle.trim()
        if (title.isEmpty()) return
        viewModelScope.launch {
            try {
                val resp = api.updateChat("Bearer $t", cid, UpdateChatRequest(title))
                if (resp.isSuccessful) {
                    _detail.value = resp.body()
                } else {
                    _error.value = "Не удалось переименовать (${resp.code()})"
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Ошибка сети"
            }
        }
    }

    fun uploadAvatar(bytes: ByteArray, fileName: String, mimeType: String) {
        val t = token ?: return
        val cid = chatId ?: return
        if (bytes.isEmpty()) {
            _error.value = "Файл изображения пустой"
            return
        }
        viewModelScope.launch {
            _isUploading.value = true
            _error.value = null
            try {
                // 1. Сжимаем картинку: ≤512px по большей стороне, JPEG q85.
                //    Тяжёлое фото (несколько МБ) превращается в 40–80 КБ.
                val compressed = withContext(Dispatchers.Default) {
                    downscaleToJpeg(bytes, maxSize = 512, quality = 85)
                }
                val uploadBytes = compressed ?: bytes

                // 2. Нормализуем MIME и имя файла (имя может быть без расширения).
                val safeMime = if (compressed != null) "image/jpeg" else normalizeMime(mimeType)
                val ext = extForMime(safeMime)
                val baseName = fileName.substringBeforeLast('.', fileName)
                val safeName = "$baseName.$ext"

                Log.d(
                    "ChatAvatar",
                    "Отправка аватара: ${uploadBytes.size} байт (было ${bytes.size}), mime=$safeMime"
                )
                val part = MultipartBody.Part.createFormData(
                    "file", safeName, uploadBytes.toRequestBody(safeMime.toMediaType())
                )
                val resp = api.uploadChatAvatar("Bearer $t", cid, part)
                if (resp.isSuccessful) {
                    // Сразу подставляем новый URL (UI обновится мгновенно),
                    // затем освежаем полные детали чата с сервера.
                    resp.body()?.avatarUrl?.let { url ->
                        Log.d("ChatAvatar", "Аватар чата загружен: $url")
                        _detail.value = _detail.value?.copy(avatarUrl = url)
                    }
                    refresh()
                } else {
                    val body = try { resp.errorBody()?.string() } catch (_: Exception) { null }
                    Log.e("ChatAvatar", "Ошибка загрузки аватара: код=${resp.code()}, тело=$body")
                    _error.value = "Не удалось загрузить аватар (${resp.code()})" +
                        (if (!body.isNullOrBlank()) ": $body" else "")
                }
            } catch (e: Exception) {
                Log.e("ChatAvatar", "Исключение при загрузке аватара", e)
                _error.value = e.message ?: "Ошибка сети"
            } finally {
                _isUploading.value = false
            }
        }
    }

    /** Приводит MIME к конкретному значению картинки (jpeg/png, без звёздочки). */
    private fun normalizeMime(mimeType: String): String = when {
        mimeType.isBlank() -> "image/jpeg"
        '*' in mimeType || !mimeType.contains('/') -> "image/jpeg"
        else -> mimeType
    }

    /** Расширение файла для MIME-типа картинки. */
    private fun extForMime(mime: String): String = when (mime.lowercase()) {
        "image/png" -> "png"
        "image/jpeg", "image/jpg" -> "jpg"
        "image/gif" -> "gif"
        "image/webp" -> "webp"
        else -> "jpg"
    }

    /**
     * Уменьшает изображение до [maxSize] по большей стороне и сжимает в JPEG
     * с качеством [quality]. Возвращает null, если байты не являются картинкой.
     */
    private fun downscaleToJpeg(bytes: ByteArray, maxSize: Int, quality: Int): ByteArray? {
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
            Log.e("ChatAvatar", "Ошибка сжатия изображения", e)
            null
        }
    }

    fun loadCandidates() {
        val t = token ?: return
        viewModelScope.launch {
            try {
                val resp = api.getUsers("Bearer $t", null)
                if (resp.isSuccessful) {
                    val existing = _detail.value?.participants
                        ?.mapNotNull { it.firebaseUid }?.toSet() ?: emptySet()
                    _candidates.value = resp.body().orEmpty().filter { u ->
                        val uid = u.firebaseUid
                        uid != null && uid !in existing
                    }
                }
            } catch (_: Exception) {
                // нет сети — список кандидатов пуст
            }
        }
    }

    fun addParticipant(userId: String) {
        val t = token ?: return
        val cid = chatId ?: return
        viewModelScope.launch {
            try {
                val resp = api.addChatParticipant("Bearer $t", cid, AddParticipantRequest(userId))
                if (resp.isSuccessful) {
                    _detail.value = resp.body()
                    _candidates.value = _candidates.value.filterNot { it.firebaseUid == userId }
                } else {
                    _error.value = "Не удалось добавить (${resp.code()})"
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Ошибка сети"
            }
        }
    }

    fun removeParticipant(userId: String) {
        val t = token ?: return
        val cid = chatId ?: return
        viewModelScope.launch {
            try {
                val resp = api.removeChatParticipant("Bearer $t", cid, userId)
                if (resp.isSuccessful) {
                    _detail.value = resp.body()
                } else {
                    _error.value = "Не удалось удалить (${resp.code()})"
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Ошибка сети"
            }
        }
    }

    /**
     * Выход из группы: `POST /api/chats/<id>/leave`.
     *
     * Сервер удаляет текущего пользователя из участников (админ при выходе
     * передаёт права следующему участнику) и пишет системное сообщение. При
     * успехе выставляем флаг [left] — экран информации закроется и вернёт на
     * главный экран.
     */
    fun leaveChat() {
        val t = token ?: return
        val cid = chatId ?: return
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            try {
                val resp = api.leaveChat("Bearer $t", cid)
                if (resp.isSuccessful) {
                    _left.value = true
                } else {
                    val body = try { resp.errorBody()?.string() } catch (_: Exception) { null }
                    _error.value = "Не удалось выйти (${resp.code()})" +
                        (if (!body.isNullOrBlank()) ": $body" else "")
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Ошибка сети"
            } finally {
                _isLoading.value = false
            }
        }
    }
}
