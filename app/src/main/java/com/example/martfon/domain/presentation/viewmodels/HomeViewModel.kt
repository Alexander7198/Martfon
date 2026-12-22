package com.example.martfon.domain.presentation.viewmodels

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.martfon.data.local.DeviceContact
import com.example.martfon.data.local.DeviceContacts
import com.example.martfon.data.local.LocalCache
import com.example.martfon.data.local.TokenStorage
import com.example.martfon.data.network.JwtUtils
import com.example.martfon.data.network.dto.ChatDto
import com.example.martfon.data.network.dto.DirectChatRequest
import com.example.martfon.data.network.dto.UserDto
import com.example.martfon.data.network.retrofit.RetrofitInstance
import com.example.martfon.domain.model.ChatPreview
import com.example.martfon.domain.model.ContactEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale

/** Результат сетевой загрузки списка чатов (`GET /api/chats`). */
private sealed interface ChatsFetch {
    /** Успех: список чатов (может быть пустым). */
    data class Ok(val chats: List<ChatPreview>) : ChatsFetch

    /** Нет сети / сервер недоступен (исключение или HTTP ≥ 500) — офлайн-режим. */
    data object Offline : ChatsFetch

    /** Сервер ответил HTTP 4xx — это не «офлайн», данные просто не трогаем. */
    data object Rejected : ChatsFetch
}

/**
 * Состояние главного экрана: список диалогов, поиск по ним и список
 * пользователей для вкладки «Контакты» / кнопки «Новый чат».
 *
 * Данные берутся с бэкенда (`GET /api/chats`, `GET /api/users`,
 * `POST /api/chats/direct`, `DELETE /api/chats/<id>`) для текущего
 * пользователя. Захардкоженных тестовых UUID нет: `chat_id` в БД имеет тип
 * UUID, поэтому подставлять строки вида `demo-1` нельзя — это ломает запрос
 * к PostgreSQL.
 */
class HomeViewModel : ViewModel() {

    private val apiService = RetrofitInstance.messageApi
    private var authToken: String? = null

    // ===== ЧАТЫ =====
    private val _chats = MutableStateFlow<List<ChatPreview>>(emptyList())
    val chats: StateFlow<List<ChatPreview>> = _chats.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    /**
     * Сеть недоступна, но на экране остаются сохранённые из Room данные.
     * Управляет ненавязчивой плашкой «Нет подключения».
     */
    private val _isOffline = MutableStateFlow(false)
    val isOffline: StateFlow<Boolean> = _isOffline.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isSearchActive = MutableStateFlow(false)
    val isSearchActive: StateFlow<Boolean> = _isSearchActive.asStateFlow()

    // ===== ЛЮДИ (глобальный поиск / экран нового чата) =====
    private val _people = MutableStateFlow<List<UserDto>>(emptyList())
    val people: StateFlow<List<UserDto>> = _people.asStateFlow()

    private val _isLoadingPeople = MutableStateFlow(false)
    val isLoadingPeople: StateFlow<Boolean> = _isLoadingPeople.asStateFlow()

    private val _peopleError = MutableStateFlow<String?>(null)
    val peopleError: StateFlow<String?> = _peopleError.asStateFlow()

    // ===== КОНТАКТЫ ТЕЛЕФОННОЙ КНИГИ =====
    private val _contacts = MutableStateFlow<List<ContactEntry>>(emptyList())
    val contacts: StateFlow<List<ContactEntry>> = _contacts.asStateFlow()

    private val _isLoadingContacts = MutableStateFlow(false)
    val isLoadingContacts: StateFlow<Boolean> = _isLoadingContacts.asStateFlow()

    // Контакты устройства и все пользователи сервера (для сопоставления).
    private var deviceContacts: List<DeviceContact> = emptyList()
    private var allServerUsers: List<UserDto> = emptyList()

    fun setAuthToken(token: String) {
        // Смена аккаунта (Step 5.3): список чатов/людей/контактов принадлежит
        // конкретному пользователю, поэтому полностью сбрасываем состояние —
        // новые данные подтянутся из кэша Room/сервера для нового владельца.
        if (token != authToken) {
            _chats.value = emptyList()
            _isLoading.value = false
            _isOffline.value = false
            _people.value = emptyList()
            _isLoadingPeople.value = false
            _peopleError.value = null
            _contacts.value = emptyList()
            _isLoadingContacts.value = false
            _searchQuery.value = ""
            _isSearchActive.value = false
        }
        authToken = token
    }

    fun openSearch() {
        _isSearchActive.value = true
    }

