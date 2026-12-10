package com.example.martfon.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.martfon.data.network.api.MessageApi
import com.example.martfon.data.network.dto.StatusRequest
import com.example.martfon.data.network.dto.UserDto
import com.example.martfon.data.network.retrofit.RetrofitInstance
import com.example.martfon.data.repository.MessageRepository
import com.example.martfon.domain.model.Message
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

class ChatViewModel : ViewModel() {
    private val messageRepository = MessageRepository()
    private val apiService = RetrofitInstance.messageApi

    private var currentChatId: String = "1f57594a-eea1-4a7e-8ff7-258ac90366a8"
    private var authToken: String? = null

    private val _messages = MutableStateFlow<List<Message>>(emptyList())
    val messages: StateFlow<List<Message>> = _messages.asStateFlow()

    private val _newMessageText = MutableStateFlow("")
    val newMessageText: StateFlow<String> = _newMessageText.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    // ===== ЗАГОЛОВОК ЧАТА (название + аватар для шапки) =====
    private val _headerTitle = MutableStateFlow<String?>(null)
    val headerTitle: StateFlow<String?> = _headerTitle.asStateFlow()

    private val _headerAvatarUrl = MutableStateFlow<String?>(null)
    val headerAvatarUrl: StateFlow<String?> = _headerAvatarUrl.asStateFlow()

    /**
     * Подтягивает название и аватар чата (`GET /api/chats/<id>`) для шапки.
     * Вызывается при открытии чата и при возврате с экрана информации, чтобы
     * новая аватарка группы отображалась и в шапке.
     */
    fun loadChatHeader() {
        if (authToken == null) return
        viewModelScope.launch {
            try {
                val resp = apiService.getChatDetail("Bearer $authToken", currentChatId)
                if (resp.isSuccessful) {
                    val d = resp.body()
                    _headerTitle.value = d?.displayTitle
                    _headerAvatarUrl.value = d?.avatarUrl
                }
            } catch (_: Exception) {
                // нет сети — оставляем прежние значения
            }
        }
    }

    // ===== СТАТУС =====
    private var statusUpdateJob: Job? = null

    fun startStatusUpdates() {
        statusUpdateJob = viewModelScope.launch {
            while (true) {
                updateStatus("online")
                delay(30000)
            }
        }
    }

    fun stopStatusUpdates() {
        statusUpdateJob?.cancel()
        viewModelScope.launch {
            updateStatus("offline")
        }
    }

    private suspend fun updateStatus(status: String) {
        if (authToken == null) return

        try {
            apiService.updateStatus("Bearer $authToken", StatusRequest(status))
        } catch (e: Exception) {
            // Игнорируем ошибки статуса
        }
    }

    suspend fun getOtherUserStatus(userId: String): UserDto? {
        return try {
            val response = apiService.getUserStatus(userId)
            if (response.isSuccessful) response.body() else null
        } catch (e: Exception) {
            null
        }
    }

    // ===== ОСТАЛЬНОЙ КОД =====
    fun setAuthToken(token: String) {
        authToken = token
        messageRepository.setToken(token)
    }

    fun setChatId(chatId: String) {
        if (chatId.isBlank()) return

        // При переходе в ДРУГОЙ чат очищаем список, чтобы сообщения разных
        // диалогов не смешивались. При повторном открытии того же чата список
        // сохраняем — состояние накапливается и не «пропадает».
        if (chatId != currentChatId) {
            currentChatId = chatId
            _messages.value = emptyList()
        }

        loadMessages()
    }

    fun loadMessages() {
        if (authToken == null) return

        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null

            try {
                val result = messageRepository.getMessages(currentChatId)
                result.onSuccess { messageResponses ->
                    val loaded = messageResponses.map { it.toDomain() }
                    // Накапливаем: уже показанные сообщения не теряем, а новые
                    // из ответа сервера подмешиваем (уникальные по id).
                    // Пустой ответ/ошибка больше НЕ затирают экран.
                    _messages.value = mergeMessages(_messages.value, loaded)
                }.onFailure { exception ->
                    _error.value = exception.message ?: "Ошибка загрузки"
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Ошибка загрузки"
            } finally {
                _isLoading.value = false
            }
        }
    }

