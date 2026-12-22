package com.example.martfon.data.repository

import com.example.martfon.data.network.dto.ApiErrorResponse
import com.example.martfon.data.network.dto.AuthResultResponse
import com.example.martfon.data.network.dto.ProfileUpdateRequest
import com.example.martfon.data.network.dto.Recover2faRequest
import com.example.martfon.data.network.dto.Recover2faResponse
import com.example.martfon.data.network.dto.RequestCodeRequest
import com.example.martfon.data.network.dto.RequestCodeResponse
import com.example.martfon.data.network.dto.SessionsResponse
import com.example.martfon.data.network.dto.Set2faRequest
import com.example.martfon.data.network.dto.Set2faResponse
import com.example.martfon.data.network.dto.TerminateResponse
import com.example.martfon.data.network.dto.UserDto
import com.example.martfon.data.network.dto.Verify2faRequest
import com.example.martfon.data.network.dto.VerifyCodeRequest
import com.example.martfon.data.network.retrofit.RetrofitInstance
import com.google.gson.Gson
import okhttp3.ResponseBody
import retrofit2.Response

/**
 * Результат сетевого вызова авторизации.
 *
 * Успех ([Ok]) несёт разобранный ответ; ошибка ([Error]) — HTTP-код (`0` — нет
 * сети/исключение), человекочитаемый текст и, для `429`, `retry_after_sec`.
 */
sealed interface ApiResult<out T> {
    data class Ok<T>(val value: T) : ApiResult<T>
    data class Error(
        val code: Int,
        val message: String,
        val retryAfterSec: Int? = null
    ) : ApiResult<Nothing>
}

/**
 * Клиент боевой авторизации (Step 5.1/5.2) поверх `RetrofitInstance.authApi`.
 *
 * Все методы возвращают [ApiResult] и НЕ бросают исключения: сетевые ошибки
 * превращаются в [ApiResult.Error] с кодом `0`. Разбор тела ошибки (поля
 * `error`, `retry_after_sec`) выполняется здесь, чтобы ViewModel работала только
 * с готовыми сообщениями.
 */
class AuthRepository {

    private val api = RetrofitInstance.authApi
    private val gson = Gson()

    /** Шаг 1: запросить код на телефон/Email. */
    suspend fun requestCode(identifier: String): ApiResult<RequestCodeResponse> =
        call { api.requestCode(RequestCodeRequest(identifier)) }

    /** Шаг 2: проверить код. */
    suspend fun verifyCode(
        identifier: String,
        code: String,
        deviceName: String?
    ): ApiResult<AuthResultResponse> =
        call { api.verifyCode(VerifyCodeRequest(identifier, code, deviceName)) }

    /** Шаг 3: проверить облачный пароль 2FA. */
    suspend fun verify2fa(
        tempToken: String,
        password: String,
        deviceName: String?
    ): ApiResult<AuthResultResponse> =
        call { api.verify2fa(Verify2faRequest(tempToken, password, deviceName)) }

    /** Сохранить имя нового пользователя (`PATCH /api/users/me`). */
    suspend fun updateDisplayName(token: String, name: String): ApiResult<UserDto> =
        call { api.updateProfile(token, ProfileUpdateRequest(displayName = name, bio = "")) }

    /** Установить/сменить облачный пароль 2FA и recovery-email. */
    suspend fun set2fa(
        token: String,
        password: String,
        recoveryEmail: String?
    ): ApiResult<Set2faResponse> =
        call {
            api.set2fa(
                token,
                Set2faRequest(password, recoveryEmail?.takeIf { it.isNotBlank() })
            )
        }

    /** Запросить (`code = null`) или подтвердить сброс 2FA по recovery-email. */
    suspend fun recover2fa(
        identifier: String?,
        recoveryEmail: String?,
        code: String?
    ): ApiResult<Recover2faResponse> =
        call {
            api.recover2fa(
                Recover2faRequest(
                    identifier = identifier,
                    recoveryEmail = recoveryEmail,
                    code = code
                )
            )
        }

    /** Список активных сессий. */
    suspend fun getSessions(token: String): ApiResult<SessionsResponse> =
        call { api.getSessions(token) }

    /** Завершить конкретную сессию. */
    suspend fun terminateSession(token: String, sessionId: String): ApiResult<TerminateResponse> =
        call { api.terminateSession(token, sessionId) }

    /** Завершить все прочие сессии. */
    suspend fun terminateOtherSessions(token: String): ApiResult<TerminateResponse> =
        call { api.terminateOtherSessions(token) }

    /**
     * Оборачивает вызов Retrofit: успешный ответ → [ApiResult.Ok], HTTP-ошибка →
     * [ApiResult.Error] с разобранным телом, исключение → код `0`.
     */
    private suspend fun <T> call(block: suspend () -> Response<T>): ApiResult<T> {
        return try {
            val response = block()
            val body = response.body()
            if (response.isSuccessful && body != null) {
                ApiResult.Ok(body)
            } else {
                errorResult(response.code(), response.errorBody())
            }
        } catch (e: Exception) {
            ApiResult.Error(0, e.message ?: "Ошибка сети. Проверьте подключение.")
        }
    }

    private fun errorResult(code: Int, errorBody: ResponseBody?): ApiResult.Error {
        val parsed = try {
            errorBody?.string()?.let { gson.fromJson(it, ApiErrorResponse::class.java) }
        } catch (_: Exception) {
            null
        }
        val fallback = when (code) {
            401 -> "Сессия истекла. Войдите заново."
            403 -> "Действие недоступно: сессия на карантине."
            404 -> "Не найдено."
            429 -> "Слишком много попыток. Попробуйте позже."
            else -> "Ошибка сервера ($code)"
        }
        return ApiResult.Error(code, parsed?.error ?: fallback, parsed?.retryAfterSec)
    }
}