    fun closeSearch() {
        _isSearchActive.value = false
        _searchQuery.value = ""
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    /**
     * Перезагружает список чатов текущего пользователя с бэкенда.
     * Вызывается при каждом входе на главный экран, чтобы список диалогов
     * обновлялся после возврата из переписки.
     */
    fun refreshChats() {
        // Спиннер ставим синхронно (до чтения кэша) и ТОЛЬКО если показывать
        // нечего: при наличии кэша/прошлых данных список не мигает спиннером, а
        // на первом запуске нет вспышки «пустого экрана».
        if (_chats.value.isEmpty()) _isLoading.value = true
        viewModelScope.launch {
            val cache = LocalCache.repository
            // Действующий владелец кэша (firebase_uid). Если токен ещё не задан —
            // берём его из сохранённых настроек пользователя.
            val owner = ownerUid()

            // 1) Cache-First: сразу читаем Room (работает и без интернета).
            if (_chats.value.isEmpty() && cache != null && owner != null) {
                val cached = cache.getChats(owner)
                Log.d("RoomCache", "refreshChats: cache(owner='$owner') -> ${cached.size}")
                if (cached.isNotEmpty()) {
                    _chats.value = cached
                    _isLoading.value = false
                }
            }

            if (owner == null) {
                // Некуда читать/писать кэш и нечего синхронизировать.
                _isLoading.value = false
                return@launch
            }

            // 2) Фоновая синхронизация с сервером. При сетевой ошибке (нет
            //    интернета) уже показанный из Room список НЕ очищается — только
            //    включаем плашку «Нет подключения».
            when (val result = fetchChats(owner)) {
                is ChatsFetch.Ok -> {
                    _chats.value = result.chats
                    cache?.replaceChats(owner, result.chats)
                    _isOffline.value = false
                }
                ChatsFetch.Offline -> {
                    Log.e(
                        "RoomCache",
                        "refreshChats: нет сети — оставляем кэш (${_chats.value.size})"
                    )
                    _isOffline.value = true
                }
                ChatsFetch.Rejected -> {
                    // HTTP 4xx: сервер доступен, это не офлайн — данные не трогаем.
                    _isOffline.value = false
                }
            }
            _isLoading.value = false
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
     * Загружает людей из бэкенда (`GET /api/users`). При непустом [query]
     * сервер фильтрует по имени (display_name) и телефону (phone_number).
     */
    fun loadPeople(query: String? = null) {
        val token = authToken ?: return
        val search = query?.trim()?.takeIf { it.isNotEmpty() }
        viewModelScope.launch {
            _isLoadingPeople.value = true
            _peopleError.value = null
            try {
                val response = apiService.getUsers("Bearer $token", search)
                if (response.isSuccessful) {
                    _people.value = response.body().orEmpty()
                } else {
                    _peopleError.value = "Не удалось загрузить (${response.code()})"
                }
            } catch (e: Exception) {
                _peopleError.value = e.message ?: "Ошибка сети"
            } finally {
                _isLoadingPeople.value = false
            }
        }
    }

    // ===== Контакты телефонной книги =====

    /**
     * Загружает всех зарегистрированных пользователей (без поиска) — нужно,
     * чтобы сопоставить их с телефонной книгой устройства.
     */
    fun loadAllUsersForContacts() {
        val token = authToken ?: return
        viewModelScope.launch {
            _isLoadingContacts.value = true
            try {
                val response = apiService.getUsers("Bearer $token", null)
                if (response.isSuccessful) {
                    allServerUsers = response.body().orEmpty()
                }
            } catch (_: Exception) {
                // нет сети — сопоставлять нечего
            } finally {
                _isLoadingContacts.value = false
            }
            rebuildContacts()
        }
    }

    /** Читает телефонную книгу устройства и запускает сопоставление. */
    fun loadDeviceContacts(context: Context) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { DeviceContacts.read(appContext) }
            deviceContacts = list
            rebuildContacts()
        }
    }

    /**
     * Сопоставляет контакты книги с зарегистрированными пользователями по
     * последним 10 цифрам номера. Зарегистрированные показываются сверху.
     */
    private fun rebuildContacts() {
        if (deviceContacts.isEmpty()) {
            _contacts.value = emptyList()
            return
        }
        val byPhone = HashMap<String, UserDto>()
        for (u in allServerUsers) {
            val raw = u.phoneNumber
            if (!raw.isNullOrBlank()) {
                val key = DeviceContacts.normalize(raw)
                if (key.isNotEmpty()) byPhone[key] = u
            }
        }
        val entries = deviceContacts.mapNotNull { dc ->
            val key = dc.normalizedPhone
            if (key.isEmpty()) return@mapNotNull null
            val user = byPhone[key]
            ContactEntry(
                name = dc.name,
                phone = dc.phone,
                registeredUserId = user?.firebaseUid,
                registeredTitle = user?.displayName,
                avatarUrl = user?.avatarUrl
            )
        }
        _contacts.value = entries.sortedByDescending { it.isRegistered }
    }

    /**
     * Открывает личный чат с пользователем [targetUserId].
     *
     * Сервер (`POST /api/chats/direct`) сам решает: вернуть уже существующий
     * диалог или создать новый (дубликаты не плодятся). Готовый `chatId`
     * возвращается через [onResolved] для перехода в переписку.
     */
    fun startDirectChat(
        targetUserId: String,
        targetTitle: String,
        onResolved: (chatId: String, title: String, otherUserId: String) -> Unit
    ) {
        val token = authToken ?: return
        viewModelScope.launch {
            try {
                val response = apiService.createDirectChat(
                    "Bearer $token",
                    DirectChatRequest(targetUserId)
                )
                val dto = response.body()
                val chatId = dto?.id
                if (response.isSuccessful && !chatId.isNullOrBlank()) {
                    // Обновляем список чатов, чтобы диалог появился сразу.
                    (fetchChats(token) as? ChatsFetch.Ok)?.chats?.let { fresh ->
                        _chats.value = fresh
                        LocalCache.repository?.replaceChats(token, fresh)
                    }
                    onResolved(chatId, targetTitle, targetUserId)
                }
            } catch (_: Exception) {
                // Сервер недоступен — экран переписки не открываем.
            }
        }
    }

    /**
     * Создаёт групповой чат с выбранными участниками ([participantIds]).
     * Сервер добавляет создателя админом, остальных — участниками (member).
     * Готовый [chatId] возвращается через [onResolved] для перехода в чат.
     */
    fun createGroupChat(
        title: String,
        participantIds: List<String>,
        onResolved: (chatId: String, title: String) -> Unit
    ) {
        val token = authToken ?: return
        viewModelScope.launch {
            try {
                val body = ChatDto(
                    id = null,
                    name = title,
                    type = "group",
                    participantIds = participantIds
                )
                val response = apiService.createChat("Bearer $token", body)
                val dto = response.body()
                val chatId = dto?.id
                if (response.isSuccessful && !chatId.isNullOrBlank()) {
                    // Обновляем список чатов, чтобы группа появилась сразу.
                    (fetchChats(token) as? ChatsFetch.Ok)?.chats?.let { fresh ->
                        _chats.value = fresh
                        LocalCache.repository?.replaceChats(token, fresh)
                    }
                    onResolved(chatId, title)
                } else {
                    _peopleError.value = "Не удалось создать группу (${response.code()})"
                }
            } catch (e: Exception) {
                _peopleError.value = e.message ?: "Ошибка сети"
            }
        }
    }

    /** Удаляет чат. Сервер удалит его только если текущий пользователь — участник. */
    fun deleteChat(chatId: String) {
        val token = authToken ?: return
        viewModelScope.launch {
            try {
                val response = apiService.deleteChat("Bearer $token", chatId)
                if (response.isSuccessful) {
                    _chats.value = _chats.value.filterNot { it.id == chatId }
                    // Чистим и локальный кэш (чат + его сообщения).
                    LocalCache.repository?.deleteChat(token, chatId)
                }
            } catch (_: Exception) {
                // При ошибке оставляем чат в списке.
            }
        }
    }

    private suspend fun fetchChats(token: String): ChatsFetch {
        return try {
            val response = apiService.getChats("Bearer $token")
            when {
                response.isSuccessful ->
                    ChatsFetch.Ok(response.body().orEmpty().mapNotNull { it.toPreview() })
                response.code() >= 500 -> {
                    Log.e("RoomCache", "GET /api/chats → HTTP ${response.code()} (офлайн)")
                    ChatsFetch.Offline
                }
                else -> {
                    Log.e("RoomCache", "GET /api/chats → HTTP ${response.code()}")
                    ChatsFetch.Rejected
                }
            }
        } catch (e: Exception) {
            // IOException / UnknownHostException / ConnectException / таймаут.
            Log.e("RoomCache", "GET /api/chats failed: ${e.message}", e)
            ChatsFetch.Offline
        }
    }

    private fun ChatDto.toPreview(): ChatPreview? {
        // Без валидного id (UUID) чат открыть нельзя — отбрасываем такой элемент,
        // чтобы не отправлять в БД невалидный chat_id.
        val safeId = id?.takeIf { it.isNotBlank() } ?: return null
        val safeTitle = name?.takeIf { it.isNotBlank() } ?: "Без названия"
        return ChatPreview(
            id = safeId,
            title = safeTitle,
            avatarUrl = avatarUrl,
            // Превью последнего сообщения, которое сервер отдаёт в GET /api/chats.
            lastMessage = lastMessage.orEmpty(),
            timeMillis = parseTimestamp(lastMessageAt ?: updatedAt ?: createdAt),
            unreadCount = 0,
            isGroup = type == "group",
            // firebase_uid собеседника (для личных чатов) — нужен экрану переписки.
            otherUserId = otherFirebaseUid
        )
    }

    private fun parseTimestamp(raw: String?): Long {
        if (raw.isNullOrBlank()) return System.currentTimeMillis()
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd HH:mm:ss"
        )
        for (pattern in patterns) {
            try {
                val date = SimpleDateFormat(pattern, Locale.getDefault()).parse(raw)
                if (date != null) return date.time
            } catch (_: Exception) {
                // пробуем следующий формат
            }
        }
        return System.currentTimeMillis()
    }

}
