package com.example.martfon.data.network.dto

import com.google.gson.annotations.SerializedName

// ============================================================
// DTO боевой авторизации по телефону/Email (Step 5.1 / 5.2).
// Поля snake_case повторяют ответы backend/server.py.
// ============================================================

/** Тело `POST /api/auth/request-code` — телефон или Email. */
data class RequestCodeRequest(
    @SerializedName("identifier")
    val identifier: String
)

/** Ответ `POST /api/auth/request-code`. */
data class RequestCodeResponse(
    @SerializedName("success")
    val success: Boolean = false,

    /** Нормализованный сервером идентификатор (телефон/email). */
    @SerializedName("identifier")
    val identifier: String? = null,

    /** Канал доставки: `phone` | `email`. */
    @SerializedName("channel")
    val channel: String? = null,

    /** Срок действия кода в секундах (обычно 180 = 03:00). */
    @SerializedName("expires_in")
    val expiresIn: Int? = null,

    /** Пауза до повторной отправки в секундах (обычно 60). */
    @SerializedName("resend_after")
    val resendAfter: Int? = null,

    /** Код для отладки — приходит только при `AUTH_DEV_MODE=True` на сервере. */
    @SerializedName("dev_code")
    val devCode: String? = null
)

/** Тело `POST /api/auth/verify-code`. */
data class VerifyCodeRequest(
    @SerializedName("identifier")
    val identifier: String,

    @SerializedName("code")
    val code: String,

    /** Имя устройства — `"<MANUFACTURER> <MODEL>"`. */
    @SerializedName("device_name")
    val deviceName: String? = null
)

/** Тело `POST /api/auth/verify-2fa` — облачный пароль (второй фактор). */
data class Verify2faRequest(
    @SerializedName("temp_token")
    val tempToken: String,

    @SerializedName("password")
    val password: String,

    @SerializedName("device_name")
    val deviceName: String? = null
)

/**
 * Общий ответ `verify-code` / `verify-2fa`:
 * либо `requires_2fa=true` + `temp_token`, либо `token` (JWT) + данные сессии.
 */
data class AuthResultResponse(
    @SerializedName("success")
    val success: Boolean = false,

    @SerializedName("token")
    val token: String? = null,

    @SerializedName("requires_2fa")
    val requires2fa: Boolean = false,

    @SerializedName("is_new_user")
    val isNewUser: Boolean = false,

    @SerializedName("is_trusted")
    val isTrusted: Boolean? = null,

    @SerializedName("session_id")
    val sessionId: String? = null,

    @SerializedName("temp_token")
    val tempToken: String? = null,

    @SerializedName("user")
    val user: UserDto? = null
)

/** Тело ошибки API: `{"error": "...", "retry_after_sec": 1800}`. */
data class ApiErrorResponse(
    @SerializedName("error")
    val error: String? = null,

    /** Для `429` — сколько секунд ждать до следующей попытки. */
    @SerializedName("retry_after_sec")
    val retryAfterSec: Int? = null
)

// ===== Сессии устройств (`/api/sessions`) =====

/** Одна активная сессия устройства. */
data class SessionDto(
    @SerializedName("id")
    val id: String? = null,

    @SerializedName("device_name")
    val deviceName: String? = null,

    @SerializedName("ip_address")
    val ipAddress: String? = null,

    @SerializedName("is_trusted")
    val isTrusted: Boolean = false,

    @SerializedName("is_revoked")
    val isRevoked: Boolean = false,

    @SerializedName("is_current")
    val isCurrent: Boolean = false,

    @SerializedName("created_at")
    val createdAt: String? = null,

    @SerializedName("last_active_at")
    val lastActiveAt: String? = null
) {
    /** Отображаемое имя устройства (или «Неизвестное устройство»). */
    val displayName: String get() = deviceName?.takeIf { it.isNotBlank() } ?: "Неизвестное устройство"
}

/** Ответ `GET /api/sessions`. */
data class SessionsResponse(
    @SerializedName("sessions")
    val sessions: List<SessionDto> = emptyList(),

    @SerializedName("count")
    val count: Int = 0
)

// ===== Облачный пароль 2FA (`/api/auth/2fa`) =====

/** Тело `POST /api/auth/2fa` — установка/смена облачного пароля + recovery-email. */
data class Set2faRequest(
    @SerializedName("password")
    val password: String,

    @SerializedName("recovery_email")
    val recoveryEmail: String? = null
)

/** Ответ `POST /api/auth/2fa`. */
data class Set2faResponse(
    @SerializedName("success")
    val success: Boolean = false,

    @SerializedName("two_fa_enabled")
    val twoFaEnabled: Boolean = false,

    @SerializedName("recovery_email")
    val recoveryEmail: String? = null
)

/** Тело `POST /api/auth/2fa/recover` — запрос или подтверждение сброса 2FA. */
data class Recover2faRequest(
    @SerializedName("identifier")
    val identifier: String? = null,

    @SerializedName("recovery_email")
    val recoveryEmail: String? = null,

    /** Код с recovery-email (если `null` — сервер сгенерирует и «отправит» код). */
    @SerializedName("code")
    val code: String? = null
)

/** Ответ `POST /api/auth/2fa/recover`. */
data class Recover2faResponse(
    @SerializedName("success")
    val success: Boolean = false,

    @SerializedName("sent")
    val sent: Boolean? = null,

    @SerializedName("recovery_email")
    val recoveryEmail: String? = null,

    @SerializedName("expires_in")
    val expiresIn: Int? = null,

    @SerializedName("two_fa_disabled")
    val twoFaDisabled: Boolean? = null,

    @SerializedName("revoked_count")
    val revokedCount: Int? = null,

    @SerializedName("dev_code")
    val devCode: String? = null
)

// ===== Завершение сессий =====

/** Ответ `DELETE /api/sessions/<id>` и `POST /api/sessions/terminate-others`. */
data class TerminateResponse(
    @SerializedName("success")
    val success: Boolean = false,

    @SerializedName("revoked")
    val revoked: String? = null,

    @SerializedName("revoked_count")
    val revokedCount: Int? = null
)
