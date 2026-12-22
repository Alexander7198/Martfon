package com.example.martfon.domain.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.martfon.data.network.dto.SessionDto
import com.example.martfon.data.repository.ApiResult
import com.example.martfon.data.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Состояние экрана «Устройства и безопасность» (Step 5.2): активные сессии
 * (`GET /api/sessions`) с завершением устройств и установка/смена облачного
 * пароля 2FA (`POST /api/auth/2fa`).
 *
 * Ответ `403` (новая сессия на 24-часовом карантине) приходит уже готовым
 * сообщением сервера и выводится пользователю без изменений.
 */
class SecurityViewModel : ViewModel() {

    private val repository = AuthRepository()
    private var token: String? = null

    private val _sessions = MutableStateFlow<List<SessionDto>>(emptyList())
    val sessions: StateFlow<List<SessionDto>> = _sessions.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isSaving2fa = MutableStateFlow(false)
    val isSaving2fa: StateFlow<Boolean> = _isSaving2fa.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** Короткое сообщение об успехе (Toast). */
    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status.asStateFlow()

    fun setAuthToken(authToken: String) {
        token = authToken
    }

    fun clearError() {
        _error.value = null
    }

    fun consumeStatus() {
        _status.value = null
    }

    /** Загружает список активных сессий. */
    fun load() {
        val t = token ?: return
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            when (val r = repository.getSessions("Bearer $t")) {
                is ApiResult.Ok -> _sessions.value = r.value.sessions
                is ApiResult.Error -> _error.value = r.message
            }
            _isLoading.value = false
        }
    }

    /** Завершает конкретную сессию по id. */
    fun terminateSession(sessionId: String) {
        val t = token ?: return
        viewModelScope.launch {
            when (val r = repository.terminateSession("Bearer $t", sessionId)) {
                is ApiResult.Ok -> {
                    _status.value = "Сеанс завершён"
                    load()
                }
                is ApiResult.Error -> _error.value = r.message
            }
        }
    }

    /** Завершает все прочие сессии, сохраняя текущую. */
    fun terminateOthers() {
        val t = token ?: return
        viewModelScope.launch {
            when (val r = repository.terminateOtherSessions("Bearer $t")) {
                is ApiResult.Ok -> {
                    val count = r.value.revokedCount ?: 0
                    _status.value = if (count > 0) "Завершено сеансов: $count"
                    else "Других активных сеансов нет"
                    load()
                }
                is ApiResult.Error -> _error.value = r.message
            }
        }
    }

    /** Устанавливает/меняет облачный пароль 2FA и recovery-email. */
    fun setTwoFactor(password: String, recoveryEmail: String?) {
        val t = token ?: return
        if (password.trim().length < 4) {
            _error.value = "Пароль слишком короткий (минимум 4 символа)"
            return
        }
        viewModelScope.launch {
            _isSaving2fa.value = true
            _error.value = null
            when (val r = repository.set2fa("Bearer $t", password.trim(), recoveryEmail)) {
                is ApiResult.Ok -> _status.value = "Облачный пароль сохранён"
                is ApiResult.Error -> _error.value = r.message
            }
            _isSaving2fa.value = false
        }
    }
}
