package com.example.martfon.domain.presentation.viewmodels

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.martfon.data.local.DeviceContact
import com.example.martfon.data.local.DeviceContacts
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale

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
        val token = authToken ?: return
        viewModelScope.launch {
            _isLoading.value = true
            _chats.value = fetchChats(token)
            _isLoading.value = false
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
                    _chats.value = fetchChats(token)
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
                    _chats.value = fetchChats(token)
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
                }
            } catch (_: Exception) {
                // При ошибке оставляем чат в списке.
            }
        }
    }

    /** Получить список чатов с бэкенда. При ошибке сети возвращает пустой список. */
    private suspend fun fetchChats(token: String): List<ChatPreview> {
        return try {
            val response = apiService.getChats("Bearer $token")
            if (response.isSuccessful) {
                response.body().orEmpty().mapNotNull { it.toPreview() }
            } else {
                emptyList()
            }
        } catch (_: Exception) {
            // Нет сервера/сети — пустой список (UI покажет пустой экран).
            emptyList()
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
