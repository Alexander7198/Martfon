package com.example.martfon.domain.presentation.viewmodels

import android.app.Application
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.martfon.data.local.SavedAccount
import com.example.martfon.data.local.TokenStorage
import com.example.martfon.data.network.JwtUtils
import com.example.martfon.data.network.dto.AuthResultResponse
import com.example.martfon.data.network.dto.RequestCodeResponse
import com.example.martfon.data.repository.ApiResult
import com.example.martfon.data.repository.AuthRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Шаги боевого экрана входа (Step 5.2). */
enum class AuthStep {
    /** Ввод телефона/Email и запрос кода. */
    IDENTIFIER,
    /** Ввод 6-значного кода. */
    CODE,
    /** Ввод облачного пароля (2FA) либо сброс по recovery-email. */
    TWO_FA,
    /** Ввод имени нового пользователя (`display_name`). */
    NAME
}

/** Единое состояние экрана входа. */
data class AuthUiState(
    val step: AuthStep = AuthStep.IDENTIFIER,
    val isLoading: Boolean = false,
    val error: String? = null,
    val notice: String? = null,
    val identifier: String = "",
    val channel: String? = null,
    /** Обратный отсчёт срока действия кода (180 → 0). */
    val codeExpiresIn: Int = 0,
    /** Обратный отсчёт до повторной отправки (60 → 0). */
    val resendAfter: Int = 0,
    /** Код для отладки (показывается кликабельным чипом). */
    val devCode: String? = null,
    /** Активная блокировка анти-брутфорса (429): секунды до разблокировки. */
    val lockRemaining: Int = 0,
    // --- Сброс 2FA (recovery) ---
    val recoveryMode: Boolean = false,
    val recoverySent: Boolean = false,
    val recoveryEmail: String? = null,
    val recoveryRemaining: Int = 0,
    val recoveryDevCode: String? = null
)

/**
 * ViewModel боевого экрана входа/регистрации (Step 5.2).
 *
 * Реализует трёхшаговый флоу: телефон/Email → 6-значный код → (облачный пароль
 * 2FA либо имя нового пользователя). JWT-токен сохраняется в защищённое
 * хранилище [TokenStorage]; наружу отдаётся событие [loggedIn].
 */
class AuthViewModel(app: Application) : AndroidViewModel(app) {

    private val repository = AuthRepository()
    private val tokenStorage = TokenStorage.get(app)

    /** Имя устройства для сервера: `"<MANUFACTURER> <MODEL>"`. */
    private val deviceName: String =
        "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "Android" }

    private val _state = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    private val _loggedIn = MutableStateFlow(false)
    val loggedIn: StateFlow<Boolean> = _loggedIn.asStateFlow()

    // Токены, «зажатые» между шагами.
    private var pendingTempToken: String? = null   // между шагом 2FA (temp_token)
    private var pendingToken: String? = null       // JWT, ожидающий ввода имени
    private var pendingUid: String? = null

    private var codeTimerJob: Job? = null
    private var resendTimerJob: Job? = null
    private var lockTimerJob: Job? = null
    private var recoveryTimerJob: Job? = null

    // ================= Шаг 1: телефон/Email =================

