package com.example.martfon.domain.presentation.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.martfon.R
import com.example.martfon.data.local.WallpaperPreferences
import com.example.martfon.data.network.ApiConfig
import com.example.martfon.data.network.dto.UserDto
import com.example.martfon.domain.model.ChatPreview
import com.example.martfon.domain.model.ContactEntry
import com.example.martfon.domain.presentation.viewmodels.HomeViewModel
import com.example.martfon.ui.theme.BrandPalette
import com.example.martfon.ui.theme.ChatWallpaper
import com.example.martfon.ui.theme.ChatWallpaperPreviewCard
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Вкладки главного экрана. */
enum class HomeTab(val title: String, val icon: ImageVector) {
    CHATS("Чаты", Icons.AutoMirrored.Filled.Chat),
    CONTACTS("Контакты", Icons.Filled.Person),
    SETTINGS("Настройки", Icons.Filled.Settings),
    PROFILE("Профиль", Icons.Filled.Person)
}

/**
 * Главный экран: плавающая нижняя капсула навигации, список чатов и кнопки справа.
 * Панель навигации показывается только здесь (на 4 главных вкладках) и скрывается
 * при входе в конкретный диалог, т.к. диалог — отдельный экран ([ChatScreen]).
 */
@Composable
fun HomeScreen(
    currentUserName: String,
    firebaseToken: String,
    onOpenChat: (chatId: String, title: String, otherUserId: String, isGroup: Boolean) -> Unit,
    onLogout: () -> Unit,
    currentUserAvatarUrl: String? = null,
    // Одноразовый запрос из MainActivity: открыть вкладку «Профиль» (тап по себе
    // в групповом чате). После переключения вкладки вызывается [onProfileTabConsumed].
    openProfileTab: Boolean = false,
    onProfileTabConsumed: () -> Unit = {},
    // Смена имени/аватара в профиле: обновляем имя/фото в капсуле и сообщаем наверх.
    onProfileUpdated: (displayName: String?, avatarUrl: String?) -> Unit = { _, _ -> },
    // Мультиаккаунт (Step 5.3): переключение на другой аккаунт и добавление нового.
    onAccountSwitched: () -> Unit = {},
    onAddAccount: () -> Unit = {},
    viewModel: HomeViewModel = viewModel()
) {
    // Токен + загрузка списка чатов. Эффект перезапускается при каждом
    // возвращении на этот экран (HomeScreen выходит из композиции при
    // открытии диалога), поэтому список чатов обновляется автоматически.
    LaunchedEffect(firebaseToken) {
        viewModel.setAuthToken(firebaseToken)
        viewModel.refreshChats()
    }

    val context = LocalContext.current
    // Обои чата: выбранный фон применяется во всех чатах и обновляется мгновенно
    // (общий StateFlow из SharedPreferences — см. WallpaperPreferences).
    val wallpaperPrefs = remember(context) { WallpaperPreferences.getInstance(context) }
    val selectedWallpaper by wallpaperPrefs.selected.collectAsState()
    var selectedTab by remember { mutableStateOf(HomeTab.CHATS) }

    // Одноразовый запрос из MainActivity: открыть вкладку «Профиль» (тап по себе
    // в групповом чате). После переключения сообщаем наверх, что запрос отработан.
    LaunchedEffect(openProfileTab) {
        if (openProfileTab) {
            selectedTab = HomeTab.PROFILE
            onProfileTabConsumed()
        }
    }

    // Локальные имя/аватар текущего пользователя: обновляются сразу после правки
    // в профиле (нижняя капсула и вкладка «Профиль» синхронны). Сбрасываются при
    // смене пользователя (ключ — входные параметры).
    var profileName by remember(currentUserName) { mutableStateOf(currentUserName) }
    var profileAvatar by remember(currentUserAvatarUrl) { mutableStateOf(currentUserAvatarUrl) }

    val chats by viewModel.chats.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val isSearchActive by viewModel.isSearchActive.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    // Сеть недоступна — на экране сохранённые из Room чаты (плашка).
    val isOffline by viewModel.isOffline.collectAsState()

    val people by viewModel.people.collectAsState()
    val isLoadingPeople by viewModel.isLoadingPeople.collectAsState()
    val peopleError by viewModel.peopleError.collectAsState()

    val contacts by viewModel.contacts.collectAsState()
    val isLoadingContacts by viewModel.isLoadingContacts.collectAsState()

    var showNewChat by remember { mutableStateOf(false) }
    var newChatQuery by remember { mutableStateOf("") }
    var newChatSelected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showGroupName by remember { mutableStateOf(false) }
    var chatPendingDelete by remember { mutableStateOf<ChatPreview?>(null) }

    // Глобальный поиск на вкладке «Чаты»: раздел «Люди» из GET /api/users?search=.
    LaunchedEffect(isSearchActive, searchQuery) {
        if (isSearchActive) {
            if (searchQuery.isNotEmpty()) delay(300)
            viewModel.loadPeople(searchQuery)
        }
    }

    // Экран «Новый чат» (FAB): список людей из GET /api/users.
    LaunchedEffect(showNewChat, newChatQuery) {
        if (showNewChat) {
            if (newChatQuery.isNotEmpty()) delay(300)
            viewModel.loadPeople(newChatQuery)
        }
    }

    // Разрешение на чтение телефонной книги (запрашивается на вкладке «Контакты»).
    var hasContactsPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasContactsPermission = granted
        if (granted) viewModel.loadDeviceContacts(context)
    }

    // Вкладка «Контакты»: пользователи сервера + чтение телефонной книги.
    LaunchedEffect(selectedTab, hasContactsPermission) {
        if (selectedTab == HomeTab.CONTACTS) {
            viewModel.loadAllUsersForContacts()
            if (hasContactsPermission) {
                viewModel.loadDeviceContacts(context)
            } else {
                contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
            }
        }
    }

    // Открыть личный чат с зарегистрированным пользователем по его uid.
    val openDirectChat: (userId: String, title: String) -> Unit = { userId, title ->
        if (userId.isNotBlank()) {
            viewModel.startDirectChat(userId, title) { chatId, resolvedTitle, otherId ->
                onOpenChat(chatId, resolvedTitle, otherId, false)
            }
        }
    }

    // Поиск по чатам в реальном времени.
    val filteredChats = remember(chats, searchQuery) {
        val query = searchQuery.trim()
        if (query.isEmpty()) {
            chats
        } else {
            chats.filter {
                it.title.contains(query, ignoreCase = true) ||
                    it.lastMessage.contains(query, ignoreCase = true)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BrandPalette.Background)
    ) {
        when (selectedTab) {
            HomeTab.CHATS -> ChatsTab(
                appName = stringResource(R.string.app_name),
                chats = filteredChats,
                people = people,
                isLoading = isLoading,
                isOffline = isOffline,
                isLoadingPeople = isLoadingPeople,
                isSearchActive = isSearchActive,
                searchQuery = searchQuery,
                onSearchQueryChange = { viewModel.updateSearchQuery(it) },
                onOpenSearch = { viewModel.openSearch() },
                onCloseSearch = { viewModel.closeSearch() },
                onChatClick = { chatId, title, otherUserId, isGroup ->
                    onOpenChat(chatId, title, otherUserId, isGroup)
                },
                onChatLongClick = { chatPendingDelete = it },
                onPersonClick = { user ->
                    openDirectChat(
                        user.firebaseUid.orEmpty(),
                        user.displayName ?: user.phoneNumber ?: "Без имени"
                    )
                }
            )

            HomeTab.CONTACTS -> ContactsTab(
                contacts = contacts,
                isLoading = isLoadingContacts,
                hasPermission = hasContactsPermission,
                onRequestPermission = {
                    contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                },
                onContactClick = { entry ->
                    openDirectChat(entry.registeredUserId.orEmpty(), entry.title)
                },
                onInvite = { entry -> shareInvite(context, entry) }
            )

            HomeTab.SETTINGS -> SettingsTab(
                selectedWallpaper = selectedWallpaper,
                onSelectWallpaper = { wallpaperPrefs.setSelected(it) }
            )

            HomeTab.PROFILE -> ProfileScreen(
                firebaseToken = firebaseToken,
                fallbackName = profileName,
                fallbackAvatarUrl = profileAvatar,
                onLogout = onLogout,
                onProfileUpdated = { name, avatar ->
                    if (!name.isNullOrBlank()) profileName = name
                    profileAvatar = avatar
                    onProfileUpdated(name, avatar)
                },
                onAccountSwitched = onAccountSwitched,
                onAddAccount = onAddAccount
            )
        }

        if (!showNewChat) {
            // Кнопка нового чата + маленькая кнопка камеры (только на вкладке «Чаты»).
            if (selectedTab == HomeTab.CHATS) {
                FloatingActionsColumn(
                    onNewChat = {
                        newChatQuery = ""
                        newChatSelected = emptySet()
                        showNewChat = true
                    },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(end = 20.dp, bottom = 104.dp)
                )
            }

            // Плавающая нижняя капсула навигации.
            FloatingCapsuleBar(
                selected = selectedTab,
                onSelect = { selectedTab = it },
                userName = profileName,
                avatarUrl = profileAvatar,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }

        // Диалог подтверждения удаления чата (по долгому нажатию на строку).
        chatPendingDelete?.let { target ->
            AlertDialog(
                onDismissRequest = { chatPendingDelete = null },
                title = { Text("Удалить чат?") },
                text = {
                    Text("Диалог «${target.title}» и вся переписка будут удалены безвозвратно.")
                },
                confirmButton = {
                    TextButton(onClick = {
                        viewModel.deleteChat(target.id)
                        chatPendingDelete = null
                    }) {
                        Text(
                            text = "Удалить",
                            color = Color(0xFFD32F2F),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { chatPendingDelete = null }) {
                        Text("Отмена")
                    }
                }
            )
        }

        // Экран создания нового чата (поверх всего) — открывается по FAB.
        if (showNewChat) {
            NewChatScreen(
                query = newChatQuery,
                people = people,
                isLoading = isLoadingPeople,
                error = peopleError,
                selected = newChatSelected,
                onQueryChange = { newChatQuery = it },
                onBack = {
                    showNewChat = false
                    newChatSelected = emptySet()
                },
                onToggle = { user ->
                    val uid = user.firebaseUid.orEmpty()
                    if (uid.isNotBlank()) {
                        newChatSelected = if (uid in newChatSelected)
                            newChatSelected - uid else newChatSelected + uid
                    }
                },
                onWrite = { user ->
                    showNewChat = false
                    newChatSelected = emptySet()
                    openDirectChat(
                        user.firebaseUid.orEmpty(),
                        user.displayName ?: user.phoneNumber ?: "Без имени"
                    )
                },
                onCreateGroup = { showGroupName = true }
            )
        }

        // Диалог ввода названия группы (после выбора нескольких собеседников).
        if (showGroupName) {
            GroupNameDialog(
                onDismiss = { showGroupName = false },
                onConfirm = { name ->
                    showGroupName = false
                    val ids = newChatSelected.toList()
                    viewModel.createGroupChat(name, ids) { chatId, title ->
                        showNewChat = false
                        newChatSelected = emptySet()
                        onOpenChat(chatId, title, "", true)
                    }
                }
            )
        }
    }
}

// ===== Вкладка «Чаты» =====

@Composable
private fun ChatsTab(
    appName: String,
    chats: List<ChatPreview>,
    people: List<UserDto>,
    isLoading: Boolean,
    isOffline: Boolean,
    isLoadingPeople: Boolean,
    isSearchActive: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onChatClick: (chatId: String, title: String, otherUserId: String, isGroup: Boolean) -> Unit,
    onChatLongClick: (ChatPreview) -> Unit,
    onPersonClick: (UserDto) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        if (isSearchActive) {
            SearchField(
                query = searchQuery,
                onQueryChange = onSearchQueryChange,
                onClose = onCloseSearch
            )
            // Поиск работает в двух секциях: «Мои чаты» и «Люди».
            SearchResults(
                chats = chats,
                people = people,
                isLoadingPeople = isLoadingPeople,
                query = searchQuery,
                onChatClick = onChatClick,
                onChatLongClick = onChatLongClick,
                onPersonClick = onPersonClick
            )
        } else {
            HomeTopBar(
                appName = appName,
                onSearchClick = onOpenSearch,
                onMenuClick = { /* TODO: меню из трёх точек */ }
            )

            // Ненавязчивая плашка «Нет подключения» — показаны данные из Room.
            if (isOffline) {
                OfflineBanner()
            }

            when {
                // Загрузка списка чатов с сервера.
                isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = BrandPalette.Indigo)
                    }
                }

                // У пользователя нет чатов (или сервер недоступен).
                chats.isEmpty() -> EmptyChatsState()

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 130.dp)
                    ) {
                        items(items = chats, key = { it.id }) { chat ->
                            ChatRow(
                                chat = chat,
                                onClick = {
                                    onChatClick(chat.id, chat.title, chat.otherUserId.orEmpty(), chat.isGroup)
                                },
                                onLongClick = { onChatLongClick(chat) }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Пустой экран списка чатов: показывается, когда у пользователя ещё нет
 * диалогов. Лаконичный текст без лишних кнопок.
 */
@Composable
private fun EmptyChatsState() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "У вас пока нет чатов",
            color = BrandPalette.Muted,
            fontSize = 16.sp
        )
    }
}

