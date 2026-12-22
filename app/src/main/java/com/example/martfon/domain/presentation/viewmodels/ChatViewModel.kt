package com.example.martfon.presentation.viewmodels

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.martfon.data.local.LocalCache
import com.example.martfon.data.local.TokenStorage
import com.example.martfon.data.network.JwtUtils
import com.example.martfon.data.network.dto.ParticipantDto
import com.example.martfon.data.network.dto.StatusRequest
import com.example.martfon.data.network.dto.UserDto
import com.example.martfon.data.network.retrofit.RetrofitInstance
import com.example.martfon.data.repository.MessageRepository
import com.example.martfon.domain.model.Message
import com.example.martfon.domain.model.MessageReaction
import com.example.martfon.domain.model.toggleReaction
import com.example.martfon.domain.util.ImageUtils
import com.example.martfon.domain.util.TimeUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.UUID

class ChatViewModel : ViewModel() {
    private val messageRepository = MessageRepository()
    private val apiService = RetrofitInstance.messageApi

    private companion object {
        /** HTTP-код из текста ошибки репозитория: "Error: 500 - ...". */
        val HTTP_CODE = Regex("Error:\\s*(\\d{3})")
    }

    /**
     * Похожа ли ошибка на «нет сети / сервер недоступен»: сетевые исключения
     * (`IOException`/`UnknownHostException`/`ConnectException`/таймаут) или
     * HTTP ≥ 500. Для HTTP 4xx (например, 404) — нет.
     */
    private fun isOfflineError(e: Throwable): Boolean {
        if (e is IOException || e is UnknownHostException ||
            e is ConnectException || e is SocketTimeoutException
        ) {
            return true
        }
        val code = HTTP_CODE.find(e.message ?: "")?.groupValues?.get(1)?.toIntOrNull()
        // Нет кода (неизвестная ошибка) — тоже считаем сетевой проблемой.
        return code == null || code >= 500
    }

    private var currentChatId: String = "1f57594a-eea1-4a7e-8ff7-258ac90366a8"
    private var authToken: String? = null

    /** `firebase_uid` текущего пользователя (из JWT `sub`). Токен в шапке ≠ uid. */
    private val currentUid: String? get() = JwtUtils.uid(authToken)

    private val _messages = MutableStateFlow<List<Message>>(emptyList())
    val messages: StateFlow<List<Message>> = _messages.asStateFlow()

    private val _newMessageText = MutableStateFlow("")
    val newMessageText: StateFlow<String> = _newMessageText.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /**
     * Сеть недоступна, но на экране остаются сохранённые из Room сообщения.
     * Управляет ненавязчивой плашкой «Нет подключения».
     */
    private val _isOffline = MutableStateFlow(false)
    val isOffline: StateFlow<Boolean> = _isOffline.asStateFlow()

    /** Идёт загрузка вложения (фото/файла) — для индикатора прогресса в поле ввода. */
    private val _isUploadingMedia = MutableStateFlow(false)
    val isUploadingMedia: StateFlow<Boolean> = _isUploadingMedia.asStateFlow()

    /**
     * Разовое сообщение для Snackbar/Toast (например, ошибка удаления/отправки).
     * Отдельно от [error], чтобы ошибка действия НЕ блокировала поле ввода.
     * После показа вызывается [consumeSnackbar].
     */
    private val _snackbar = MutableStateFlow<String?>(null)
    val snackbar: StateFlow<String?> = _snackbar.asStateFlow()

    /** Сбрасывает показанное сообщение Snackbar/Toast. */
    fun consumeSnackbar() {
        _snackbar.value = null
    }

    // ===== ЗАГОЛОВОК ЧАТА (название + аватар для шапки) =====
    private val _headerTitle = MutableStateFlow<String?>(null)
    val headerTitle: StateFlow<String?> = _headerTitle.asStateFlow()

    private val _headerAvatarUrl = MutableStateFlow<String?>(null)
    val headerAvatarUrl: StateFlow<String?> = _headerAvatarUrl.asStateFlow()

