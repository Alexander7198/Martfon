package com.example.martfon.data.network.api

import com.example.martfon.data.network.dto.MessageDto
import com.example.martfon.data.network.dto.ChatDto
import com.example.martfon.data.network.dto.ChatDetailDto
import com.example.martfon.data.network.dto.DirectChatRequest
import com.example.martfon.data.network.dto.UpdateChatRequest
import com.example.martfon.data.network.dto.AddParticipantRequest
import com.example.martfon.data.network.dto.AvatarResponse
import com.example.martfon.data.network.dto.ProfileUpdateRequest
import com.example.martfon.data.network.dto.UserDto
import com.example.martfon.data.network.dto.LoginRequest
import com.example.martfon.data.network.dto.LoginResponse
import com.example.martfon.data.network.dto.StatusRequest
import com.example.martfon.data.network.dto.StatusResponse
import okhttp3.MultipartBody
import retrofit2.Response
import retrofit2.http.*

interface MessageApi {

    // ===========================================
    // АУТЕНТИФИКАЦИЯ
    // ===========================================
    @POST("api/auth/login")
    suspend fun login(@Body request: LoginRequest): Response<LoginResponse>

    // ===========================================
    // ЧАТЫ
    // ===========================================
    /**
     * Создать чат.
     *
     * Идентификатор собеседника передаётся в теле запроса через поле
     * [ChatDto.otherUserId] — сервер добавит его вторым участником с ролью
     * `member`. Если `otherUserId` не задан, будет создан чат только с
     * текущим пользователем.
     */
    @POST("api/chats")
    suspend fun createChat(
        @Header("Authorization") token: String,
        @Body chat: ChatDto
    ): Response<ChatDto>

    /**
     * Открыть личный чат с пользователем ([DirectChatRequest.targetUserId]).
     *
     * Сервер сам решает, вернуть уже существующий диалог или создать новый:
     * `POST /api/chats/direct`.
     */
    @POST("api/chats/direct")
    suspend fun createDirectChat(
        @Header("Authorization") token: String,
        @Body request: DirectChatRequest
    ): Response<ChatDto>

    @GET("api/chats")
    suspend fun getChats(
        @Header("Authorization") token: String
    ): Response<List<ChatDto>>

    /**
     * Удалить чат по id. Сервер удалит чат только если текущий пользователь —
     * его участник: `DELETE /api/chats/<chat_id>`.
     */
    @DELETE("api/chats/{chatId}")
    suspend fun deleteChat(
        @Header("Authorization") token: String,
        @Path("chatId") chatId: String
    ): Response<Unit>

    // ===========================================
    // СООБЩЕНИЯ (обновленные)
    // ===========================================
    @GET("api/messages")
    suspend fun getMessages(
        @Header("Authorization") token: String,
        @Query("chatId") chatId: String
    ): Response<List<MessageDto>>

    @POST("api/messages")
    suspend fun sendMessage(
        @Header("Authorization") token: String,
        @Body message: MessageDto
    ): Response<MessageDto>

    // ===========================================
    // ПОЛЬЗОВАТЕЛИ
    // ===========================================
    @GET("api/users")
    suspend fun getUsers(
        @Header("Authorization") token: String,
        @Query("search") search: String? = null
    ): Response<List<UserDto>>

    /** Профиль текущего пользователя: GET /api/users/me. */
    @GET("api/users/me")
    suspend fun getMyProfile(
        @Header("Authorization") token: String
    ): Response<UserDto>

    /**
     * Публичный профиль другого пользователя: `GET /api/users/<userId>`.
     * `userId` — `firebase_uid` (или `id`). В ответе — поля профиля плюс
     * `common_groups` (общие групповые чаты).
     */
    @GET("api/users/{userId}")
    suspend fun getUserProfile(
        @Header("Authorization") token: String,
        @Path("userId") userId: String
    ): Response<UserDto>

    /** Обновление имени и «О себе»: PATCH /api/users/me. */
    @PATCH("api/users/me")
    suspend fun updateMyProfile(
        @Header("Authorization") token: String,
        @Body body: ProfileUpdateRequest
    ): Response<UserDto>

    /** Загрузка личного аватара: POST /api/users/me/avatar (multipart, поле `file`). */
    @Multipart
    @POST("api/users/me/avatar")
    suspend fun uploadMyAvatar(
        @Header("Authorization") token: String,
        @Part file: MultipartBody.Part
    ): Response<UserDto>

    // ===========================================
    // СТАТУС ПОЛЬЗОВАТЕЛЯ (НОВОЕ!)
    // ===========================================

    @POST("api/users/status")
    suspend fun updateStatus(
        @Header("Authorization") token: String,
        @Body request: StatusRequest
    ): Response<StatusResponse>

    @GET("api/users/status/{userId}")
    suspend fun getUserStatus(
        @Path("userId") userId: String
    ): Response<UserDto>

    @POST("api/messages/read")
    suspend fun markAsRead(
        @Header("Authorization") token: String,
        @Body body: Map<String, String>
    ): Response<Unit>

    // ===========================================
    // ИНФОРМАЦИЯ О ЧАТЕ / УПРАВЛЕНИЕ УЧАСТНИКАМИ
    // ===========================================

    /** Полное представление чата вместе со списком участников и ролями. */
    @GET("api/chats/{chatId}")
    suspend fun getChatDetail(
        @Header("Authorization") token: String,
        @Path("chatId") chatId: String
    ): Response<ChatDetailDto>

    /** Переименование чата (только админ): PATCH /api/chats/<id>. */
    @PATCH("api/chats/{chatId}")
    suspend fun updateChat(
        @Header("Authorization") token: String,
        @Path("chatId") chatId: String,
        @Body body: UpdateChatRequest
    ): Response<ChatDetailDto>

    /** Загрузка аватарки чата (только админ): POST /api/chats/<id>/avatar. */
    @Multipart
    @POST("api/chats/{chatId}/avatar")
    suspend fun uploadChatAvatar(
        @Header("Authorization") token: String,
        @Path("chatId") chatId: String,
        @Part file: MultipartBody.Part
    ): Response<AvatarResponse>

    /** Добавление участника (только админ): POST /api/chats/<id>/participants. */
    @POST("api/chats/{chatId}/participants")
    suspend fun addChatParticipant(
        @Header("Authorization") token: String,
        @Path("chatId") chatId: String,
        @Body body: AddParticipantRequest
    ): Response<ChatDetailDto>

    /** Удаление участника (только админ): DELETE /api/chats/<id>/participants/<uid>. */
    @DELETE("api/chats/{chatId}/participants/{userId}")
    suspend fun removeChatParticipant(
        @Header("Authorization") token: String,
        @Path("chatId") chatId: String,
        @Path("userId") userId: String
    ): Response<ChatDetailDto>

    /** Выход из чата/группы: POST /api/chats/<id>/leave. */
    @POST("api/chats/{chatId}/leave")
    suspend fun leaveChat(
        @Header("Authorization") token: String,
        @Path("chatId") chatId: String
    ): Response<Unit>
}