/**
 * Ненавязчивая плашка «Нет подключения»: показывается, когда сервер недоступен,
 * но на экране остаются сохранённые в Room чаты (данные не стираются).
 */
@Composable
private fun OfflineBanner() {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFFFFF4E5)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFFB020))
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Нет подключения — показаны сохранённые чаты",
                color = BrandPalette.OnSurface,
                fontSize = 12.sp
            )
        }
    }
}

/**
 * Результаты поиска по лупе на вкладке «Чаты»: сначала «Мои чаты»
 * (локальная фильтрация), затем «Люди» из `GET /api/users?search=`.
 */
@Composable
private fun SearchResults(
    chats: List<ChatPreview>,
    people: List<UserDto>,
    isLoadingPeople: Boolean,
    query: String,
    onChatClick: (chatId: String, title: String, otherUserId: String, isGroup: Boolean) -> Unit,
    onChatLongClick: (ChatPreview) -> Unit,
    onPersonClick: (UserDto) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 130.dp)
    ) {
        if (chats.isNotEmpty()) {
            item(key = "header_chats") { SectionHeader("Мои чаты") }
            items(items = chats, key = { "chat_${it.id}" }) { chat ->
                ChatRow(
                    chat = chat,
                    onClick = { onChatClick(chat.id, chat.title, chat.otherUserId.orEmpty(), chat.isGroup) },
                    onLongClick = { onChatLongClick(chat) }
                )
            }
        }

        if (people.isNotEmpty()) {
            item(key = "header_people") { SectionHeader("Люди") }
            items(
                items = people,
                key = { "user_${it.firebaseUid ?: it.id ?: it.hashCode()}" }
            ) { user ->
                PersonRow(user = user, onClick = { onPersonClick(user) })
            }
        }

        if (isLoadingPeople) {
            item(key = "loading_people") { LoadingRow() }
        }

        if (chats.isEmpty() && people.isEmpty() && !isLoadingPeople && query.isNotBlank()) {
            item(key = "empty_search") { EmptyHint("Ничего не найдено") }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        color = BrandPalette.Muted,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 6.dp)
    )
}

