package com.example.martfon

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.martfon.data.local.SavedAccount
import com.example.martfon.data.local.TokenStorage
import com.example.martfon.data.network.SessionEvents
import com.example.martfon.data.network.dto.DirectChatRequest
import com.example.martfon.data.network.retrofit.RetrofitInstance
import com.example.martfon.domain.presentation.screens.AuthScreen
import com.example.martfon.domain.presentation.screens.ChatScreen
import com.example.martfon.domain.presentation.screens.HomeScreen
import com.example.martfon.ui.theme.MartfonTheme
import kotlinx.coroutines.launch



/** Открытый диалог (id чата + заголовок + собеседник для перехода из списка). */
private data class OpenChat(
    val id: String,
    val title: String,
    val otherUserId: String? = null,
    val isGroup: Boolean = false
)

class MainActivity : ComponentActivity() {

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Полностью прозрачные системные панели: контент и обои чата рисуются от
        // самого края экрана — под статус-баром и под кнопками навигации.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        // Принудительно прозрачные системные панели (без белых полос сверху/снизу).
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        // На Android 10+ убираем принудительную системную подложку под обоими барами,
        // иначе система рисует светлую/белую полосу поверх обоев чата.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }

        setContent {
            MartfonTheme {
                AppRoot()
            }
        }
    }
}

/** Результат проверки сохранённого JWT при старте приложения. */
private sealed interface SessionCheck {
    /** Токен валиден: сервер вернул профиль пользователя. */
    data class Valid(val name: String?, val avatarUrl: String?, val uid: String?) : SessionCheck
    /** Сервер вернул 401 — сессия отозвана/заблокирована (токен надо очистить). */
    data object Unauthorized : SessionCheck
    /** Сервер недоступен — работаем офлайн с сохранённой сессией. */
    data object Offline : SessionCheck
}

/** Проверяет сохранённый токен вызовом `GET /api/users/me`. */
private suspend fun validateSession(token: String): SessionCheck {
    return try {
        val resp = RetrofitInstance.messageApi.getMyProfile("Bearer $token")
        when {
            resp.isSuccessful -> {
                val u = resp.body()
                SessionCheck.Valid(u?.displayName, u?.avatarUrl, u?.firebaseUid)
            }
            resp.code() == 401 -> SessionCheck.Unauthorized
            else -> SessionCheck.Offline
        }
    } catch (_: Exception) {
        SessionCheck.Offline
    }
}

/**
 * Корень приложения: проверяет сохранённую сессию (JWT из [TokenStorage]) и
 * показывает экран входа [AuthScreen] либо главный экран [HomeScreen].
 */
