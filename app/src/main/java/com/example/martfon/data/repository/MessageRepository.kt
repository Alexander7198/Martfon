package com.example.martfon.data.repository

import com.example.martfon.data.network.ApiConfig
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.logging.HttpLoggingInterceptor
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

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
        @SerializedName("sender_name")
        val sender_name: String? = null,
        @SerializedName("sender_avatar_url")
        val sender_avatar_url: String? = null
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
                continuation.resumeWithException(Exception("No auth token"))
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
                    continuation.resumeWithException(e)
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
                            continuation.resumeWithException(Exception("Error: ${response.code} - $responseBody"))
                        }
                    } catch (e: Exception) {
                        println("❌ [Repo] sendMessage parse error: ${e.message}")
                        continuation.resumeWithException(e)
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
                continuation.resumeWithException(Exception("No auth token"))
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
                    continuation.resumeWithException(e)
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
                            continuation.resumeWithException(Exception("Error: ${response.code} - $responseBody"))
                        }
                    } catch (e: Exception) {
                        println("❌ [Repo] getMessages parse error: ${e.message}")
                        continuation.resumeWithException(e)
                    } finally {
                        response.close()
                    }
                }
            })
        }
}