@Composable
private fun LoadingRow() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            color = BrandPalette.Indigo,
            modifier = Modifier.size(24.dp),
            strokeWidth = 2.dp
        )
    }
}

@Composable
private fun EmptyHint(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 40.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, color = BrandPalette.Muted, fontSize = 15.sp)
    }
}

@Composable
private fun HomeTopBar(
    appName: String,
    onSearchClick: () -> Unit,
    onMenuClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = appName,
            color = BrandPalette.Indigo,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onSearchClick) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = "Поиск",
                tint = BrandPalette.Indigo
            )
        }
        IconButton(onClick = onMenuClick) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = "Меню",
                tint = BrandPalette.Indigo
            )
        }
    }
}

@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onClose) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Закрыть поиск",
                tint = BrandPalette.Indigo
            )
        }
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.weight(1f),
            placeholder = { Text("Поиск чатов и людей") },
            singleLine = true,
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = BrandPalette.Muted
                )
            },
            shape = RoundedCornerShape(24.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = BrandPalette.Indigo,
                unfocusedBorderColor = BrandPalette.Border,
                cursorColor = BrandPalette.Indigo
            )
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatRow(
    chat: ChatPreview,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // Долгое нажатие — предложить удалить чат.
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(
            title = chat.title,
            imageUrl = chat.avatarUrl,
            size = 54.dp,
            isOnline = chat.isOnline
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = chat.title,
                color = BrandPalette.OnSurface,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = chat.lastMessage.ifBlank { "Нет сообщений" },
                color = BrandPalette.Muted,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = formatTime(chat.timeMillis),
                color = BrandPalette.Muted,
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            if (chat.unreadCount > 0) {
                UnreadBadge(chat.unreadCount)
            }
        }
    }
}

