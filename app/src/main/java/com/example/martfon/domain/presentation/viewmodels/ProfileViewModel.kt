package com.example.martfon.domain.presentation.viewmodels

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.martfon.data.local.SavedAccount
import com.example.martfon.data.local.TokenStorage
import com.example.martfon.data.network.dto.ProfileUpdateRequest
import com.example.martfon.data.network.dto.UserDto
import com.example.martfon.data.network.retrofit.RetrofitInstance
import com.example.martfon.domain.util.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Состояние экрана «Профиль» (Этап 3): данные текущего пользователя, смена
 * личного имени/«О себе» и загрузка личного аватара.
 *
 * Работает через бэкенд (`GET/PATCH /api/users/me`, `POST /api/users/me/avatar`).
 * Аватар перед отправкой сжимается в JPEG (≤512px) — как и аватар группы.
 */
class ProfileViewModel(app: Application) : AndroidViewModel(app) {

    private val api = RetrofitInstance.messageApi
    private val tokenStorage = TokenStorage.get(app)
    private var token: String? = null

    private val _profile = MutableStateFlow<UserDto?>(null)
    val profile: StateFlow<UserDto?> = _profile.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isUploading = MutableStateFlow(false)
    val isUploading: StateFlow<Boolean> = _isUploading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** Короткое сообщение об успехе (для Snackbar/Toast). */
    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status.asStateFlow()

    // ===== Мультиаккаунт (Step 5.3) =====

    private val _accounts = MutableStateFlow<List<SavedAccount>>(emptyList())
    val accounts: StateFlow<List<SavedAccount>> = _accounts.asStateFlow()

    private val _activeUid = MutableStateFlow<String?>(null)
    val activeUid: StateFlow<String?> = _activeUid.asStateFlow()

    /** Максимум сохранённых аккаунтов на устройстве (для кнопки «Добавить»). */
    val maxAccounts: Int get() = TokenStorage.MAX_ACCOUNTS

    /** Перечитывает список сохранённых аккаунтов и активный uid из TokenStorage. */
    fun refreshAccounts() {
        _accounts.value = tokenStorage.getSavedAccounts()
        _activeUid.value = tokenStorage.activeUid
    }

    /** Мгновенно переключает активный аккаунт. `true`, если аккаунт найден. */
    fun switchAccount(uid: String): Boolean {
        val ok = tokenStorage.switchAccount(uid)
        if (ok) {
            _activeUid.value = tokenStorage.activeUid
            _accounts.value = tokenStorage.getSavedAccounts()
        }
        return ok
    }

    fun setAuthToken(authToken: String) {
        // Смена аккаунта: не показываем данные прошлого пользователя.
        if (authToken != token) _profile.value = null
        token = authToken
    }

    fun consumeStatus() {
        _status.value = null
    }

    fun clearError() {
        _error.value = null
    }

    /** Загружает профиль текущего пользователя (`GET /api/users/me`). */
    fun refresh() {
        val t = token ?: return
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            try {
                val resp = api.getMyProfile("Bearer $t")
                if (resp.isSuccessful) {
                    _profile.value = resp.body()
                } else {
                    _error.value = "Не удалось загрузить профиль (${resp.code()})"
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Ошибка сети"
            } finally {
                _isLoading.value = false
            }
        }
    }

    /** Сохраняет имя и «О себе» (`PATCH /api/users/me`). */
    fun updateProfile(name: String, bio: String) {
        val t = token ?: return
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            _error.value = "Имя не может быть пустым"
            return
        }
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            try {
                val resp = api.updateMyProfile(
                    "Bearer $t",
                    ProfileUpdateRequest(displayName = cleanName, bio = bio.trim())
                )
                if (resp.isSuccessful) {
                    resp.body()?.let { _profile.value = it }
                    _status.value = "Профиль сохранён"
                } else {
                    _error.value = "Не удалось сохранить (${resp.code()})"
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Ошибка сети"
            } finally {
                _isLoading.value = false
            }
        }
    }

    /** Загружает личный аватар (`POST /api/users/me/avatar`). */
    fun uploadAvatar(bytes: ByteArray, fileName: String, mimeType: String) {
        val t = token ?: return
        if (bytes.isEmpty()) {
            _error.value = "Файл изображения пустой"
            return
        }
        viewModelScope.launch {
            _isUploading.value = true
            _error.value = null
            try {
                // Сжимаем до ≤512px, JPEG q85 — лёгкий файл (десятки КБ).
                val compressed = withContext(Dispatchers.Default) {
                    ImageUtils.downscaleToJpeg(bytes, maxSize = 512, quality = 85)
                }
                val uploadBytes = compressed ?: bytes
                Log.d(
                    "UserProfile",
                    "Отправка аватара: ${uploadBytes.size} байт (было ${bytes.size})"
                )
                val part = MultipartBody.Part.createFormData(
                    "file", "avatar.jpg", uploadBytes.toRequestBody("image/jpeg".toMediaType())
                )
                val resp = api.uploadMyAvatar("Bearer $t", part)
                if (resp.isSuccessful) {
                    resp.body()?.let { _profile.value = it }
                    _status.value = "Аватар обновлён"
                } else {
                    _error.value = "Не удалось загрузить аватар (${resp.code()})"
                }
            } catch (e: Exception) {
                Log.e("UserProfile", "Ошибка загрузки аватара", e)
                _error.value = e.message ?: "Ошибка сети"
            } finally {
                _isUploading.value = false
            }
        }
    }
}
