package com.example.martfon.data.repository

import com.example.martfon.data.network.ApiConfig
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.logging.HttpLoggingInterceptor
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

class MessageRepository {
    // Логгер, чтобы в Logcat было видно все запросы (тег okhttp.OkHttpClient)
    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BODY
    }

    private val client = OkHttpClient.Builder()
        .addInterceptor(loggingInterceptor)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val gson = Gson()

    // Адрес Python-бэкенда (один источник истины — ApiConfig).
    private val baseUrl = ApiConfig.BASE_HOST

    private var authToken: String? = null

    data class MessageRequest(

        val chatId: String,
        val text: String,
        val type: String = "text"
    )

    // Явные @SerializedName гарантируют корректный разбор ответа сервера
    // (snake_case): иначе Gson мог вернуть null и сообщения «исчезали».
    data class MessageResponse(
        @SerializedName("id")
        val id: String?,
        @SerializedName("chat_id")
        val chat_id: String,
        @SerializedName("sender_firebase_uid")
        val sender_firebase_uid: String?,
        @SerializedName("content")
        val content: String?,
        @SerializedName("created_at")
        val created_at: String?,
        @SerializedName("is_read")
        val is_read: Boolean? = false,
        @SerializedName("type")
        val type: String? = "text",
        @SerializedName("media_url")
        val media_url: String? = null,
        @SerializedName("file_name")
        val file_name: String? = null,
        @SerializedName("file_size")
        val file_size: Int? = null,
        @SerializedName("mime_type")
        val mime_type: String? = null,
        @SerializedName("duration_sec")
        val duration_sec: Int? = null,
        @SerializedName("sender_name")
        val sender_name: String? = null,
        @SerializedName("sender_avatar_url")
        val sender_avatar_url: String? = null,
        @SerializedName("is_edited")
        val is_edited: Boolean? = false,
        @SerializedName("edited_at")
        val edited_at: String? = null,
        @SerializedName("reactions")
        val reactions: List<ReactionResponse>? = null
    )

    /** Агрегированная реакция от сервера: `{emoji, count, user_ids}`. */
    data class ReactionResponse(
        @SerializedName("emoji")
        val emoji: String? = null,
        @SerializedName("count")
        val count: Int? = 0,
        @SerializedName("user_ids")
        val user_ids: List<String>? = null
    )

    fun setToken(token: String) {
        println("🔑 [Repo] setToken: ${token.take(8)}...")
        authToken = token
    }

    suspend fun sendMessage(chatId: String, text: String): Result<MessageResponse> =
        suspendCancellableCoroutine { continuation ->

            println("📥 [Repo] sendMessage called: chatId=$chatId, text=${text.take(20)}, token=${authToken?.take(8)}")

            if (authToken == null) {
                println("❌ [Repo] sendMessage: NO AUTH TOKEN")
                continuation.resume(Result.failure(Exception("No auth token")))
                return@suspendCancellableCoroutine
            }

            val requestBody = MessageRequest(
                chatId = chatId,
                text = text,
                type = "text"
            )

            val jsonBody = gson.toJson(requestBody)
            val body = jsonBody.toRequestBody("application/json".toMediaType())

            val request = Request.Builder()
                .url("$baseUrl/api/messages")
                .post(body)
                .addHeader("Authorization", "Bearer ${authToken}")
                .build()

            println("📤 [Repo] POST ${request.url}")
            println("📤 [Repo] Body: $jsonBody")

            client.newCall(request).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    println("❌ [Repo] sendMessage onFailure: ${e.message} | url=${call.request().url}")
                    e.printStackTrace()
                    continuation.resume(Result.failure(e))
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        val responseBody = response.body?.string()
                        println("✅ [Repo] sendMessage onResponse: ${response.code} | url=${call.request().url}")
                        println("✅ [Repo] Response body: $responseBody")

                        if (response.isSuccessful) {
                            val messageResponse = gson.fromJson(responseBody, MessageResponse::class.java)
                            continuation.resume(Result.success(messageResponse))
                        } else {
                            continuation.resume(Result.failure(Exception("Error: ${response.code} - $responseBody")))
                        }
                    } catch (e: Exception) {
                        println("❌ [Repo] sendMessage parse error: ${e.message}")
                        continuation.resume(Result.failure(e))
                    } finally {
                        response.close()
                    }
                }
            })
        }

    suspend fun getMessages(chatId: String): Result<List<MessageResponse>> =
        suspendCancellableCoroutine { continuation ->

            println("📥 [Repo] getMessages called: chatId=$chatId, token=${authToken?.take(8)}")

            if (authToken == null) {
                println("❌ [Repo] getMessages: NO AUTH TOKEN")
                continuation.resume(Result.failure(Exception("No auth token")))
                return@suspendCancellableCoroutine
            }

            val request = Request.Builder()
                .url("$baseUrl/api/messages?chatId=$chatId")
                .get()
                .addHeader("Authorization", "Bearer ${authToken}")
                .build()

            println("📤 [Repo] GET ${request.url}")

            client.newCall(request).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    println("❌ [Repo] getMessages onFailure: ${e.message} | url=${call.request().url}")
                    e.printStackTrace()
                    continuation.resume(Result.failure(e))
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        val responseBody = response.body?.string()
                        println("✅ [Repo] getMessages onResponse: ${response.code} | url=${call.request().url}")
                        println("✅ [Repo] Response body: ${responseBody?.take(300)}")

                        if (response.isSuccessful) {
                            val messages = gson.fromJson(responseBody, Array<MessageResponse>::class.java).toList()
                            println("✅ [Repo] Parsed messages: ${messages.size}")
                            continuation.resume(Result.success(messages))
                        } else {
                            continuation.resume(Result.failure(Exception("Error: ${response.code} - $responseBody")))
                        }
                    } catch (e: Exception) {
                        println("❌ [Repo] getMessages parse error: ${e.message}")
                        continuation.resume(Result.failure(e))
                    } finally {
                        response.close()
                    }
                }
            })
        }

    /**
     * Отправляет вложение в чат: `POST /api/chats/<id>/media`
     * (multipart/form-data, поле `file` + опциональные `content`, `type`,
     * `duration_sec`).
     *
     * [mimeType] для картинок после сжатия обычно `image/jpeg`, для документов —
     * исходный тип файла; для голосовых `audio/mp4`, для видеокружочков
     * `video/mp4`. [type] задаёт тип сообщения на сервере: `null` — авто
     * (`image`/`file`), `"voice"` — голосовое, `"video_note"` — кружочек.
     * [durationSec] — длительность записи в секундах.
     */
    suspend fun sendMedia(
        chatId: String,
        bytes: ByteArray,
        fileName: String,
        mimeType: String,
        caption: String?,
        type: String? = null,
        durationSec: Int? = null
    ): Result<MessageResponse> =
        suspendCancellableCoroutine { continuation ->
            if (authToken == null) {
                println("❌ [Repo] sendMedia: NO AUTH TOKEN")
                continuation.resume(Result.failure(Exception("No auth token")))
                return@suspendCancellableCoroutine
            }

            val builder = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "file", fileName, bytes.toRequestBody(mimeType.toMediaTypeOrNull())
                )
            if (!caption.isNullOrBlank()) {
                builder.addFormDataPart("content", caption)
            }
            if (!type.isNullOrBlank()) {
                builder.addFormDataPart("type", type)
            }
            if (durationSec != null) {
                builder.addFormDataPart("duration_sec", durationSec.toString())
            }

            val request = Request.Builder()
                .url("$baseUrl/api/chats/$chatId/media")
                .post(builder.build())
                .addHeader("Authorization", "Bearer ${authToken}")
                .build()

            println("📤 [Repo] sendMedia POST ${request.url} (file=$fileName, $mimeType, ${bytes.size} байт)")

            client.newCall(request).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    println("❌ [Repo] sendMedia onFailure: ${e.message}")
                    continuation.resume(Result.failure(e))
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        val body = response.body?.string()
                        println("✅ [Repo] sendMedia onResponse: ${response.code}")
                        if (response.isSuccessful) {
                            val msg = gson.fromJson(body, MessageResponse::class.java)
                            continuation.resume(Result.success(msg))
                        } else {
                            continuation.resume(Result.failure(Exception("Error: ${response.code} - $body")))
                        }
                    } catch (e: Exception) {
                        println("❌ [Repo] sendMedia parse error: ${e.message}")
                        continuation.resume(Result.failure(e))
                    } finally {
                        response.close()
                    }
                }
            })
        }

    /**
     * Редактирование текста сообщения или подписи к вложению:
     * `PATCH /api/messages/<id>` (тело `{"content": "..."}`). Доступно автору.
     */
    suspend fun editMessage(messageId: String, content: String): Result<MessageResponse> =
        suspendCancellableCoroutine { continuation ->
            if (authToken == null) {
                continuation.resume(Result.failure(Exception("No auth token")))
                return@suspendCancellableCoroutine
            }
            val jsonBody = gson.toJson(mapOf("content" to content))
            val request = Request.Builder()
                .url("$baseUrl/api/messages/$messageId")
                .patch(jsonBody.toRequestBody("application/json".toMediaType()))
                .addHeader("Authorization", "Bearer ${authToken}")
                .build()
            println("✏️ [Repo] PATCH ${request.url}")
            client.newCall(request).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resume(Result.failure(e))
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        val body = response.body?.string()
                        if (response.isSuccessful) {
                            val msg = gson.fromJson(body, MessageResponse::class.java)
                            continuation.resume(Result.success(msg))
                        } else {
                            continuation.resume(Result.failure(Exception("Error: ${response.code} - $body")))
                        }
                    } catch (e: Exception) {
                        continuation.resume(Result.failure(e))
                    } finally {
                        response.close()
                    }
                }
            })
        }

    /**
     * Удаление сообщения/файла: `DELETE /api/messages/<id>?scope=all|others`.
     * `scope=all` удаляет у всех, `scope=others` скрывает у собеседника.
     */
    suspend fun deleteMessage(messageId: String, scope: String): Result<Unit> =
        suspendCancellableCoroutine { continuation ->
            if (authToken == null) {
                continuation.resume(Result.failure(Exception("No auth token")))
                return@suspendCancellableCoroutine
            }
            val request = Request.Builder()
                .url("$baseUrl/api/messages/$messageId?scope=$scope")
                .delete()
                .addHeader("Authorization", "Bearer ${authToken}")
                .build()
            println("🗑️ [Repo] DELETE ${request.url}")
            client.newCall(request).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resume(Result.failure(e))
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        val body = response.body?.string()
                        if (response.isSuccessful) {
                            continuation.resume(Result.success(Unit))
                        } else {
                            continuation.resume(Result.failure(Exception("Error: ${response.code} - $body")))
                        }
                    } catch (e: Exception) {
                        continuation.resume(Result.failure(e))
                    } finally {
                        response.close()
                    }
                }
            })
        }

    /**
     * Поставить/снять реакцию на сообщение (toggle):
     * `POST /api/messages/<id>/reactions` (тело `{"emoji": "👍"}`).
     * Повторный вызов с тем же эмодзи снимает реакцию.
     */
    suspend fun toggleReaction(messageId: String, emoji: String): Result<Unit> =
        suspendCancellableCoroutine { continuation ->
            if (authToken == null) {
                continuation.resume(Result.failure(Exception("No auth token")))
                return@suspendCancellableCoroutine
            }
            val jsonBody = gson.toJson(mapOf("emoji" to emoji))
            val request = Request.Builder()
                .url("$baseUrl/api/messages/$messageId/reactions")
                .post(jsonBody.toRequestBody("application/json".toMediaType()))
                .addHeader("Authorization", "Bearer ${authToken}")
                .build()
            println("😊 [Repo] POST ${request.url} emoji=$emoji")
            client.newCall(request).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resume(Result.failure(e))
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        val body = response.body?.string()
                        if (response.isSuccessful) {
                            continuation.resume(Result.success(Unit))
                        } else {
                            continuation.resume(Result.failure(Exception("Error: ${response.code} - $body")))
                        }
                    } catch (e: Exception) {
                        continuation.resume(Result.failure(e))
                    } finally {
                        response.close()
                    }
                }
            })
        }
}