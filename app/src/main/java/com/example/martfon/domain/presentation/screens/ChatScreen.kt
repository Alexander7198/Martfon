package com.example.martfon.domain.presentation.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.SwapHoriz  // Добавьте этот импорт
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.martfon.data.network.dto.ParticipantDto
import com.example.martfon.data.network.dto.UserDto
import com.example.martfon.domain.model.Message
import com.example.martfon.domain.util.TimeUtils
import com.example.martfon.presentation.viewmodels.ChatViewModel
import com.example.martfon.ui.theme.BrandPalette
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    chatId: String,
    firebaseToken: String,
    otherUserId: String,
    onLogout: () -> Unit,
    onSwitchUser: (String) -> Unit,  // Колбэк смены аккаунта: передаём uid выбранного участника чата
    // Открыть личный чат с участником (из шторки «Участники»); null — действие недоступно.
    onOpenDirectChat: ((userId: String, title: String) -> Unit)? = null,
    onBack: (() -> Unit)? = null,  // Возврат на главный экран (если открыт из списка чатов)
    chatTitle: String? = null,     // Название чата (для группы — название группы)
    isGroup: Boolean = false,      // Групповой чат
    viewModel: ChatViewModel = viewModel()
) {
    // Устанавливаем токен и chatId при открытии экрана.
    // Важно вызывать их в одном эффекте и в правильном порядке: сначала токен,
    // потом chatId (который вызывает loadMessages()). Иначе loadMessages()
    // мог стартовать до готовности токена и сообщения «пропадали».
    LaunchedEffect(firebaseToken, chatId) {
        viewModel.setAuthToken(firebaseToken)
        viewModel.setChatId(chatId)
        viewModel.loadChatHeader()
    }

    // Экран информации о чате (открывается по тапу на шапку).
    var showInfo by remember { mutableStateOf(false) }
    if (showInfo) {
        ChatInfoScreen(
            chatId = chatId,
            firebaseToken = firebaseToken,
            onBack = {
                showInfo = false
                // Возврат с экрана информации — обновляем аватар/название в шапке.
                viewModel.loadChatHeader()
            },
            onLeft = {
                // Пользователь вышел из группы — закрываем экран информации и
                // переписку, возвращаясь на главный экран (список чатов).
                showInfo = false
                onBack?.invoke()
            }
        )
        return
    }

    val headerTitle by viewModel.headerTitle.collectAsState()
    val headerAvatarUrl by viewModel.headerAvatarUrl.collectAsState()

    // Участники открытого чата — только для меню смены аккаунта по кнопке ⇄.
    val chatParticipants by viewModel.chatParticipants.collectAsState()
    val participantsLoading by viewModel.participantsLoading.collectAsState()

    // Производные данные шапки относительно ТЕКУЩЕГО пользователя: собеседник
    // личного чата и групповой признак с числом участников. После переключения
    // аккаунта (⇄) пересчитываются и не «залипают» на прежнем пользователе.
    val derivedOtherUserId by viewModel.otherUserId.collectAsState()
    val headerIsGroup by viewModel.isGroupChat.collectAsState()
    val participantCount by viewModel.participantCount.collectAsState()

    // Групповой чат: либо из параметра открытия, либо из деталей чата с сервера.
    val groupChat = isGroup || headerIsGroup

    // Действующий собеседник личного чата (для заголовка и онлайн-статуса).
    val peerId = if (groupChat) "" else (derivedOtherUserId ?: otherUserId)

    val messages by viewModel.messages.collectAsState()
    val newMessageText by viewModel.newMessageText.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val error by viewModel.error.collectAsState()

    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    // ===== СТАТУС =====
    LaunchedEffect(Unit) {
        viewModel.startStatusUpdates()
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.stopStatusUpdates()
        }
    }

    var otherUserStatus by remember { mutableStateOf<UserDto?>(null) }

    // Открыто меню переключения аккаунта (кнопка ⇄ в шапке).
    var showParticipantMenu by remember { mutableStateOf(false) }

    // Открыта шторка со списком участников группы (клик по «N участников, M в сети»).
    var showParticipantsSheet by remember { mutableStateOf(false) }

    LaunchedEffect(peerId, groupChat) {
        while (true) {
            if (groupChat) {
                // Живой счётчик участников и «N в сети» — периодически обновляем
                // детали чата (без индикатора загрузки на кнопке ⇄).
                viewModel.loadChatHeader(showLoading = false)
            } else if (peerId.isNotBlank()) {
                otherUserStatus = viewModel.getOtherUserStatus(peerId)
            }
            // Подтягиваем новые сообщения и статусы прочтения (✓ → ✓✓).
            viewModel.refreshMessages(silent = true)
            delay(10_000)
        }
    }

    // Автоскролл к последнему сообщению (вниз)
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            coroutineScope.launch {
                listState.animateScrollToItem(messages.size - 1)

                // Отмечаем как прочитанные
                viewModel.markMessagesAsRead()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Назад"
                            )
                        }
                    }
                },
                title = {
                    Row(
                        modifier = Modifier.clickable { showInfo = true },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Avatar(
                            title = headerTitle ?: chatTitle ?: getShortUid(peerId),
                            imageUrl = headerAvatarUrl,
                            size = 36.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = headerTitle ?: chatTitle
                                    ?: if (groupChat) "Групповой чат"
                                    else "Чат с: ${getShortUid(peerId)}",
                                fontWeight = FontWeight.SemiBold
                            )
                            if (groupChat && participantCount > 0) {
                                // «N участников, M в сети» — если кто-то онлайн,
                                // добавляем зелёную точку и выделяем цветом.
                                val onlineCount = chatParticipants.count {
                                    it.isOnline == true || it.status == "online"
                                }
                                // Строка статуса кликабельна — открывает список участников.
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.clickable { showParticipantsSheet = true }
                                ) {
                                    if (onlineCount > 0) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(BrandPalette.Online)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                    }
                                    Text(
                                        text = participantsLabel(participantCount),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    if (onlineCount > 0) {
                                        Text(
                                            text = ", ",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Text(
                                            text = "$onlineCount в сети",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = BrandPalette.Online,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            } else if (!groupChat && peerId.isNotBlank()) {
                                otherUserStatus?.let { user ->
                                    // Онлайн (status=='online' и свежий last_seen от
                                    // сервера) — зелёная точка + «в сети». Иначе —
                                    // человекочитаемое время последнего визита.
                                    val online = user.online
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(top = 2.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (online) BrandPalette.Online
                                                    else Color.Gray
                                                )
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (online) "в сети"
                                            else TimeUtils.formatLastSeen(user.lastSeen),
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                actions = {
                    // Кнопка смены аккаунта ⇄ — переключает ТОЛЬКО между участниками текущего чата.
                    Box {
                        IconButton(
                            onClick = { showParticipantMenu = true },
                            // Пока участники грузятся или список пуст — кнопка неактивна.
                            enabled = !participantsLoading && chatParticipants.isNotEmpty(),
                            modifier = Modifier.size(48.dp)
                        ) {
                            if (participantsLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.SwapHoriz,
                                    contentDescription = "Сменить аккаунт (участники чата)"
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showParticipantMenu,
                            onDismissRequest = { showParticipantMenu = false }
                        ) {
                            chatParticipants.forEach { participant ->
                                val uid = participant.firebaseUid
                                val isCurrent = uid != null && uid == firebaseToken
                                DropdownMenuItem(
                                    text = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            // Активного пользователя помечаем галочкой и цветом.
                                            if (isCurrent) {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = "Текущий пользователь",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                            }
                                            Column {
                                                Text(
                                                    text = participant.title,
                                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (isCurrent) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    }
                                                )
                                                if (participant.isAdmin) {
                                                    Text(
                                                        text = "Админ",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = BrandPalette.Muted
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    onClick = {
                                        showParticipantMenu = false
                                        // Переключаемся только если выбран ДРУГОЙ участник.
                                        if (uid != null && !isCurrent) {
                                            onSwitchUser(uid)
                                        }
                                    }
                                )
                            }
                        }
                    }

                    // Кнопка выхода
                    IconButton(onClick = onLogout) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                            contentDescription = "Выйти"
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Сообщения
            Box(modifier = Modifier.weight(1f)) {
                when {
                    isLoading && messages.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                    error != null && messages.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "Ошибка загрузки: $error",
                                    color = MaterialTheme.colorScheme.error
                                )
                                Button(
                                    onClick = { viewModel.refreshMessages() },
                                    modifier = Modifier.padding(top = 8.dp)
                                ) {
                                    Text("Повторить")
                                }
                            }
                        }
                    }
                    else -> {
                        LazyColumn(
                            state = listState,
                            reverseLayout = false,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 8.dp)
                        ) {
                            itemsIndexed(
                                items = messages,
                                key = { _, message -> message.id }
                            ) { index, message ->
                                val previous = messages.getOrNull(index - 1)
                                // Имя и аватарку показываем только у ПЕРВОГО сообщения
                                // в серии подряд от одного отправителя (в группе).
                                val showSenderInfo = groupChat &&
                                    !message.isSystem &&
                                    !message.isSentByMe &&
                                    (previous == null ||
                                        previous.isSystem ||
                                        previous.senderId != message.senderId)
                                MessageBubble(
                                    message = message,
                                    isGroup = groupChat,
                                    showSenderInfo = showSenderInfo,
                                    modifier = Modifier.animateItemPlacement()
                                )
                            }

                            item {
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                        }
                    }
                }
            }

            // Поле ввода
            MessageInput(
                newMessageText = newMessageText,
                onTextChange = { viewModel.updateMessageText(it) },
                onSendClick = {
                    viewModel.sendMessage()
                    coroutineScope.launch {
                        delay(100)
                        if (messages.isNotEmpty()) {
                            listState.animateScrollToItem(messages.size)
                        }
                    }
                },
                isEnabled = !isLoading && error == null && firebaseToken.isNotEmpty()
            )
        }
    }

    // Шторка со списком участников — открывается по клику на «N участников, M в сети».
    if (showParticipantsSheet && groupChat) {
        ParticipantsSheet(
            participants = chatParticipants,
            currentUserId = firebaseToken,
            onOpenDirectChat = onOpenDirectChat,
            onDismiss = { showParticipantsSheet = false }
        )
    }
}

// Вспомогательная функция для отображения короткого UID
fun getShortUid(uid: String): String {
    return when (uid) {
        "test_user_123" -> "User_123"
        "user_89892488093" -> "User_8093"
        "test_user_456" -> "User_456"
        "test_user_789" -> "User_789"
        "test_user_001" -> "User_001"
        else -> if (uid.length > 10) uid.take(10) + "..." else uid
    }
}

/**
 * Подпись количества участников в шапке группы с правильной падежной формой:
 * «1 участник», «2 участника», «5 участников».
 */
fun participantsLabel(count: Int): String {
    val mod100 = count % 100
    val mod10 = count % 10
    val word = when {
        mod100 in 11..14 -> "участников"
        mod10 == 1 -> "участник"
        mod10 in 2..4 -> "участника"
        else -> "участников"
    }
    return "$count $word"
}

@Composable
fun MessageBubble(
    message: Message,
    isGroup: Boolean = false,
    showSenderInfo: Boolean = false,
    modifier: Modifier = Modifier
) {
    // Системное событие группы — по центру, без пузыря и без статуса прочтения.
    if (message.isSystem) {
        SystemMessageItem(message = message, modifier = modifier)
        return
    }

    val isSentByMe = message.isSentByMe

    val bubbleColor = if (isSentByMe) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }

    val alignment = if (isSentByMe) Alignment.CenterEnd else Alignment.CenterStart

    // «HH:mm» — реальное время отправки (из created_at), в системной зоне.
    val timeText = remember(message.timestamp) { TimeUtils.formatClockTime(message.timestamp) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = alignment
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            // Мини-аватарка отправителя слева от входящего пузыря (только группа).
            // Для «продолжения» серии оставляем отступ — пузыри не «прыгают».
            if (isGroup && !isSentByMe) {
                if (showSenderInfo) {
                    Avatar(
                        title = message.senderName ?: message.senderId,
                        imageUrl = message.senderAvatarUrl,
                        size = 30.dp
                    )
                } else {
                    Spacer(modifier = Modifier.size(30.dp))
                }
                Spacer(modifier = Modifier.width(8.dp))
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = bubbleColor),
                shape = MaterialTheme.shapes.medium
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    // Имя отправителя над текстом (только у первого в серии, группа).
                    if (isGroup && !isSentByMe && showSenderInfo) {
                        Text(
                            text = message.senderName ?: message.senderId,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = senderNameColor(message.senderId)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                    }

                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium
                    )

                    // Нижняя строка с временем и галочками
                    Row(
                        modifier = Modifier
                            .align(Alignment.End)
                            .padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = timeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // Показываем галочки только для СВОИХ сообщений
                        if (isSentByMe) {
                            Spacer(modifier = Modifier.width(4.dp))

                            val (icon, color) = if (message.isRead) {
                                "✓✓" to Color(0xFF34B7F1) // Синий цвет (прочитано)
                            } else {
                                "✓" to MaterialTheme.colorScheme.onSurfaceVariant // Серый (отправлено)
                            }

                            Text(
                                text = icon,
                                style = MaterialTheme.typography.labelSmall,
                                color = color,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Системное событие группы: аккуратная полупрозрачная капсула по центру. */
@Composable
fun SystemMessageItem(
    message: Message,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ) {
            Text(
                text = message.text,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}

/** Палитра для имён отправителей (детерминированно по хешу sender_id). */
private val senderNamePalette = listOf(
    Color(0xFF5B5CE6), // индиго
    Color(0xFF2563EB), // синий
    Color(0xFF0D9488), // бирюзовый
    Color(0xFFDB2777), // розовый
    Color(0xFF9333EA), // фиолетовый
    Color(0xFFEA580C), // оранжевый
    Color(0xFF16A34A), // зелёный
    Color(0xFF0891B2), // голубой
    Color(0xFFDC2626)  // красный
)

/** Постоянный цвет имени участника (по стабильному хешу его sender_id). */
fun senderNameColor(senderId: String): Color {
    val idx = ((senderId.hashCode() % senderNamePalette.size) + senderNamePalette.size) %
        senderNamePalette.size
    return senderNamePalette[idx]
}

@Composable
fun MessageInput(
    newMessageText: String,
    onTextChange: (String) -> Unit,
    onSendClick: () -> Unit,
    isEnabled: Boolean = true
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = newMessageText,
            onValueChange = onTextChange,
            modifier = Modifier.weight(1f),
            placeholder = { Text("Введите сообщение...") },
            singleLine = true,
            enabled = isEnabled,
            shape = MaterialTheme.shapes.large
        )

        Spacer(modifier = Modifier.width(8.dp))

        val canSend = newMessageText.trim().isNotEmpty() && isEnabled

        FloatingActionButton(
            onClick = { if (canSend) onSendClick() },
            modifier = Modifier.size(48.dp),
            containerColor = if (canSend) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            }
        ) {
            Text(
                text = "➤",
                color = if (canSend) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.5f)
                }
            )
        }
    }
}

// Форматирование времени (created_at → «HH:mm», «был(а) ...») вынесено в
// com.example.martfon.domain.util.TimeUtils — единый источник для ChatScreen
// и ChatViewModel (java.time корректно разбирает микросекунды и offset).

/**
 * Шторка со списком участников группового чата.
 *
 * Сверху — те, кто сейчас в сети (зелёная точка + «в сети»); ниже — офлайн с
 * временем последнего визита ([TimeUtils.formatLastSeen]). По тапу на участника
 * (кроме себя) можно открыть с ним личный чат.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ParticipantsSheet(
    participants: List<ParticipantDto>,
    currentUserId: String,
    onOpenDirectChat: ((userId: String, title: String) -> Unit)?,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        val online = participants.filter { it.isOnline == true || it.status == "online" }
        val offline = participants.filterNot { it.isOnline == true || it.status == "online" }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "Участники группы",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = buildString {
                    append("${participants.size} участников")
                    if (online.isNotEmpty()) append(", ${online.size} в сети")
                },
                style = MaterialTheme.typography.bodySmall,
                color = BrandPalette.Muted
            )

            if (online.isNotEmpty()) {
                SectionLabel("В сети", BrandPalette.Online)
                online.forEach { p ->
                    ParticipantSheetRow(
                        participant = p,
                        isOnline = true,
                        isSelf = p.firebaseUid != null && p.firebaseUid == currentUserId,
                        onOpenDirectChat = onOpenDirectChat,
                        onDismiss = onDismiss
                    )
                }
            }

            if (offline.isNotEmpty()) {
                SectionLabel("Не в сети", BrandPalette.Muted)
                offline.forEach { p ->
                    ParticipantSheetRow(
                        participant = p,
                        isOnline = false,
                        isSelf = p.firebaseUid != null && p.firebaseUid == currentUserId,
                        onOpenDirectChat = onOpenDirectChat,
                        onDismiss = onDismiss
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String, color: Color) {
    Text(
        text = text,
        color = color,
        fontWeight = FontWeight.SemiBold,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
    )
}

@Composable
private fun ParticipantSheetRow(
    participant: ParticipantDto,
    isOnline: Boolean,
    isSelf: Boolean,
    onOpenDirectChat: ((userId: String, title: String) -> Unit)?,
    onDismiss: () -> Unit
) {
    val uid = participant.firebaseUid
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isSelf && uid != null) {
                if (uid != null && onOpenDirectChat != null) {
                    onOpenDirectChat(uid, participant.title)
                }
                onDismiss()
            }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(
            title = participant.title,
            imageUrl = participant.avatarUrl,
            size = 44.dp,
            isOnline = isOnline
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = participant.title,
                fontWeight = FontWeight.SemiBold,
                color = BrandPalette.OnSurface,
                maxLines = 1
            )
            Text(
                text = if (isOnline) "в сети" else TimeUtils.formatLastSeen(participant.lastSeen),
                style = MaterialTheme.typography.bodySmall,
                color = if (isOnline) BrandPalette.Online else BrandPalette.Muted
            )
        }
        if (isSelf) {
            Text(
                text = "вы",
                style = MaterialTheme.typography.labelSmall,
                color = BrandPalette.Muted
            )
        }
    }
}