    /** Запрашивает код на телефон/Email (`POST /api/auth/request-code`). */
    fun requestCode(rawIdentifier: String) {
        val identifier = rawIdentifier.trim()
        if (identifier.isEmpty()) {
            _state.update { it.copy(error = "Введите телефон или Email") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, notice = null) }
            when (val r = repository.requestCode(identifier)) {
                is ApiResult.Ok -> applyCodeSent(r.value.identifier ?: identifier, r.value.channel, r.value)
                is ApiResult.Error -> applyStepError(r)
            }
        }
    }

    /** Повторная отправка кода (доступна, когда [AuthUiState.resendAfter] == 0). */
    fun resendCode() {
        if (_state.value.resendAfter > 0 || _state.value.isLoading) return
        val identifier = _state.value.identifier
        if (identifier.isBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, notice = null) }
            when (val r = repository.requestCode(identifier)) {
                is ApiResult.Ok -> applyCodeSent(identifier, r.value.channel, r.value, resent = true)
                is ApiResult.Error -> applyStepError(r)
            }
        }
    }
    // ================= Шаг 2: 6-значный код =================

    /** Проверяет код (`POST /api/auth/verify-code`). */
    fun verifyCode(code: String) {
        val clean = code.trim()
        if (clean.length != 6) {
            _state.update { it.copy(error = "Введите 6-значный код") }
            return
        }
        val identifier = _state.value.identifier
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, notice = null) }
            when (val r = repository.verifyCode(identifier, clean, deviceName)) {
                is ApiResult.Ok -> {
                    cancelCodeTimers()
                    handleAuthSuccess(r.value)
                }
                is ApiResult.Error -> applyStepError(r)
            }
        }
    }

    // ================= Шаг 3: облачный пароль 2FA =================

    /** Проверяет облачный пароль (`POST /api/auth/verify-2fa`). */
    fun verify2fa(password: String) {
        val temp = pendingTempToken
        if (temp.isNullOrBlank()) {
            _state.update { it.copy(error = "Сессия 2FA истекла. Запросите код заново.") }
            return
        }
        if (password.isBlank()) {
            _state.update { it.copy(error = "Введите облачный пароль") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, notice = null) }
            when (val r = repository.verify2fa(temp, password, deviceName)) {
                is ApiResult.Ok -> {
                    cancelCodeTimers()
                    handleAuthSuccess(r.value)
                }
                is ApiResult.Error -> applyStepError(r)
            }
        }
    }

    /** Запрос кода восстановления на резервный Email (`POST /api/auth/2fa/recover`). */
    fun startRecovery() {
        val identifier = _state.value.identifier
        viewModelScope.launch {
            _state.update {
                it.copy(isLoading = true, error = null, notice = null, recoveryMode = true)
            }
            when (val r = repository.recover2fa(identifier, null, null)) {
                is ApiResult.Ok -> {
                    val v = r.value
                    val expires = v.expiresIn ?: 180
                    _state.update {
                        it.copy(
                            isLoading = false,
                            recoveryMode = true,
                            recoverySent = true,
                            recoveryEmail = v.recoveryEmail,
                            recoveryDevCode = v.devCode,
                            recoveryRemaining = expires,
                            notice = "Код отправлен на резервный Email"
                        )
                    }
                    startRecoveryTimer(expires)
                }
                is ApiResult.Error -> {
                    val locked = r.code == 429
                    _state.update {
                        it.copy(
                            isLoading = false,
                            error = r.message,
                            recoveryMode = false,
                            lockRemaining = if (locked) (r.retryAfterSec ?: 60) else 0
                        )
                    }
                    if (locked) startLockTimer(r.retryAfterSec ?: 60)
                }
            }
        }
    }

    /** Подтверждает сброс 2FA кодом с recovery-email (аккаунт/чаты/группы целы). */
    fun submitRecoveryCode(code: String) {
        val clean = code.trim()
        if (clean.length != 6) {
            _state.update { it.copy(error = "Введите код из письма (6 цифр)") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, notice = null) }
            when (val r = repository.recover2fa(
                identifier = _state.value.identifier,
                recoveryEmail = _state.value.recoveryEmail,
                code = clean
            )) {
                is ApiResult.Ok -> {
                    recoveryTimerJob?.cancel()
                    _state.update {
                        it.copy(
                            isLoading = false,
                            step = AuthStep.IDENTIFIER,
                            recoveryMode = false,
                            recoverySent = false,
                            recoveryDevCode = null,
                            recoveryRemaining = 0,
                            codeExpiresIn = 0,
                            resendAfter = 0,
                            devCode = null,
                            error = null,
                            notice = "Облачный пароль сброшен. Войдите заново по коду."
                        )
                    }
                }
                is ApiResult.Error -> applyStepError(r)
            }
        }
    }

    /** Закрывает форму восстановления и возвращает к вводу облачного пароля. */
    fun cancelRecovery() {
        recoveryTimerJob?.cancel()
        _state.update {
            it.copy(
                recoveryMode = false,
                recoverySent = false,
                recoveryDevCode = null,
                recoveryRemaining = 0,
                error = null
            )
        }
    }

    // ================= Имя нового пользователя =================

    /** Сохраняет имя нового пользователя и завершает вход (`PATCH /api/users/me`). */
    fun submitName(name: String) {
        val token = pendingToken
        if (token.isNullOrBlank()) {
            _state.update { it.copy(error = "Сессия истекла. Войдите заново.") }
            return
        }
        val clean = name.trim()
        if (clean.isEmpty()) {
            _state.update { it.copy(error = "Имя не может быть пустым") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            // Имя сохраняем через PATCH; при сбое сети всё равно входим —
            // пользователь сможет сменить имя позже в профиле.
            val updated = repository.updateDisplayName(token, clean)
            val identifier = _state.value.identifier.takeIf { it.isNotBlank() }
            if (updated is ApiResult.Ok) {
                val uid = pendingUid ?: updated.value.firebaseUid ?: JwtUtils.uid(token) ?: token
                tokenStorage.saveAccount(
                    SavedAccount(
                        uid = uid,
                        jwtToken = token,
                        displayName = updated.value.displayName ?: clean,
                        avatarUrl = updated.value.avatarUrl,
                        identifier = updated.value.phoneNumber ?: identifier
                    )
                )
            } else {
                val uid = pendingUid ?: JwtUtils.uid(token) ?: token
                tokenStorage.saveAccount(
                    SavedAccount(
                        uid = uid,
                        jwtToken = token,
                        displayName = clean,
                        avatarUrl = null,
                        identifier = identifier
                    )
                )
            }
            _state.update { it.copy(isLoading = false) }
            _loggedIn.value = true
        }
    }

    /** Сбрасывает экран входа в исходное состояние (вход / добавление аккаунта). */
    fun reset() {
        codeTimerJob?.cancel()
        resendTimerJob?.cancel()
        lockTimerJob?.cancel()
        recoveryTimerJob?.cancel()
        pendingTempToken = null
        pendingToken = null
        pendingUid = null
        _state.value = AuthUiState()
        _loggedIn.value = false
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    fun consumeNotice() {
        _state.update { it.copy(notice = null) }
    }


    // ================= Вспомогательное =================

    private fun applyCodeSent(
        identifier: String,
        channel: String?,
        v: RequestCodeResponse,
        resent: Boolean = false
    ) {
        val expires = v.expiresIn ?: 180
        val resend = v.resendAfter ?: 60
        _state.update {
            it.copy(
                step = AuthStep.CODE,
                identifier = v.identifier ?: identifier,
                channel = channel ?: v.channel,
                devCode = v.devCode ?: if (resent) it.devCode else null,
                codeExpiresIn = expires,
                resendAfter = resend,
                lockRemaining = 0,
                recoveryMode = false,
                recoverySent = false,
                error = null,
                notice = if (resent) "Код отправлен повторно" else null,
                isLoading = false
            )
        }
        startCodeTimer(expires)
        startResendTimer(resend)
    }

    private fun applyStepError(r: ApiResult.Error) {
        val locked = r.code == 429
        _state.update {
            it.copy(
                isLoading = false,
                error = r.message,
                lockRemaining = if (locked) (r.retryAfterSec ?: 60) else 0
            )
        }
        if (locked) startLockTimer(r.retryAfterSec ?: 60)
    }

    private fun handleAuthSuccess(result: AuthResultResponse) {
        if (result.requires2fa && !result.tempToken.isNullOrBlank()) {
            pendingTempToken = result.tempToken
            _state.update {
                it.copy(
                    step = AuthStep.TWO_FA,
                    isLoading = false,
                    error = null,
                    notice = null,
                    devCode = null,
                    recoveryMode = false,
                    lockRemaining = 0
                )
            }
            return
        }
        val token = result.token
        if (token.isNullOrBlank()) {
            _state.update { it.copy(isLoading = false, error = "Сервер не вернул токен") }
            return
        }
        val uid = result.user?.firebaseUid ?: JwtUtils.uid(token)
        if (result.isNewUser) {
            pendingToken = token
            pendingUid = uid
            _state.update { it.copy(step = AuthStep.NAME, isLoading = false, error = null) }
        } else {
            val identifier = result.user?.phoneNumber
                ?: _state.value.identifier.takeIf { it.isNotBlank() }
            tokenStorage.saveAccount(
                SavedAccount(
                    uid = uid ?: token,
                    jwtToken = token,
                    displayName = result.user?.displayName,
                    avatarUrl = result.user?.avatarUrl,
                    identifier = identifier
                )
            )
            _state.update { it.copy(isLoading = false) }
            _loggedIn.value = true
        }
    }

    // ================= Таймеры =================

    private fun startCodeTimer(seconds: Int) {
        codeTimerJob?.cancel()
        codeTimerJob = viewModelScope.launch {
            var left = seconds
            while (left > 0) {
                delay(1000)
                left -= 1
                _state.update { it.copy(codeExpiresIn = left) }
            }
        }
    }

    private fun startResendTimer(seconds: Int) {
        resendTimerJob?.cancel()
        resendTimerJob = viewModelScope.launch {
            var left = seconds
            while (left > 0) {
                delay(1000)
                left -= 1
                _state.update { it.copy(resendAfter = left) }
            }
        }
    }

    private fun startLockTimer(seconds: Int) {
        lockTimerJob?.cancel()
        lockTimerJob = viewModelScope.launch {
            var left = seconds
            while (left > 0) {
                delay(1000)
                left -= 1
                _state.update { it.copy(lockRemaining = left) }
            }
        }
    }

    private fun startRecoveryTimer(seconds: Int) {
        recoveryTimerJob?.cancel()
        recoveryTimerJob = viewModelScope.launch {
            var left = seconds
            while (left > 0) {
                delay(1000)
                left -= 1
                _state.update { it.copy(recoveryRemaining = left) }
            }
        }
    }

    private fun cancelCodeTimers() {
        codeTimerJob?.cancel()
        resendTimerJob?.cancel()
    }

    override fun onCleared() {
        super.onCleared()
        codeTimerJob?.cancel()
        resendTimerJob?.cancel()
        lockTimerJob?.cancel()
        recoveryTimerJob?.cancel()
    }
}

