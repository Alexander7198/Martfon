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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.martfon.domain.presentation.screens.ChatScreen
import com.example.martfon.domain.presentation.screens.HomeScreen
import com.example.martfon.ui.theme.MartfonTheme
import androidx.compose.foundation.clickable
import com.example.martfon.data.network.dto.DirectChatRequest
import com.example.martfon.data.network.retrofit.RetrofitInstance
import kotlinx.coroutines.launch



data class TestUser(
    val uid: String,
    val displayName: String,
    val phoneNumber: String = "",
    val status: String = "online"
)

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
                // Состояния навигации
                var currentUser by remember { mutableStateOf<TestUser?>(null) }
                var otherUser by remember { mutableStateOf<TestUser?>(null) }
                var openedChat by remember { mutableStateOf<OpenChat?>(null) }
                // Запрос «вернуться на главный экран и открыть вкладку Профиль»
                // (тап по себе в групповом чате).
                var openOwnProfileRequest by remember { mutableStateOf(false) }
                // Аватар текущего пользователя: обновляется из профиля (Этап 3),
                // сбрасывается при смене пользователя/выходе.
                var currentUserAvatarUrl by remember { mutableStateOf<String?>(null) }
                // Для открытия личного чата с участником группы (сетевой вызов).
                val scope = rememberCoroutineScope()

                // Список тестовых пользователей
                val testUsers = listOf(
                    TestUser(
                        uid = "test_user_123",
                        displayName = "User_123",
                        phoneNumber = "+79991234567",
                        status = "online"
                    ),
                    TestUser(
                        uid = "user_89892488093",
                        displayName = "User_8093",
                        phoneNumber = "+89892488093",
                        status = "online"
                    ),
                    TestUser(
                        uid = "test_user_456",
                        displayName = "User_456",
                        phoneNumber = "+79991234561",
                        status = "online"
                    ),
                    TestUser(
                        uid = "test_user_789",
                        displayName = "User_789",
                        phoneNumber = "+79991234562",
                        status = "online"
                    ),
                    TestUser(
                        uid = "test_user_001",
                        displayName = "User_001",
                        phoneNumber = "+79991234563",
                        status = "online"
                    )
                )

                val user = currentUser
                val chat = openedChat

                when {
                    // 1) Экран выбора тестового пользователя
                    user == null -> UserSelectionScreen(
                        users = testUsers,
                        onSelect = { selected ->
                            currentUser = selected
                            otherUser = testUsers.first { it.uid != selected.uid }
                            openedChat = null
                            currentUserAvatarUrl = null
                        }
                    )

                    // 2) Конкретный диалог (нижняя капсула скрыта)
                    chat != null -> ChatScreen(
                        chatId = chat.id,
                        firebaseToken = user.uid,
                        otherUserId = chat.otherUserId ?: otherUser?.uid ?: user.uid,
                        chatTitle = chat.title,
                        isGroup = chat.isGroup,
                        onBack = { openedChat = null },
                        onLogout = {
                            currentUser = null
                            otherUser = null
                            openedChat = null
                        },
                        onSwitchUser = { newUid ->
                            // Переключаемся на выбранного участника чата: он становится
                            // текущим пользователем, а его uid — токеном авторизации.
                            // ChatScreen перезагрузит сообщения и заголовок при смене токена.
                            val target = testUsers.firstOrNull { it.uid == newUid }
                            currentUser = target ?: TestUser(uid = newUid, displayName = newUid)
                        },
                        onOpenDirectChat = { peerUid, peerTitle ->
                            // Из шторки участников открываем личный чат с выбранным
                            // пользователем (сервер вернёт существующий или создаст новый).
                            scope.launch {
                                try {
                                    val resp = RetrofitInstance.messageApi.createDirectChat(
                                        "Bearer ${user.uid}",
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
                        onOpenChat = { newChatId, newTitle, newIsGroup ->
                            // Переход в другой чат (например, общая группа из профиля).
                            openedChat = OpenChat(newChatId, newTitle, null, newIsGroup)
                        },
                        onOpenOwnProfile = {
                            // Тап по себе: вернуться на главный экран и открыть
                            // вкладку «Профиль».
                            openedChat = null
                            openOwnProfileRequest = true
                        }
                    )

                    // 3) Главный экран с плавающей нижней капсулой
                    else -> HomeScreen(
                        currentUserName = user.displayName,
                        firebaseToken = user.uid,
                        currentUserAvatarUrl = currentUserAvatarUrl,
                        // Одноразовый запрос открыть вкладку «Профиль» (тап по себе в чате).
                        openProfileTab = openOwnProfileRequest,
                        onProfileTabConsumed = { openOwnProfileRequest = false },
                        // Смена имени/аватара в профиле → обновляем текущего пользователя
                        // и его аватар (имя/фото сразу видны и в списке чатов).
                        onProfileUpdated = { name, avatar ->
                            if (!name.isNullOrBlank()) {
                                currentUser = currentUser?.copy(displayName = name)
                            }
                            currentUserAvatarUrl = avatar
                        },
                        onOpenChat = { chatId, title, otherUserId, isGroup ->
                            openedChat = OpenChat(chatId, title, otherUserId, isGroup)
                        },
                        onLogout = {
                            currentUser = null
                            otherUser = null
                            openedChat = null
                            currentUserAvatarUrl = null
                        }
                    )
                }
            }
        }
    }
}


@Composable
private fun UserSelectionScreen(
    users: List<TestUser>,
    onSelect: (TestUser) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                "Выберите пользователя",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(bottom = 32.dp)
            )

            users.forEach { user ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .clickable { onSelect(user) },
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = user.displayName,
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = user.uid,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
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