    // ===== УЧАСТНИКИ ТЕКУЩЕГО ЧАТА (для меню переключения аккаунта по кнопке ⇄) =====
    /** Список участников открытого чата (user_firebase_uid, display_name, role, avatar_url). */
    private val _chatParticipants = MutableStateFlow<List<ParticipantDto>>(emptyList())
    val chatParticipants: StateFlow<List<ParticipantDto>> = _chatParticipants.asStateFlow()

    /** Идёт загрузка участников (для индикатора/блокировки кнопки ⇄). */
    private val _participantsLoading = MutableStateFlow(false)
    val participantsLoading: StateFlow<Boolean> = _participantsLoading.asStateFlow()

    // ===== ПРОИЗВОДНЫЕ ДАННЫЕ ШАПКИ (относительно текущего пользователя) =====
    /**
     * firebase_uid собеседника в ЛИЧНОМ чате — участник, который НЕ является
     * текущим пользователем. Считается относительно [authToken], поэтому после
     * переключения аккаунта кнопкой ⇄ «другим» становится прежний пользователь,
     * а статус в шапке не «залипает» на старом аккаунте.
     */
    private val _otherUserId = MutableStateFlow<String?>(null)
    val otherUserId: StateFlow<String?> = _otherUserId.asStateFlow()

    /** Текущий чат групповой (по данным деталей чата с сервера). */
    private val _isGroupChat = MutableStateFlow(false)
    val isGroupChat: StateFlow<Boolean> = _isGroupChat.asStateFlow()

    /** Количество участников текущего чата (для шапки группы: «4 участника»). */
    private val _participantCount = MutableStateFlow(0)
    val participantCount: StateFlow<Int> = _participantCount.asStateFlow()

