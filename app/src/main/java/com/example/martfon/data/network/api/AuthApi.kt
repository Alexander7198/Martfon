package com.example.martfon.data.network.api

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
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path

/**
 * Сетевой интерфейс боевой авторизации (Step 5.1/5.2): код по телефону/Email,
 * облачный пароль 2FA и управление сессиями устройств.
 *
 * Ответы обёрнуты в [Response], чтобы различать успех и HTTP-ошибки (`429`
 * анти-брутфорс, `403` карантин новой сессии, `401` отозванная сессия).
 */
interface AuthApi {

    /** Шаг 1: запросить 6-значный код на телефон/Email. */
    @POST("api/auth/request-code")
    suspend fun requestCode(
        @Body body: RequestCodeRequest
    ): Response<RequestCodeResponse>

    /** Шаг 2: проверить код (→ JWT либо запрос второго фактора `requires_2fa`). */
    @POST("api/auth/verify-code")
    suspend fun verifyCode(
        @Body body: VerifyCodeRequest
    ): Response<AuthResultResponse>

    /** Шаг 3: проверить облачный пароль 2FA (→ JWT). */
    @POST("api/auth/verify-2fa")
    suspend fun verify2fa(
        @Body body: Verify2faRequest
    ): Response<AuthResultResponse>

    /** Установка/смена облачного пароля 2FA + recovery-email (нужен JWT). */
    @POST("api/auth/2fa")
    suspend fun set2fa(
        @Header("Authorization") token: String,
        @Body body: Set2faRequest
    ): Response<Set2faResponse>

    /** Сброс 2FA по коду на recovery-email (без `code` — запросить код). */
    @POST("api/auth/2fa/recover")
    suspend fun recover2fa(
        @Body body: Recover2faRequest
    ): Response<Recover2faResponse>

    /** Правка имени нового пользователя после регистрации (`display_name`/`bio`). */
    @PATCH("api/users/me")
    suspend fun updateProfile(
        @Header("Authorization") token: String,
        @Body body: ProfileUpdateRequest
    ): Response<UserDto>

    /** Список активных сессий текущего пользователя. */
    @GET("api/sessions")
    suspend fun getSessions(
        @Header("Authorization") token: String
    ): Response<SessionsResponse>

    /** Завершить конкретную сессию (на карантине новой сессии — `403`). */
    @DELETE("api/sessions/{sessionId}")
    suspend fun terminateSession(
        @Header("Authorization") token: String,
        @Path("sessionId") sessionId: String
    ): Response<TerminateResponse>

    /** Завершить все прочие сессии (на карантине — `403`). */
    @POST("api/sessions/terminate-others")
    suspend fun terminateOtherSessions(
        @Header("Authorization") token: String
    ): Response<TerminateResponse>
}