@Composable
private fun UnreadBadge(count: Int) {
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
            .clip(CircleShape)
            .background(BrandPalette.Indigo)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (count > 99) "99+" else count.toString(),
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

// ===== Аватар =====

/** Палитра фонов для аватарок-заглушек (когда нет картинки). */
private val AvatarColors = listOf(
    Color(0xFF5B5CE6),
    Color(0xFF7C3AED),
    Color(0xFF2563EB),
    Color(0xFF0EA5E9),
    Color(0xFFDB2777),
    Color(0xFF9333EA),
    Color(0xFF0D9488),
    Color(0xFFEA580C)
)

/**
 * Круглая аватарка. Если задан [imageUrl], показывается картинка (Coil);
 * иначе — инициал на цветном фоне. [isOnline] рисует зелёную точку.
 */
/** Тег для логов Coil (загрузка аватарок). */
private const val AVATAR_TAG = "ChatAvatar"

/**
 * Единый компонент круглой аватарки.
 *
 * Если задан непустой [imageUrl] — поверх заглушки грузится изображение через
 * Coil (`AsyncImage`, `ContentScale.Crop`, обрезка в круг). Явные ключи кэша
 * (`memoryCacheKey`/`diskCacheKey`) гарантируют, что при смене ссылки картинка
 * обновится, а не «залипнет» на старом кэше. Пока картинка грузится или если
 * загрузка упала — виден цветной круг с первой буквой [title]. Ошибка загрузки
 * пишется в Logcat (тег [AVATAR_TAG]) с полным `throwable`.
 */
@Composable
fun Avatar(
    title: String,
    imageUrl: String?,
    size: Dp,
    isOnline: Boolean = false
) {
    val initial = title.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    val backgroundColor = remember(title) { avatarColor(title) }
    val context = LocalContext.current

    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        // Цветной круг с первой буквой — фон и заглушка (загрузка/ошибка/нет URL).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(backgroundColor, backgroundColor.copy(alpha = 0.72f))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initial,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.4f).sp
            )
        }

        // Реальная картинка поверх заглушки.
        // Относительный путь `/api/...` (прокси аватарок) достраиваем до
        // абсолютного адреса нашего бэкенда — телефон качает с LAN, не с CDN.
        val resolvedUrl = ApiConfig.resolveMedia(imageUrl)
        if (!resolvedUrl.isNullOrBlank()) {
            val request = remember(resolvedUrl, context) {
                ImageRequest.Builder(context)
                    .data(resolvedUrl)
                    .crossfade(true)
                    // Отдельный ключ кэша на каждый URL — новая аватарка (новый URL)
                    // грузится заново, а не берётся из старого кэша.
                    .memoryCacheKey(resolvedUrl)
                    .diskCacheKey(resolvedUrl)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .listener(
                        onSuccess = { _, _ -> Log.d(AVATAR_TAG, "Загружено: $resolvedUrl") },
                        onError = { _, result ->
                            Log.e(AVATAR_TAG, "Не удалось загрузить: $resolvedUrl", result.throwable)
                        }
                    )
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape),
                contentScale = ContentScale.Crop
            )
        }

        if (isOnline) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(size * 0.28f)
                    .clip(CircleShape)
                    .background(BrandPalette.Online)
                    .border(width = 2.dp, color = BrandPalette.Surface, shape = CircleShape)
            )
        }
    }
}