    /**
     * Подтягивает название и аватар чата (`GET /api/chats/<id>`) для шапки,
     * а также список участников чата — чтобы кнопка ⇄ в шапке позволяла
     * переключать аккаунт только между реальными участниками открытого чата.
     * Вызывается при открытии чата и при возврате с экрана информации, чтобы
     * новая аватарка группы отображалась и в шапке.
     */
    fun loadChatHeader(showLoading: Boolean = true) {
        if (authToken == null) return
        viewModelScope.launch {
            if (showLoading) _participantsLoading.value = true
            try {
                val resp = apiService.getChatDetail("Bearer $authToken", currentChatId)
                if (resp.isSuccessful) {
                    val d = resp.body()
                    if (d != null) {
                        val participants = d.participants
                        _chatParticipants.value = participants
                        _participantCount.value = participants.size
                        val group = d.looksLikeGroup
                        _isGroupChat.value = group

                        if (group) {
                            // Группа: название и аватар чата; под названием шапка
                            // покажет количество участников.
                            _headerTitle.value = d.displayTitle
                            _headerAvatarUrl.value = d.avatarUrl
                            _otherUserId.value = null
                        } else {
                            // Личный чат: собеседник — участник, который НЕ текущий
                            // пользователь. Определяем относительно authToken, поэтому
                            // после переключения аккаунта «другим» становится прежний
                            // пользователь, а не «залипший» старый собеседник.
                            val peer = participants.firstOrNull { p ->
                                val uid = p.firebaseUid
                                !uid.isNullOrBlank() && uid != currentUid
                            }
                            _otherUserId.value = peer?.firebaseUid
                            _headerTitle.value = peer?.displayName
                                ?: peer?.phoneNumber
                                ?: d.displayTitle
                            _headerAvatarUrl.value = peer?.avatarUrl ?: d.avatarUrl
                        }
                    }
                }
            } catch (_: Exception) {
                // нет сети — оставляем прежние значения
            } finally {
                if (showLoading) _participantsLoading.value = false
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
        // Смена текущего пользователя (кнопка ⇄): сбрасываем производные данные
        // шапки, чтобы они пересчитались относительно нового token, а не
        // «залипали» на прежнем пользователе.
        if (token != authToken) {
            _otherUserId.value = null
            _chatParticipants.value = emptyList()
            _participantCount.value = 0
            // Лента пересобирается для нового пользователя (сначала из кэша Room,
            // затем с сервера) — «свои»/«чужие» сообщения не должны залипать.
            _messages.value = emptyList()
            _isOffline.value = false
        }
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
            // Участники и данные шапки другого чата не должны «протекать».
            _chatParticipants.value = emptyList()
            _participantCount.value = 0
            _otherUserId.value = null
            _headerTitle.value = null
            _headerAvatarUrl.value = null
        }

        loadMessages()
    }

    fun loadMessages(silent: Boolean = false) {
        viewModelScope.launch {
            val cache = LocalCache.repository
            // Действующий владелец кэша (firebase_uid). Если токен ещё не задан —
            // берём его из сохранённых настроек пользователя.
            val owner = ownerUid()

            // 1) Cache-First: если лента пуста, мгновенно показываем сохранённую
            //    историю из Room — экран открывается за 0 мс, без спиннера.
            if (!silent && _messages.value.isEmpty() && cache != null && owner != null) {
                val cached = cache.getMessages(currentChatId, owner)
                Log.d("RoomCache", "loadMessages: cache(chat=$currentChatId) -> ${cached.size}")
                if (cached.isNotEmpty()) {
                    _messages.value = cached
                    _isLoading.value = false
                }
            }
            if (!silent) {
                // Полноэкранный спиннер — только если показывать пока нечего.
                if (_messages.value.isEmpty()) _isLoading.value = true
                _error.value = null
            }

            if (owner == null) {
                // Нет ни токена, ни сохранённых настроек — нечего синхронизировать.
                if (!silent) _isLoading.value = false
                return@launch
            }

            // 2) Фоновая синхронизация: сервер отдаёт ВСЮ историю чата, поэтому
            //    локальный кэш заменяется целиком (удаляются сообщения, пропавшие
            //    на сервере), а UI плавно приводится в соответствие. При сетевой
            //    ошибке уже показанные (кэшированные) сообщения НЕ стираются.
            try {
                val result = messageRepository.getMessages(currentChatId)
                result.onSuccess { messageResponses ->
                    val loaded = messageResponses.map { it.toDomain() }
                    cache?.replaceMessages(currentChatId, loaded)
                    _messages.value = syncMessages(_messages.value, loaded)
                    _isOffline.value = false
                }.onFailure { exception ->
                    val offline = isOfflineError(exception)
                    if (offline) {
                        Log.e(
                            "RoomCache",
                            "loadMessages: нет сети — оставляем кэш (${_messages.value.size})"
                        )
                    }
                    _isOffline.value = offline
                    if (!silent) _error.value = exception.message ?: "Ошибка загрузки"
                }
            } catch (e: Exception) {
                val offline = isOfflineError(e)
                if (offline) {
                    Log.e("RoomCache", "loadMessages: сеть недоступна — оставляем кэш")
                }
                _isOffline.value = offline
                if (!silent) _error.value = e.message ?: "Ошибка загрузки"
            } finally {
                if (!silent) _isLoading.value = false
            }
        }
    }

    /**
     * Действующий ownerUid (firebase_uid пользователя): текущий токен, либо —
     * если он ещё не задан — значение из сохранённых настроек (`UserPreferences`).
     * Возвращает `null`, только если нет ни токена, ни сохранённых настроек.
     */
    private suspend fun ownerUid(): String? {
        JwtUtils.uid(authToken)?.let { return it }
        val ctx = LocalCache.context ?: return null
        return try {
            // Резерв: uid из защищённого хранилища (если токен ещё не задан).
            TokenStorage.get(ctx).uid?.trim()?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            // Хранилище недоступно — работаем без кэша, не роняем синхронизацию.
            null
        }
    }

    /**
     * Приводит показанную ленту в соответствие с серверной историей.
     *
     * Сервер отдаёт ВСЮ историю чата, поэтому его данные — истина: сообщения,
     * исчезнувшие на сервере (удалены у всех), убираются из ленты. Сохраняем
     * только «хвостовые» локальные сообщения (оптимистичные, которых ещё нет на
     * сервере — например, только что отправленное), чтобы они не мигали до
     * подтверждения. Результат отсортирован по времени (старые → новые).
     */
    private fun syncMessages(existing: List<Message>, loaded: List<Message>): List<Message> {
        val serverIds = loaded.map { it.id }.toSet()
        val newestServerTs = loaded.maxOfOrNull { it.timestamp } ?: 0L
        val pendingLocal = existing.filter { m ->
            m.id !in serverIds && m.timestamp >= newestServerTs
        }
        return (loaded + pendingLocal)
            .distinctBy { it.id }
            .sortedBy { it.timestamp }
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
                senderId = currentUid ?: "me",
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

    /**
     * Отправка изображения вложением в чат.
     *
     * Перед загрузкой картинка сжимается (≤1600px по большей стороне, JPEG q85)
     * — аналогично загрузке аватарки группы. Если сжатие не удалось (файл не
     * является картинкой), отправляем исходные байты как есть. [caption] —
     * необязательная подпись из поля ввода.
     */
    fun sendImage(bytes: ByteArray, fileName: String, mimeType: String, caption: String) {
        if (authToken == null || bytes.isEmpty()) return

        viewModelScope.launch {
            _isUploadingMedia.value = true
            _error.value = null
            try {
                val compressed = withContext(Dispatchers.Default) {
                    ImageUtils.downscaleToJpeg(
                        bytes,
                        maxSize = ImageUtils.DEFAULT_MAX_SIZE,
                        quality = ImageUtils.DEFAULT_QUALITY
                    )
                }
                val uploadBytes = compressed ?: bytes
                val uploadMime = if (compressed != null) "image/jpeg" else mimeType
                val uploadName = if (compressed != null) {
                    fileName.substringBeforeLast('.', "photo") + ".jpg"
                } else {
                    fileName
                }

                val result = messageRepository.sendMedia(
                    currentChatId,
                    uploadBytes,
                    uploadName,
                    uploadMime,
                    caption.trim().ifBlank { null }
                )
                result.onSuccess { loadMessages() }
                    .onFailure { _error.value = it.message ?: "Ошибка отправки фото" }
            } catch (e: Exception) {
                _error.value = e.message ?: "Ошибка отправки фото"
            } finally {
                _isUploadingMedia.value = false
            }
        }
    }

    /**
     * Отправка документа (файла) вложением: передаются оригинальные байты,
     * имя файла и его размер берёт сервер из содержимого.
     */
    fun sendDocument(bytes: ByteArray, fileName: String, mimeType: String, caption: String) {
        if (authToken == null || bytes.isEmpty()) return

        viewModelScope.launch {
            _isUploadingMedia.value = true
            _error.value = null
            try {
                val result = messageRepository.sendMedia(
                    currentChatId,
                    bytes,
                    fileName,
                    mimeType,
                    caption.trim().ifBlank { null }
                )
                result.onSuccess { loadMessages() }
                    .onFailure { _error.value = it.message ?: "Ошибка отправки файла" }
            } catch (e: Exception) {
                _error.value = e.message ?: "Ошибка отправки файла"
            } finally {
                _isUploadingMedia.value = false
            }
        }
    }

    /**
     * Отправка голосового сообщения (`type = "voice"`): `POST /api/chats/<id>/media`
     * с файлом `.m4a` (AAC) и полем `duration_sec`. Сетевой вызов в try/catch —
     * ошибки показываются в Snackbar и не роняют приложение.
     */
    fun sendVoice(bytes: ByteArray, fileName: String, mimeType: String, durationSec: Int) {
        if (authToken == null || bytes.isEmpty()) return
        viewModelScope.launch {
            _isUploadingMedia.value = true
            _error.value = null
            try {
                val result = messageRepository.sendMedia(
                    currentChatId,
                    bytes,
                    fileName,
                    mimeType,
                    null,
                    type = "voice",
                    durationSec = durationSec
                )
                result.onSuccess { loadMessages() }
                    .onFailure { _snackbar.value = it.message ?: "Ошибка отправки голосового" }
            } catch (e: Exception) {
                _snackbar.value = e.message ?: "Ошибка отправки голосового"
            } finally {
                _isUploadingMedia.value = false
            }
        }
    }

    /**
     * Отправка видеосообщения-кружочка (`type = "video_note"`):
     * `POST /api/chats/<id>/media` с файлом `.mp4` и полем `duration_sec`.
     */
    fun sendVideoNote(bytes: ByteArray, fileName: String, mimeType: String, durationSec: Int) {
        if (authToken == null || bytes.isEmpty()) return
        viewModelScope.launch {
            _isUploadingMedia.value = true
            _error.value = null
            try {
                val result = messageRepository.sendMedia(
                    currentChatId,
                    bytes,
                    fileName,
                    mimeType,
                    null,
                    type = "video_note",
                    durationSec = durationSec
                )
                result.onSuccess { loadMessages() }
                    .onFailure { _snackbar.value = it.message ?: "Ошибка отправки видео" }
            } catch (e: Exception) {
                _snackbar.value = e.message ?: "Ошибка отправки видео"
            } finally {
                _isUploadingMedia.value = false
            }
        }
    }

    /** Очищает поле ввода (после вложения с подписью). */
    fun clearMessageText() {
        _newMessageText.value = ""
    }

    // ===== ДЕЙСТВИЯ НАД СООБЩЕНИЕМ: РЕДАКТИРОВАНИЕ, РЕАКЦИИ, УДАЛЕНИЕ =====

    /**
     * Редактирование текста сообщения или подписи к фото/файлу.
     * После успеха перезагружает сообщения, чтобы появилась отметка «изменено».
     * Сетевой вызов обёрнут в try/catch и выполняется вне главного потока —
     * любая ошибка показывается в Snackbar и НЕ роняет приложение.
     */
    fun editMessage(messageId: String, newText: String) {
        if (authToken == null || messageId.isBlank()) return
        viewModelScope.launch {
            try {
                messageRepository.editMessage(messageId, newText)
                    .onSuccess { loadMessages(silent = true) }
                    .onFailure { _snackbar.value = it.message ?: "Ошибка редактирования" }
            } catch (e: Exception) {
                _snackbar.value = e.message ?: "Ошибка редактирования"
            }
        }
    }

    /**
     * Удаление сообщения/файла/голосового/видео-кружочка.
     * [scope] = "all" — удалить у всех, "others" — скрыть у собеседника.
     *
     * ВАЖНО (исправление краша): сетевой вызов упакован в `Result` и дополнительно
     * обёрнут в try/catch, поэтому НИКАКАЯ HTTP-ошибка (404/403/500, отсутствие
     * сети) больше не приводит к `FATAL EXCEPTION`. Если сервер вернул 404 —
     * считаем сообщение уже удалённым: убираем его из ленты и обновляем список,
     * не показывая ошибку. При прочих ошибках показываем Snackbar без краша.
     */
    fun deleteMessage(messageId: String, scope: String) {
        if (authToken == null || messageId.isBlank()) return
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    messageRepository.deleteMessage(messageId, scope)
                }
                result.onSuccess {
                    removeMessageLocally(messageId)
                    loadMessages(silent = true)
                }.onFailure { e ->
                    if (isNotFoundError(e)) {
                        // Сообщение уже удалено на сервере (или id устарел) —
                        // тихо убираем его из ленты, ошибку не показываем.
                        removeMessageLocally(messageId)
                        loadMessages(silent = true)
                    } else {
                        _snackbar.value = "Не удалось удалить сообщение"
                    }
                }
            } catch (e: Exception) {
                if (isNotFoundError(e)) {
                    removeMessageLocally(messageId)
                    loadMessages(silent = true)
                } else {
                    _snackbar.value = "Не удалось удалить сообщение"
                }
            }
        }
    }

    /** Убирает сообщение из локального списка UI (сразу, без ожидания сети). */
    private fun removeMessageLocally(messageId: String) {
        _messages.value = _messages.value.filterNot { it.id == messageId }
        // Синхронно чистим и кэш Room, чтобы удалённое не вернулось при открытии.
        viewModelScope.launch {
            LocalCache.repository?.deleteMessage(currentChatId, messageId)
        }
    }

    /** Похожа ли ошибка на «сообщение не найдено» (HTTP 404). */
    private fun isNotFoundError(e: Throwable): Boolean {
        val msg = e.message ?: return false
        return msg.contains("404") || msg.contains("not found", ignoreCase = true)
    }

    /**
     * Поставить/снять реакцию на сообщение (toggle). Локально применяем сразу
     * (оптимистично), затем подтверждаем ответом сервера. Сетевой вызов обёрнут
     * в try/catch — ошибки показываются в Snackbar, не роняя приложение.
     */
    fun toggleReaction(messageId: String, emoji: String) {
        val uid = currentUid ?: authToken ?: return
        if (messageId.isBlank() || emoji.isBlank()) return
        // Оптимистичное локальное обновление реакции.
        _messages.value = _messages.value.map { m ->
            if (m.id == messageId) m.copy(reactions = m.reactions.toggleReaction(emoji, uid))
            else m
        }
        viewModelScope.launch {
            try {
                messageRepository.toggleReaction(messageId, emoji)
                    .onSuccess { loadMessages(silent = true) }
                    .onFailure {
                        _snackbar.value = it.message ?: "Ошибка реакции"
                        loadMessages(silent = true)
                    }
            } catch (e: Exception) {
                _snackbar.value = e.message ?: "Ошибка реакции"
                loadMessages(silent = true)
            }
        }
    }

    fun refreshMessages(silent: Boolean = false) {
        loadMessages(silent)
    }

    private fun MessageRepository.MessageResponse.toDomain(): Message {
        val isSystem = (this.type ?: "text") == "system"
        return Message(
            id = this.id ?: UUID.randomUUID().toString(),
            text = this.content ?: "",
            senderId = this.sender_firebase_uid ?: "unknown",
            timestamp = parseTimestamp(this.created_at),
            // «Моё» сообщение — то, чей отправитель совпадает с текущим
            // пользователем (его firebase_uid == токен), а не хардкод.
            // Системные сообщения не считаем «своими» (рисуются по центру).
            isSentByMe = !isSystem &&
                this.sender_firebase_uid != null &&
                this.sender_firebase_uid == currentUid,
            isRead = this.is_read ?: false,
            isSystem = isSystem,
            senderName = this.sender_name,
            senderAvatarUrl = this.sender_avatar_url,
            type = this.type ?: "text",
            mediaUrl = this.media_url,
            fileName = this.file_name,
            fileSize = this.file_size,
            mimeType = this.mime_type,
            durationSec = this.duration_sec,
            isEdited = this.is_edited ?: false,
            // Агрегированные реакции (пустой список, если их нет).
            reactions = (this.reactions ?: emptyList())
                .map { r ->
                    MessageReaction(
                        emoji = r.emoji ?: "",
                        count = r.count ?: 0,
                        userIds = r.user_ids ?: emptyList()
                    )
                }
                .filter { it.emoji.isNotBlank() }
        )
    }

    private fun parseTimestamp(dateStr: String?): Long {
        // Реальное время отправки из БД (ISO-8601 с микросекундами и offset).
        // Раньше SimpleDateFormat на таких строках падал → подставлялось текущее
        // время устройства (у всех сообщений было одно и то же время).
        return TimeUtils.parseIsoToMillis(dateStr) ?: System.currentTimeMillis()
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