    /**
     * Объединяет уже показанные сообщения с загруженными с сервера.
     * Дубликаты (по [Message.id]) схлопываются, серверные данные приоритетнее.
     * Результат отсортирован по времени по возрастанию (старые → новые).
     */
    private fun mergeMessages(existing: List<Message>, loaded: List<Message>): List<Message> {
        val byId = LinkedHashMap<String, Message>()
        existing.forEach { byId[it.id] = it }
        loaded.forEach { byId[it.id] = it }
        return byId.values.sortedBy { it.timestamp }
    }

    fun updateMessageText(text: String) {
        _newMessageText.value = text
    }

    fun sendMessage() {
        val text = _newMessageText.value.trim()
        if (text.isEmpty() || authToken == null) return

        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null

            val tempId = UUID.randomUUID().toString()
            val tempMessage = Message(
                id = tempId,
                text = text,
                senderId = authToken ?: "me",
                timestamp = System.currentTimeMillis(),
                isSentByMe = true
            )
            // Список отсортирован по возрастанию времени, поэтому новое
            // (оптимистичное) сообщение добавляем в конец, а не в начало.
            _messages.value = _messages.value + tempMessage
            _newMessageText.value = ""

            try {
                val result = messageRepository.sendMessage(currentChatId, text)
                result.onSuccess {
                    // Убираем временное сообщение — после перезагрузки придёт
                    // настоящее (с реальным id) из БД.
                    _messages.value = _messages.value.filterNot { m -> m.id == tempId }
                    loadMessages()
                }.onFailure { exception ->
                    _error.value = exception.message ?: "Ошибка отправки"
                    _messages.value = _messages.value.filterNot { m -> m.id == tempId }
                    loadMessages()
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Ошибка отправки"
                _messages.value = _messages.value.filterNot { m -> m.id == tempId }
                loadMessages()
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun refreshMessages() {
        loadMessages()
    }

    private fun MessageRepository.MessageResponse.toDomain(): Message {
        return Message(
            id = this.id ?: UUID.randomUUID().toString(),
            text = this.content ?: "",
            senderId = this.sender_firebase_uid ?: "unknown",
            timestamp = parseTimestamp(this.created_at),
            // «Моё» сообщение — то, чей отправитель совпадает с текущим
            // пользователем (его firebase_uid == токен), а не хардкод.
            isSentByMe = this.sender_firebase_uid != null && this.sender_firebase_uid == authToken,
            isRead = this.is_read ?: false
        )
    }

    private fun parseTimestamp(dateStr: String?): Long {
        return try {
            if (dateStr != null) {
                val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", Locale.getDefault())
                format.parse(dateStr)?.time ?: System.currentTimeMillis()
            } else {
                System.currentTimeMillis()
            }
        } catch (e: Exception) {
            System.currentTimeMillis()
        }
    }


    // ===== ПРОЧИТАНЫ СООБЩЕНИЯ ИЛИ НЕТ =====
    fun markMessagesAsRead() {
        val token = authToken ?: return

        // В вашем классе переменная называется currentChatId
        val chatIdToRead = currentChatId

        // Если вдруг ID пустой, не отправляем
        if (chatIdToRead.isBlank()) return

        viewModelScope.launch {
            try {
                // Явно указываем тип Map<String, String>, чтобы компилятор не ругался
                val body: Map<String, String> = mapOf("chatId" to chatIdToRead)

                // В вашем классе API называется apiService
                apiService.markAsRead("Bearer $token", body)

                // Обновляем сообщения, чтобы галочки сразу загорелись
                refreshMessages()
            } catch (e: Exception) {
                println("Ошибка отметки прочтения: ${e.message}")
            }
        }
    }

}