private fun avatarColor(seed: String): Color {
    if (seed.isEmpty()) return AvatarColors.first()
    val index = (seed.hashCode().let { if (it < 0) -it else it }) % AvatarColors.size
    return AvatarColors[index]
}

/** Время последнего сообщения: сегодня — «HH:mm», иначе — «dd.MM». */
private fun formatTime(millis: Long): String {
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = millis }
    val sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
    val pattern = if (sameDay) "HH:mm" else "dd.MM"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(millis))
}

// ===== Плавающая нижняя капсула =====

@Composable
private fun FloatingCapsuleBar(
    selected: HomeTab,
    onSelect: (HomeTab) -> Unit,
    userName: String,
    avatarUrl: String?,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(68.dp),
        shape = RoundedCornerShape(34.dp),
        color = BrandPalette.Surface,
        border = BorderStroke(1.dp, BrandPalette.Border),
        shadowElevation = 12.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            HomeTab.values().forEach { tab ->
                CapsuleTabItem(
                    tab = tab,
                    selected = tab == selected,
                    userName = userName,
                    avatarUrl = avatarUrl,
                    onClick = { onSelect(tab) }
                )
            }
        }
    }
}

@Composable
private fun CapsuleTabItem(
    tab: HomeTab,
    selected: Boolean,
    userName: String,
    avatarUrl: String?,
    onClick: () -> Unit
) {
    val contentColor = if (selected) BrandPalette.IndigoDark else BrandPalette.Muted
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(22.dp))
            .background(if (selected) BrandPalette.Lavender else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (tab == HomeTab.PROFILE) {
            // На вкладке профиля вместо иконки — круглая мини-аватарка пользователя.
            Avatar(
                title = userName.ifBlank { "Я" },
                imageUrl = avatarUrl,
                size = 24.dp
            )
        } else {
            Icon(
                imageVector = tab.icon,
                contentDescription = tab.title,
                tint = contentColor,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = tab.title,
            color = contentColor,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

// ===== Плавающие кнопки справа над капсулой =====

@Composable
private fun FloatingActionsColumn(
    onNewChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End
    ) {
        // Маленькая белая кнопка камеры.
        Surface(
            shape = CircleShape,
            color = BrandPalette.Surface,
            border = BorderStroke(1.dp, BrandPalette.Border),
            shadowElevation = 6.dp,
            modifier = Modifier
                .size(44.dp)
                .clickable { /* TODO: камера */ }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.PhotoCamera,
                    contentDescription = "Камера",
                    tint = BrandPalette.Indigo,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        // Круглая кнопка нового чата — открывает список пользователей.
        Surface(
            shape = CircleShape,
            color = BrandPalette.Indigo,
            shadowElevation = 8.dp,
            modifier = Modifier
                .size(56.dp)
                .clickable(onClick = onNewChat)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = "Новый чат",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

// ===== Люди (строка пользователя) =====

/** Строка человека (зарегистрированного пользователя): поиск и «Новый чат». */
@Composable
private fun PersonRow(
    user: UserDto,
    onClick: () -> Unit
) {
    val title = user.displayName ?: user.phoneNumber ?: "Без имени"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(
            title = title,
            imageUrl = user.avatarUrl,
            size = 48.dp,
            isOnline = user.status == "online"
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = BrandPalette.OnSurface,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val phone = user.phoneNumber
            if (!phone.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = phone,
                    color = BrandPalette.Muted,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

// ===== Экран «Новый чат» (открывается по FAB) =====

@Composable
private fun NewChatScreen(
    query: String,
    people: List<UserDto>,
    isLoading: Boolean,
    error: String?,
    selected: Set<String>,
    onQueryChange: (String) -> Unit,
    onBack: () -> Unit,
    onToggle: (UserDto) -> Unit,
    onWrite: (UserDto) -> Unit,
    onCreateGroup: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BrandPalette.Background)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Назад",
                    tint = BrandPalette.Indigo
                )
            }
            Text(
                text = "Новый чат",
                color = BrandPalette.Indigo,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp
            )
        }

        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            placeholder = { Text("Поиск по имени или телефону") },
            singleLine = true,
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = BrandPalette.Muted
                )
            },
            shape = RoundedCornerShape(24.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = BrandPalette.Indigo,
                unfocusedBorderColor = BrandPalette.Border,
                cursorColor = BrandPalette.Indigo
            )
        )

        Spacer(modifier = Modifier.height(8.dp))

        when {
            isLoading && people.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = BrandPalette.Indigo)
                }
            }

            error != null && people.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(text = error, color = BrandPalette.Muted, fontSize = 15.sp)
                }
            }

            people.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(text = "Никого не найдено", color = BrandPalette.Muted, fontSize = 15.sp)
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(
                        items = people,
                        key = { it.firebaseUid ?: it.id ?: it.hashCode() }
                    ) { user ->
                        SelectablePersonRow(
                            user = user,
                            selected = selected.contains(user.firebaseUid.orEmpty()),
                            onToggle = { onToggle(user) }
                        )
                    }
                }
            }
        }

        // Нижняя панель действий появляется, когда выбран хотя бы один человек.
        if (selected.isNotEmpty()) {
            SelectionActionsBar(
                selectedCount = selected.size,
                singleSelectedUser = if (selected.size == 1)
                    people.firstOrNull { selected.contains(it.firebaseUid.orEmpty()) } else null,
                onWrite = onWrite,
                onCreateGroup = onCreateGroup
            )
        }
    }
}