@Composable
private fun AppRoot() {
    val context = LocalContext.current
    val tokenStorage = remember(context) { TokenStorage.get(context) }

    var checkingSession by remember { mutableStateOf(true) }
    var authToken by remember { mutableStateOf<String?>(null) }
    var currentUserName by remember { mutableStateOf("") }
    var currentUserAvatarUrl by remember { mutableStateOf<String?>(null) }
    var openedChat by remember { mutableStateOf<OpenChat?>(null) }
    var openOwnProfileRequest by remember { mutableStateOf(false) }
    // Режим добавления нового аккаунта (Step 5.3): поверх профиля открыт AuthScreen.
    var addingAccount by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // Применяет активный аккаунт из TokenStorage к состоянию экранов.
    fun applyActiveAccount() {
        val account = tokenStorage.activeAccount
        if (account == null) {
            authToken = null
            currentUserName = ""
            currentUserAvatarUrl = null
        } else {
            authToken = account.jwtToken
            currentUserName = account.displayName ?: ""
            currentUserAvatarUrl = account.avatarUrl
        }
        openedChat = null
    }

    // «Выйти»: удаляет ТОЛЬКО текущий аккаунт. Если остались другие —
    // мгновенно переключаемся на следующий, иначе открывается экран входа.
    fun handleLogout() {
        val activeUid = tokenStorage.uid
        if (activeUid != null) tokenStorage.removeAccount(activeUid) else tokenStorage.clear()
        addingAccount = false
        openOwnProfileRequest = false
        applyActiveAccount()
    }

    // 401 для активного аккаунта (сессия отозвана/заблокирована): удаляем только
    // этот невалидный аккаунт, переключаясь на оставшийся валидный (или на вход).
    fun handleUnauthorized(invalidToken: String) {
        val active = tokenStorage.activeAccount
        // Игнорируем «устаревшие» события: реагируем, только если 401 прилетел
        // именно по токену текущего активного аккаунта.
        if (active != null && active.jwtToken != invalidToken) return
        val uid = active?.uid
        if (uid != null) tokenStorage.removeAccount(uid) else tokenStorage.clear()
        applyActiveAccount()
    }

    // При старте валидируем сохранённый JWT активного аккаунта: нет токена или
    // 401 → этот аккаунт удаляется (переключаемся на другой/на экран входа).
    LaunchedEffect(Unit) {
        val saved = tokenStorage.token
        if (saved.isNullOrBlank()) {
            authToken = null
            checkingSession = false
            return@LaunchedEffect
        }
        when (val check = validateSession(saved)) {
            is SessionCheck.Valid -> {
                val existing = tokenStorage.activeAccount
                tokenStorage.saveAccount(
                    SavedAccount(
                        uid = check.uid ?: tokenStorage.uid ?: saved,
                        jwtToken = saved,
                        displayName = check.name ?: existing?.displayName,
                        avatarUrl = check.avatarUrl ?: existing?.avatarUrl,
                        identifier = existing?.identifier
                    )
                )
                applyActiveAccount()
            }
            SessionCheck.Unauthorized -> handleUnauthorized(saved)
            SessionCheck.Offline -> {
                authToken = saved
                currentUserName = tokenStorage.displayName ?: ""
                currentUserAvatarUrl = tokenStorage.avatarUrl
            }
        }
        checkingSession = false
    }

    // 401 во время работы приложения (любой защищённый запрос) → чистим аккаунт.
    LaunchedEffect(Unit) {
        SessionEvents.unauthorized.collect { invalidToken ->
            handleUnauthorized(invalidToken)
        }
    }

    val token = authToken
    when {
        // 1) Проверяем сохранённую сессию — короткий сплэш.
        checkingSession -> SplashScreen()

        // 2) Нет валидного токена — боевой экран входа (телефон/Email + код).
        token == null -> AuthScreen(
            onLoggedIn = { applyActiveAccount() }
        )

        // 3) Режим добавления нового аккаунта — экран входа поверх профиля.
        addingAccount -> AuthScreen(
            isAddingAccount = true,
            onBack = { addingAccount = false },
            onLoggedIn = {
                addingAccount = false
                applyActiveAccount()
            }
        )

        else -> {
            val chat = openedChat
            if (chat != null) {
                ChatScreen(
                    chatId = chat.id,
                    firebaseToken = token,
                    otherUserId = chat.otherUserId.orEmpty(),
                    chatTitle = chat.title,
                    isGroup = chat.isGroup,
                    onBack = { openedChat = null },
                    onLogout = { handleLogout() },
                    // Из шторки участников открываем личный чат с выбранным
                    // пользователем (сервер вернёт существующий или создаст новый).
                    onOpenDirectChat = { peerUid, peerTitle ->
                        scope.launch {
                            try {
                                val resp = RetrofitInstance.messageApi.createDirectChat(
                                    "Bearer $token",
                                    DirectChatRequest(peerUid)
                                )
                                val newChatId = resp.body()?.id
                                if (!newChatId.isNullOrBlank()) {
                                    openedChat = OpenChat(newChatId, peerTitle, peerUid, false)
                                }
                            } catch (_: Exception) {
                                // Нет сети — просто закрываем шторку.
                            }
                        }
                    },
                    // Переход в другой чат (например, общая группа из профиля).
                    onOpenChat = { newChatId, newTitle, newIsGroup ->
                        openedChat = OpenChat(newChatId, newTitle, null, newIsGroup)
                    },
                    // Тап по себе: вернуться на главный экран и открыть «Профиль».
                    onOpenOwnProfile = {
                        openedChat = null
                        openOwnProfileRequest = true
                    }
                )
            } else {
                HomeScreen(
                    currentUserName = currentUserName,
                    firebaseToken = token,
                    currentUserAvatarUrl = currentUserAvatarUrl,
                    openProfileTab = openOwnProfileRequest,
                    onProfileTabConsumed = { openOwnProfileRequest = false },
                    // Смена имени/аватара в профиле → обновляем имя/фото в капсуле
                    // и в защищённом хранилище сессии.
                    onProfileUpdated = { name, avatar ->
                        if (!name.isNullOrBlank()) currentUserName = name
                        currentUserAvatarUrl = avatar
                        tokenStorage.updateProfile(name ?: currentUserName, avatar)
                    },
                    onOpenChat = { chatId, title, otherUserId, isGroup ->
                        openedChat = OpenChat(chatId, title, otherUserId, isGroup)
                    },
                    onLogout = { handleLogout() },
                    // Мультиаккаунт (Step 5.3): переключение/добавление аккаунтов.
                    onAccountSwitched = { applyActiveAccount() },
                    onAddAccount = { addingAccount = true }
                )
            }
        }
    }
}

/** Сплэш на время проверки сохранённой сессии. */
@Composable
private fun SplashScreen() {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Martfon",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(16.dp))
                CircularProgressIndicator()
            }
        }
    }
}


@Preview(showBackground = true)
@Composable
fun AppPreview() {
    MartfonTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            // Для превью показываем просто текст
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text("Приложение запущено")
            }
        }
    }
}