// ===== Нижняя панель выбора и строки выбора (новый чат/группа) =====

/** Нижняя панель на экране нового чата: «Написать» (для одного) / «Создать группу». */
@Composable
private fun SelectionActionsBar(
    selectedCount: Int,
    singleSelectedUser: UserDto?,
    onWrite: (UserDto) -> Unit,
    onCreateGroup: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = BrandPalette.Surface,
        border = BorderStroke(1.dp, BrandPalette.Border),
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Выбрано: $selectedCount",
                color = BrandPalette.Muted,
                fontSize = 14.sp,
                modifier = Modifier.weight(1f)
            )
            if (singleSelectedUser != null) {
                TextButton(onClick = { onWrite(singleSelectedUser) }) {
                    Text("Написать", color = BrandPalette.Indigo, fontWeight = FontWeight.SemiBold)
                }
            }
            Button(
                onClick = onCreateGroup,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = BrandPalette.Indigo)
            ) {
                Text("Создать группу ($selectedCount)")
            }
        }
    }
}

/** Строка пользователя с возможностью множественного выбора (для группы). */
@Composable
private fun SelectablePersonRow(
    user: UserDto,
    selected: Boolean,
    onToggle: () -> Unit
) {
    val title = user.displayName ?: user.phoneNumber ?: "Без имени"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(
            title = title,
            imageUrl = user.avatarUrl,
            size = 48.dp,
            isOnline = user.status == "online"
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = BrandPalette.OnSurface,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val phone = user.phoneNumber
            if (!phone.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = phone,
                    color = BrandPalette.Muted,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (selected) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(BrandPalette.Indigo),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "Выбрано",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/** Диалог ввода названия группы. */
@Composable
private fun GroupNameDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Название группы") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                placeholder = { Text("Введите название группы") }
            )
        },
        confirmButton = {
            TextButton(onClick = { if (text.isNotBlank()) onConfirm(text.trim()) }) {
                Text("Создать")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

// ===== Вкладка «Контакты» / список пользователей =====

/**
 * Список реальных пользователей из бэкенда (`GET /api/users`) для вкладки
 * «Контакты» и кнопки «Новый чат». Клик по пользователю открывает личный чат.
 */
@Composable
private fun ContactsTab(
    contacts: List<ContactEntry>,
    isLoading: Boolean,
    hasPermission: Boolean,
    onRequestPermission: () -> Unit,
    onContactClick: (ContactEntry) -> Unit,
    onInvite: (ContactEntry) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Text(
            text = "Контакты",
            color = BrandPalette.Indigo,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 8.dp)
        )

        when {
            !hasPermission -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Нет доступа к контактам",
                            color = BrandPalette.OnSurface,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 18.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Разрешите доступ, чтобы найти друзей в приложении",
                            color = BrandPalette.Muted,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        OutlinedButton(
                            onClick = onRequestPermission,
                            modifier = Modifier.height(48.dp),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, BrandPalette.Indigo)
                        ) {
                            Text(
                                text = "Разрешить",
                                color = BrandPalette.Indigo,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            isLoading && contacts.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = BrandPalette.Indigo)
                }
            }

            contacts.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Контакты не найдены",
                        color = BrandPalette.Muted,
                        fontSize = 15.sp
                    )
                }
            }

            else -> {
                val registered = contacts.filter { it.isRegistered }
                val others = contacts.filterNot { it.isRegistered }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 130.dp)
                ) {
                    if (registered.isNotEmpty()) {
                        item(key = "header_registered") { SectionHeader("В приложении") }
                        items(
                            items = registered,
                            key = { "reg_${it.registeredUserId ?: it.phone}" }
                        ) { entry ->
                            PhoneContactRow(
                                entry = entry,
                                onClick = { onContactClick(entry) },
                                onInvite = { onInvite(entry) }
                            )
                        }
                    }
                    if (others.isNotEmpty()) {
                        item(key = "header_invite") { SectionHeader("Пригласить в Martfon") }
                        items(
                            items = others,
                            key = { "inv_${it.phone}" }
                        ) { entry ->
                            PhoneContactRow(
                                entry = entry,
                                onClick = {},
                                onInvite = { onInvite(entry) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhoneContactRow(
    entry: ContactEntry,
    onClick: () -> Unit,
    onInvite: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = entry.isRegistered, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(
            title = entry.title,
            imageUrl = entry.avatarUrl,
            size = 48.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.title,
                color = BrandPalette.OnSurface,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = entry.phone,
                color = BrandPalette.Muted,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (entry.isRegistered) {
            Text(
                text = "Написать",
                color = BrandPalette.Indigo,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp
            )
        } else {
            OutlinedButton(
                onClick = onInvite,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, BrandPalette.Indigo),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "Пригласить",
                    color = BrandPalette.Indigo,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

/** Системный «Поделиться», чтобы пригласить контакт из телефонной книги. */
private fun shareInvite(context: Context, entry: ContactEntry) {
    val text = "Привет! Я пользуюсь мессенджером Martfon. Присоединяйся, чтобы общаться!"
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Пригласить в Martfon"))
}

// ===== Вкладка «Настройки» =====

/**
 * Экран настроек. Секция «Оформление» → «Фон чата»: сетка 2×2 с мини-превью
 * всех обоев ([ChatWallpaperPreviewCard]). Тап по карточке сразу сохраняет выбор
 * (см. [WallpaperPreferences]) — фон обновляется во всех чатах мгновенно.
 */
@Composable
private fun SettingsTab(
    selectedWallpaper: ChatWallpaper,
    onSelectWallpaper: (ChatWallpaper) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "Настройки",
            color = BrandPalette.Indigo,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = "Оформление",
            color = BrandPalette.Muted,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Фон чата",
            color = BrandPalette.OnSurface,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "Выберите обои — они применятся во всех чатах.",
            color = BrandPalette.Muted,
            fontSize = 13.sp
        )
        Spacer(modifier = Modifier.height(12.dp))

        // Сетка 2×2 с обоями (по две карточки в ряд).
        ChatWallpaper.values().toList().chunked(2).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                rowItems.forEach { wallpaper ->
                    ChatWallpaperPreviewCard(
                        wallpaper = wallpaper,
                        selected = wallpaper == selectedWallpaper,
                        onClick = { onSelectWallpaper(wallpaper) },
                        modifier = Modifier.weight(1f)
                    )
                }
                // Ровняем неполную последнюю строку спейсером.
                repeat(2 - rowItems.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        Spacer(modifier = Modifier.height(120.dp))
    }
}

// ===== Экраны-заглушки вкладок =====

@Composable
private fun PlaceholderTab(
    title: String,
    subtitle: String,
    icon: ImageVector
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = title,
            color = BrandPalette.Indigo,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            modifier = Modifier.align(Alignment.Start)
        )
        Spacer(modifier = Modifier.weight(1f))
        Box(
            modifier = Modifier
                .size(96.dp)
                .clip(CircleShape)
                .background(BrandPalette.Lavender),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = BrandPalette.Indigo,
                modifier = Modifier.size(44.dp)
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = subtitle,
            color = BrandPalette.Muted,
            fontSize = 15.sp
        )
        Spacer(modifier = Modifier.weight(1f))
    }
}

@Composable
private fun ProfileTab(
    userName: String,
    avatarUrl: String?,
    onLogout: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "Профиль",
            color = BrandPalette.Indigo,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            modifier = Modifier.align(Alignment.Start)
        )
        Spacer(modifier = Modifier.height(36.dp))
        Avatar(
            title = userName.ifBlank { "Я" },
            imageUrl = avatarUrl,
            size = 104.dp
        )
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = userName.ifBlank { "Гость" },
            color = BrandPalette.OnSurface,
            fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "В сети",
            color = BrandPalette.Online,
            fontSize = 14.sp
        )
        Spacer(modifier = Modifier.weight(1f))
        OutlinedButton(
            onClick = onLogout,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, BrandPalette.Border)
        ) {
            Text(
                text = "Выйти",
                color = BrandPalette.Indigo,
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(modifier = Modifier.height(120.dp))
    }
}





