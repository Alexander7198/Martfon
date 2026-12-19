package com.example.martfon.domain.presentation.screens

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.SwapHoriz  // Добавьте этот импорт
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.martfon.data.local.WallpaperPreferences
import com.example.martfon.data.network.ApiConfig
import com.example.martfon.data.network.dto.ParticipantDto
import com.example.martfon.data.network.dto.UserDto
import com.example.martfon.domain.model.Message
import com.example.martfon.domain.model.MessageReaction
import com.example.martfon.domain.model.QUICK_REACTIONS
import com.example.martfon.domain.util.MediaUtils
import com.example.martfon.domain.util.TimeUtils
import com.example.martfon.presentation.viewmodels.ChatViewModel
import com.example.martfon.ui.theme.BrandPalette
import com.example.martfon.ui.theme.ChatWallpaper
import com.example.martfon.ui.theme.ChatWallpaperBackground
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.Manifest
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.os.Build
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import android.view.TextureView
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.video.Recorder
import androidx.camera.video.VideoCapture
import androidx.camera.view.PreviewView
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.example.martfon.domain.util.AudioRecorder
import com.example.martfon.domain.util.RecordMode
import com.example.martfon.domain.util.VideoNoteRecorder
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.withTimeoutOrNull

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
    // Открыть другой чат по id (из вкладки «Общие группы» профиля пользователя).
    onOpenChat: ((chatId: String, title: String, isGroup: Boolean) -> Unit)? = null,
    // Тап по себе (своё имя/аватар в группе): перейти на свою вкладку «Профиль».
    onOpenOwnProfile: (() -> Unit)? = null,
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

    // Экран информации о чате (открывается по тапу на шапку группы).
    var showInfo by remember { mutableStateOf(false) }
    // Профиль пользователя (открывается по тапу на аватар/имя в чате и на
    // участника в информации о чате). null — экран закрыт.
    var profileUserId by remember { mutableStateOf<String?>(null) }

    // Экран профиля собеседника/участника — поверх чата.
    val profileTarget = profileUserId
    if (profileTarget != null) {
        UserProfileScreen(
            userId = profileTarget,
            firebaseToken = firebaseToken,
            onBack = { profileUserId = null },
            // «Чат» — открыть/создать личный чат с этим пользователем.
            onOpenChat = { uid, title ->
                profileUserId = null
                onOpenDirectChat?.invoke(uid, title)
            },
            // «Общие группы» — переход в общий групповой чат.
            onOpenGroup = { groupId, groupTitle ->
                profileUserId = null
                onOpenChat?.invoke(groupId, groupTitle, true)
            }
        )
        return
    }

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
            },
            // Тап по участнику группы — открываем его профиль (себя — своя вкладка).
            onOpenUserProfile = { uid ->
                showInfo = false
                if (uid == firebaseToken) onOpenOwnProfile?.invoke()
                else profileUserId = uid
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
    val isUploadingMedia by viewModel.isUploadingMedia.collectAsState()
    // Сеть недоступна — на экране сохранённые из Room сообщения (плашка).
    val offline by viewModel.isOffline.collectAsState()

    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    val context = LocalContext.current

    // Обои чата: выбранный в настройках фон применяется ко всем чатам и
    // обновляется мгновенно (общий StateFlow из SharedPreferences).
    val wallpaperPrefs = remember { WallpaperPreferences.getInstance(context) }
    val wallpaper by wallpaperPrefs.selected.collectAsState()

    // Высота плавающей шапки (статус-бар + капсула 46.dp + отступы 8/8) — верхний
    // contentPadding списка: первые сообщения показываются под шапкой, а при
    // прокрутке уходят ПОД неё (фон верхней области прозрачный).
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarsBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listTopPadding = statusBarTop + 62.dp

    // Вложение, выбранное для отправки. Пока оно задано — показываем диалог
    // предпросмотра с полем «Добавить подпись...» и кнопкой «Отправить».
    var pendingMedia by remember { mutableStateOf<PendingMedia?>(null) }

    // Выбор фото из галереи: сначала предпросмотр с подписью, потом отправка.
    val pickImage = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val bytes = readUriBytes(context, uri)
        if (bytes == null || bytes.isEmpty()) {
            Toast.makeText(context, "Не удалось прочитать изображение", Toast.LENGTH_LONG).show()
            return@rememberLauncherForActivityResult
        }
        val name = queryDisplayName(context, uri) ?: "photo.jpg"
        val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
        pendingMedia = PendingMedia(bytes, name, mime, isImage = true)
    }

    // Выбор документа: сначала предпросмотр с подписью, потом отправка.
    val pickFile = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val bytes = readUriBytes(context, uri)
        if (bytes == null || bytes.isEmpty()) {
            Toast.makeText(context, "Не удалось прочитать файл", Toast.LENGTH_LONG).show()
            return@rememberLauncherForActivityResult
        }
        val name = queryDisplayName(context, uri) ?: "document"
        val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
        pendingMedia = PendingMedia(bytes, name, mime, isImage = false)
    }

    // ===== ЗАПИСЬ: ГОЛОСОВЫЕ СООБЩЕНИЯ И ВИДЕО-КРУЖОЧКИ =====
    // Режим круглой кнопки: микрофон (голосовое) или камера (видео-кружочек).
    var recordMode by remember { mutableStateOf(RecordMode.Voice) }
    // Идёт ли запись; таймер записи (мс от старта) для капсулы/оверлея.
    var isRecording by remember { mutableStateOf(false) }
    var recordElapsedMs by remember { mutableStateOf(0L) }
    var recordStartedAt by remember { mutableStateOf(0L) }
    // Идёт финализация/отправка видео-кружочка: ждём готовый MP4 (moov) и
    // показываем индикатор отправки, не блокируя UI-поток.
    var isSendingVideo by remember { mutableStateOf(false) }

    // Рекордеры создаются один раз на время жизни экрана.
    val audioRecorder = remember { AudioRecorder(context.applicationContext) }
    val videoRecorder = remember { VideoNoteRecorder(context.applicationContext) }
    // Use case записи видео создаётся заранее — оверлей лишь привязывает камеру.
    val videoCapture = remember { videoRecorder.buildUseCase() }

    // Активна запись видео-кружочка (размытие фона + оверлей-кружок).
    val videoActive = isRecording && recordMode == RecordMode.Video

    // Разовое сообщение-ошибка из ViewModel → Toast (приложение не падает).
    val snackbarText by viewModel.snackbar.collectAsState()
    LaunchedEffect(snackbarText) {
        snackbarText?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.consumeSnackbar()
        }
    }

    // Старт записи в текущем режиме (голос — сразу; видео — снимет оверлей).
    fun startRecording() {
        if (isRecording) return
        recordElapsedMs = 0L
        recordStartedAt = SystemClock.uptimeMillis()
        if (recordMode == RecordMode.Voice) {
            if (audioRecorder.start() == null) {
                Toast.makeText(context, "Не удалось начать запись", Toast.LENGTH_SHORT).show()
                return
            }
        }
        isRecording = true
    }

    // Завершение записи: send=true — отправить, false — отменить.
    // Всё обёрнуто в try/catch: чтение файла/остановка рекордера не должны
    // приводить к FATAL EXCEPTION при малейшем сбое (файл ещё дописывается,
    // рекордер уже остановлен и т.п.) — вместо этого показываем подсказку.
    fun finishRecording(send: Boolean) {
        if (!isRecording) return
        isRecording = false
        try {
            when (recordMode) {
                RecordMode.Voice -> {
                    if (!send) {
                        audioRecorder.cancel()
                    } else {
                        val res = audioRecorder.stop()
                        if (res == null) {
                            Toast.makeText(context, "Запись слишком короткая", Toast.LENGTH_SHORT).show()
                        } else {
                            val (file, seconds) = res
                            val bytes = runCatching { file.readBytes() }.getOrNull()
                            if (bytes == null || bytes.isEmpty()) {
                                runCatching { file.delete() }
                                Toast.makeText(context, "Не удалось прочитать запись", Toast.LENGTH_SHORT).show()
                            } else {
                                // Мгновенный кэш отправителя: кладём локальную
                                // запись под тем же именем, что вернёт сервер в
                                // `file_name`, — голосовое откроется за 0 сек.
                                MediaUtils.cacheLocalFile(context, file.name, file)
                                viewModel.sendVoice(
                                    bytes, file.name,
                                    MediaUtils.VOICE_MIME, maxOf(seconds, 1)
                                )
                            }
                        }
                    }
                }
                RecordMode.Video -> {
                    if (!send) {
                        videoRecorder.cancel()
                    } else {
                        // Финализация MP4 (дописывание атома `moov`) и чтение
                        // файла выполняются асинхронно (stop() — suspend), чтобы
                        // не блокировать UI-поток. Пока идёт финализация/загрузка,
                        // показываем индикатор отправки.
                        isSendingVideo = true
                        coroutineScope.launch {
                            try {
                                val file = videoRecorder.stop()
                                val seconds = videoRecorder.lastDurationSeconds
                                if (file == null) {
                                    Toast.makeText(
                                        context,
                                        "Не удалось сохранить видео (code=${videoRecorder.lastStopError ?: "unknown"})",
                                        Toast.LENGTH_LONG
                                    ).show()
                                } else {
                                    val bytes = runCatching { file.readBytes() }.getOrNull()
                                    if (bytes == null || bytes.isEmpty()) {
                                        runCatching { file.delete() }
                                        Toast.makeText(
                                            context,
                                            "Не удалось прочитать запись",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    } else {
                                        // Мгновенный кэш отправителя: кладём локальный
                                        // файл под тем же именем, что вернёт сервер в
                                        // `file_name`, — кружочек откроется за 0 сек.
                                        MediaUtils.cacheLocalFile(context, file.name, file)
                                        viewModel.sendVideoNote(
                                            bytes, file.name,
                                            MediaUtils.VIDEO_NOTE_MIME, maxOf(seconds, 1)
                                        )
                                    }
                                }
                            } catch (e: Exception) {
                                Log.e("ChatScreen", "Ошибка отправки видео-кружочка", e)
                                Toast.makeText(
                                    context,
                                    "Не удалось завершить запись",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } finally {
                                isSendingVideo = false
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("ChatScreen", "Ошибка завершения записи", e)
            runCatching { audioRecorder.cancel() }
            runCatching { videoRecorder.cancel() }
            Toast.makeText(context, "Не удалось завершить запись", Toast.LENGTH_SHORT).show()
        }
    }

    // Запрос разрешений перед стартом записи (RECORD_AUDIO / CAMERA).
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        // Для голосового критично RECORD_AUDIO, для видео — CAMERA (звук
        // опционален: без него кружочек пишется без звуковой дорожки).
        val critical = if (recordMode == RecordMode.Voice) {
            Manifest.permission.RECORD_AUDIO
        } else {
            Manifest.permission.CAMERA
        }
        val granted = ContextCompat.checkSelfPermission(context, critical) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            startRecording()
        } else {
            Toast.makeText(context, "Разрешение не выдано", Toast.LENGTH_SHORT).show()
        }
    }

    fun requestStartRecording() {
        // Видео: камера обязательна, звук — нет, поэтому запрашиваем оба
        // разрешения, но стартуем запись при выдаче камеры.
        val perms = if (recordMode == RecordMode.Voice) {
            arrayOf(Manifest.permission.RECORD_AUDIO)
        } else {
            arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
        }
        val missing = perms.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            startRecording()
        } else {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    // Таймер записи (тик 100 мс) + автостоп на 60 секундах
    // (см. MediaUtils.MAX_RECORDING_SECONDS). Тик 100 мс — чтобы показывать
    // десятые доли секунды в капсуле голосового (0:01,9).
    LaunchedEffect(isRecording) {
        if (isRecording) {
            val maxMs = MediaUtils.MAX_RECORDING_SECONDS * 1000L
            while (isRecording && recordElapsedMs < maxMs) {
                delay(100)
                recordElapsedMs = (SystemClock.uptimeMillis() - recordStartedAt).coerceAtLeast(0L)
            }
            if (isRecording) finishRecording(send = true)
        }
    }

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

    Box(modifier = Modifier.fillMaxSize()) {
        // Обои чата на 100% экрана: от самого верха (под статус-баром) до самого
        // низа (под панелью ввода) — без белых полос сверху и снизу.
        ChatWallpaperBackground(
            wallpaper = wallpaper,
            modifier = Modifier.fillMaxSize()
        )

        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { _ ->
            Box(modifier = Modifier.fillMaxSize()) {
                // Лента сообщений занимает ВЕСЬ экран: при прокрутке уходит под
                // шапку сверху и под панель ввода + системные кнопки снизу.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (videoActive) Modifier.blur(20.dp) else Modifier)
                ) {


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
                            // Альфа-маска затухания наложена ТОЛЬКО на сам список
                            // сообщений: offscreen-слой нужен, чтобы DstIn-градиент
                            // гасил альфу сообщений, но НЕ трогал обои чата под ними
                            // (обои остаются на 100% яркими по всему экрану).
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    compositingStrategy = CompositingStrategy.Offscreen
                                }
                                .drawWithContent {
                                    drawContent()
                                    val h = size.height
                                    if (h > 0f) {
                                        // Переходы альфы строго по границам капсул:
                                        // нижняя граница верхней шапки и верхняя
                                        // граница нижней капсулы ввода.
                                        val topLine = (statusBarTop + 62.dp).toPx()
                                        val bottomLine =
                                            h - navBarsBottom.toPx() - 63.dp.toPx()
                                        val topStop = (topLine / h).coerceIn(0f, 1f)
                                        val bottomStart = (bottomLine / h).coerceIn(0f, 1f)
                                        if (topStop > 0f && bottomStart > topStop &&
                                            bottomStart < 1f
                                        ) {
                                            drawRect(
                                                brush = Brush.verticalGradient(
                                                    // Верх: 0.15 → 1.0 к нижней границе шапки.
                                                    0f to Color.Black.copy(alpha = 0.15f),
                                                    topStop to Color.Black.copy(alpha = 1f),
                                                    // Центр: 1.0 (сообщения чёткие).
                                                    // Низ: 1.0 → 0.15 к нижнему краю экрана.
                                                    bottomStart to Color.Black.copy(alpha = 1f),
                                                    1f to Color.Black.copy(alpha = 0.14f)
                                                ),
                                                blendMode = BlendMode.DstIn
                                            )
                                        }
                                    }
                                },
                            contentPadding = PaddingValues(
                                top = listTopPadding,
                                bottom = 76.dp + navBarsBottom
                            )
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
                                // Плашку даты показываем в начале истории и на смене дня.
                                val showDateHeader = previous == null ||
                                    !TimeUtils.isSameDay(previous.timestamp, message.timestamp)
                                Column(modifier = Modifier.animateItemPlacement()) {
                                    if (showDateHeader) {
                                        DayHeaderChip(timestamp = message.timestamp)
                                    }
                                    MessageBubble(
                                        message = message,
                                        isGroup = groupChat,
                                        showSenderInfo = showSenderInfo,
                                        mediaToken = firebaseToken,
                                        currentUserId = firebaseToken,
                                        peerName = headerTitle,
                                        isGroupChat = groupChat,
                                        onReact = { id, emoji -> viewModel.toggleReaction(id, emoji) },
                                        onEdit = { id, text -> viewModel.editMessage(id, text) },
                                        onDelete = { id, scope -> viewModel.deleteMessage(id, scope) },
                                        onSenderClick = { uid ->
                                            // Тап по имени/аватару отправителя — профиль
                                            // этого человека (себя — своя вкладка «Профиль»).
                                            if (uid == firebaseToken) onOpenOwnProfile?.invoke()
                                            else profileUserId = uid
                                        },
                                        modifier = Modifier
                                    )
                                }
                            }

                            item {
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                        }
                    }
                }
            }

            // Капсула ввода «парит» внизу поверх обоев и прокрученных сообщений
            // (во время записи голосового панель превращается в капсулу записи).
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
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
                onPickImage = { pickImage.launch("image/*") },
                onPickFile = { pickFile.launch("*/*") },
                isEnabled = !isLoading && error == null && firebaseToken.isNotEmpty(),
                isUploading = isUploadingMedia || isSendingVideo,
                recordMode = recordMode,
                isRecordingVoice = isRecording && recordMode == RecordMode.Voice,
                recordElapsedMs = recordElapsedMs,
                onSelectRecordMode = { mode ->
                    recordMode = mode
                    Toast.makeText(
                        context,
                        if (mode == RecordMode.Voice) "Режим: голосовое сообщение"
                        else "Режим: видеосообщение-кружочек",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onRecordStart = { requestStartRecording() },
                // Отпускание после удержания — отправка (cancelled при свайпе влево).
                onRecordStop = { cancelled -> finishRecording(send = !cancelled) },
                // Короткий тап по круглой кнопке — переключение режима записи
                // (микрофон <-> камера). Тактильный отклик даёт сама RecordButton.
                onToggleMode = {
                    val next = if (recordMode == RecordMode.Voice) RecordMode.Video
                    else RecordMode.Voice
                    recordMode = next
                    Toast.makeText(
                        context,
                        if (next == RecordMode.Voice) "Режим: голосовое сообщение"
                        else "Режим: видеосообщение-кружочек",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            )
                }
            }
        }
        // Плавающая шапка: три «парящие» капсулы поверх обоев чата.
        FloatingChatHeader(
            modifier = Modifier.align(Alignment.TopCenter),
            showBack = onBack != null,
            onBack = { onBack?.invoke() },
            title = headerTitle ?: chatTitle
                ?: if (groupChat) "Групповой чат" else "Чат с: ${getShortUid(peerId)}",
            avatarUrl = headerAvatarUrl,
            onInfoClick = {
                // В группе — информация о чате; в личном чате — профиль собеседника.
                if (groupChat) {
                    showInfo = true
                } else if (peerId.isNotBlank()) {
                    profileUserId = peerId
                }
            },
            groupChat = groupChat,
            participantCount = participantCount,
            onlineCount = chatParticipants.count { it.isOnline == true || it.status == "online" },
            privateStatusText = otherUserStatus?.let {
                if (it.online) "в сети" else TimeUtils.formatLastSeen(it.lastSeen)
            },
            privateOnline = otherUserStatus?.online == true,
            // Офлайн: сервер недоступен, показываем сохранённые из Room сообщения.
            // Статус «Ожидание сети...» выводится прямо в центральной капсуле,
            // под названием чата (без отдельной плашки поверх сообщений).
            isOffline = offline,
            onParticipantsClick = { showParticipantsSheet = true },
            participants = chatParticipants,
            participantsLoading = participantsLoading,
            currentUid = firebaseToken,
            menuExpanded = showParticipantMenu,
            onMenuExpandedChange = { showParticipantMenu = it },
            onSwitchUser = onSwitchUser,
            onLogout = onLogout
        )
    }

    // Полноэкранный оверлей записи видео-кружочка (размытый тёмный фон + круг).
    if (videoActive) {
        VideoNoteRecordingOverlay(
            videoCapture = videoCapture,
            seconds = (recordElapsedMs / 1000L).toInt(),
            onStartRecording = { videoRecorder.start(videoCapture) },
            onCancel = { finishRecording(send = false) },
            onSend = { finishRecording(send = true) }
        )
    }

    // Диалог предпросмотра вложения с полем подписи (перед отправкой).
    pendingMedia?.let { media ->
        MediaCaptionDialog(
            media = media,
            onDismiss = { pendingMedia = null },
            onSend = { caption ->
                if (media.isImage) {
                    viewModel.sendImage(media.bytes, media.name, media.mime, caption)
                } else {
                    viewModel.sendDocument(media.bytes, media.name, media.mime, caption)
                }
                pendingMedia = null
                coroutineScope.launch {
                    delay(150)
                    if (messages.isNotEmpty()) {
                        listState.animateScrollToItem(messages.size - 1)
                    }
                }
            }
        )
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubble(
    message: Message,
    isGroup: Boolean = false,
    showSenderInfo: Boolean = false,
    mediaToken: String = "",
    currentUserId: String = mediaToken,
    peerName: String? = null,
    isGroupChat: Boolean = false,
    onReact: (String, String) -> Unit = { _, _ -> },
    onEdit: (String, String) -> Unit = { _, _ -> },
    onDelete: (String, String) -> Unit = { _, _ -> },
    // Тап по имени/аватару отправителя (группа) — открыть его профиль.
    onSenderClick: (String) -> Unit = {},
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

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // URL открытого в полноэкранном просмотрщике фото (null — просмотрщик закрыт).
    var viewerUrl by remember { mutableStateOf<String?>(null) }
    // Открыто контекстное меню (быстрые реакции / изменить / удалить).
    var menuOpen by remember { mutableStateOf(false) }
    // Открыт диалог подтверждения удаления.
    var showDeleteDialog by remember { mutableStateOf(false) }
    // Открыт диалог редактирования текста/подписи.
    var showEditDialog by remember { mutableStateOf(false) }
    // Долгое нажатие на сообщение открывает контекстное меню.
    val openMenu: () -> Unit = { menuOpen = true }

    // Скачивание вложения в память устройства: тянем байты с бэкенда (с
    // заголовком Authorization) и сохраняем в «Загрузки»/Галерею через MediaStore.
    val downloadCurrent: () -> Unit = {
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                MediaUtils.downloadBytes(mediaToken, message.mediaUrl.orEmpty())
            }
            val toast = when {
                bytes == null -> "Не удалось скачать вложение"
                MediaUtils.saveToDownloads(context, bytes, message.fileName, message.mimeType) ->
                    if (message.isImage) "Фото сохранено в Галерею" else "Файл сохранён в «Загрузки»"
                else -> "Не удалось сохранить вложение"
            }
            Toast.makeText(context, toast, Toast.LENGTH_LONG).show()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = alignment
    ) {
        Column(
            horizontalAlignment = if (isSentByMe) Alignment.End else Alignment.Start
        ) {
        Row(verticalAlignment = Alignment.Bottom) {
            // Мини-аватарка отправителя слева от входящего пузыря (только группа).
            // Для «продолжения» серии оставляем отступ — пузыри не «прыгают».
            if (isGroup && !isSentByMe) {
                if (showSenderInfo) {
                    Box(modifier = Modifier.clickable { onSenderClick(message.senderId) }) {
                        Avatar(
                            title = message.senderName ?: message.senderId,
                            imageUrl = message.senderAvatarUrl,
                            size = 30.dp
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.size(30.dp))
                }
                Spacer(modifier = Modifier.width(8.dp))
            }

            // Голосовое сообщение и видео-кружочек — отдельные «плоские» контейнеры.
            if (message.isVoice) {
                VoiceMessageBubble(
                    message = message,
                    token = mediaToken,
                    bubbleColor = bubbleColor,
                    timeText = timeText,
                    onLongPress = openMenu
                )
            } else if (message.isVideoNote) {
                VideoNoteBubble(
                    message = message,
                    token = mediaToken,
                    timeText = timeText,
                    onLongPress = openMenu
                )
            } else if (message.isImage) {
                PhotoBubble(
                    message = message,
                    token = mediaToken,
                    timeText = timeText,
                    showSenderHeader = isGroup && !isSentByMe && showSenderInfo,
                    onSenderClick = onSenderClick,
                    onOpen = { viewerUrl = it },
                    onLongPress = openMenu
                )
            } else {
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
                                color = senderNameColor(message.senderId),
                                modifier = Modifier.clickable { onSenderClick(message.senderId) }
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                        }

                        // Содержимое без внутренних рамок и двойных полей:
                        // карточка файла — «плоская» строка, текст — свой блок.
                        if (message.isFile) {
                            FileMessageContent(
                                message = message,
                                onOpen = {
                                    scope.launch {
                                        val bytes = withContext(Dispatchers.IO) {
                                            MediaUtils.downloadBytes(mediaToken, message.mediaUrl.orEmpty())
                                        }
                                        val msg = when {
                                            bytes == null -> "Не удалось скачать файл"
                                            !MediaUtils.openBytes(
                                                context, bytes, message.fileName, message.mimeType
                                            ) -> "Не удалось открыть файл"
                                            else -> null
                                        }
                                        if (msg != null) {
                                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                        }
                                    }
                                },
                                onDownload = downloadCurrent,
                                onLongPress = openMenu
                            )
                        } else if (message.text.isNotBlank()) {
                            Text(
                                text = message.text,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.combinedClickable(
                                    onClick = {},
                                    onLongClick = openMenu
                                )
                            )
                        }

                        // Подпись к файлу (текст под карточкой).
                        if (message.isFile && message.text.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = message.text,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.combinedClickable(
                                    onClick = {},
                                    onLongClick = openMenu
                                )
                            )
                        }

                        // Нижняя строка: время (+ «изменено») и галочки прочтения.
                        Row(
                            modifier = Modifier
                                .align(Alignment.End)
                                .padding(top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (message.isEdited) {
                                Text(
                                    text = "изменено",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            }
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

        // Плашки поставленных реакций — под пузырём/фото/файлом.
        if (message.reactions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            ReactionChips(
                reactions = message.reactions,
                currentUserId = currentUserId,
                onToggle = { emoji -> onReact(message.id, emoji) }
            )
        }

        // Контекстное меню по долгому нажатию: быстрые реакции, изменить, удалить.
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            ReactionQuickBar(onPick = { emoji ->
                menuOpen = false
                onReact(message.id, emoji)
            })
            HorizontalDivider()
            // Скачать фото/файл в «Загрузки»/Галерею.
            if (message.hasMedia) {
                DropdownMenuItem(
                    text = { Text("Скачать") },
                    leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
                    onClick = {
                        menuOpen = false
                        downloadCurrent()
                    }
                )
            }
            if (isSentByMe) {
                DropdownMenuItem(
                    text = { Text(if (message.hasMedia) "Изменить подпись" else "Изменить") },
                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                    onClick = {
                        menuOpen = false
                        showEditDialog = true
                    }
                )
            }
            DropdownMenuItem(
                text = { Text(if (message.isFile) "Удалить файл" else "Удалить") },
                leadingIcon = {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                onClick = {
                    menuOpen = false
                    showDeleteDialog = true
                }
            )
        }
        }
    }

    // Полноэкранный просмотр фото (Dialog с кнопкой закрытия и скачивания).
    viewerUrl?.let { url ->
        ImageViewerDialog(
            url = url,
            token = mediaToken,
            fileName = message.fileName,
            mimeType = message.mimeType ?: "image/jpeg",
            onClose = { viewerUrl = null }
        )
    }

    // Диалог редактирования текста сообщения или подписи к фото/файлу.
    if (showEditDialog) {
        EditMessageDialog(
            initialText = message.text,
            isCaption = message.hasMedia,
            onDismiss = { showEditDialog = false },
            onConfirm = { newText ->
                onEdit(message.id, newText)
                showEditDialog = false
            }
        )
    }

    // Диалог подтверждения удаления (на русском, с чекбоксом).
    if (showDeleteDialog) {
        DeleteMessageDialog(
            isFile = message.isFile,
            isGroup = isGroupChat,
            peerName = peerName,
            onDismiss = { showDeleteDialog = false },
            onConfirm = { scopeSel ->
                onDelete(message.id, scopeSel)
                showDeleteDialog = false
            }
        )
    }
}

/**
 * Пузырь с фотографией: компактное превью в скруглённом контейнере без широкой
 * цветной подложки. Время и галочки прочтения — полупрозрачная тёмная капсула
 * поверх правого нижнего угла картинки. Если есть текстовая подпись (`content`),
 * она показывается аккуратным блоком сразу под фото в том же контейнере.
 *
 * По тапу — полноэкранный просмотр, по долгому нажатию — общее контекстное меню
 * сообщения (реакции / изменить / удалить), как и у текстовых сообщений.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhotoBubble(
    message: Message,
    token: String,
    timeText: String,
    showSenderHeader: Boolean = false,
    // Тап по имени отправителя (группа) — открыть его профиль.
    onSenderClick: (String) -> Unit = {},
    onOpen: (String) -> Unit,
    onLongPress: () -> Unit
) {
    val url = ApiConfig.resolveMedia(message.mediaUrl) ?: return
    val hasCaption = message.text.isNotBlank()
    val isSentByMe = message.isSentByMe
    val bubbleColor = if (isSentByMe) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val shape = RoundedCornerShape(14.dp)

    val context = LocalContext.current
    val request = remember(url, token) {
        ImageRequest.Builder(context)
            .data(url)
            // Прокси медиа отдаёт файл только с авторизацией.
            .addHeader("Authorization", "Bearer $token")
            .crossfade(true)
            .build()
    }

    Column(horizontalAlignment = if (isSentByMe) Alignment.End else Alignment.Start) {
        // Имя отправителя (группа, первое сообщение серии) — над фото.
        if (showSenderHeader && message.senderName != null) {
            Text(
                text = message.senderName,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = senderNameColor(message.senderId),
                modifier = Modifier
                    .padding(bottom = 2.dp)
                    .clickable { onSenderClick(message.senderId) }
            )
        }
        Column(
            modifier = Modifier
                .clip(shape)
                // Цветная подложка только под подписью; вокруг фото — тонкая обводка.
                .background(if (hasCaption) bubbleColor else Color.Transparent)
                .border(1.dp, bubbleColor, shape)
        ) {
            Box {
                AsyncImage(
                    model = request,
                    contentDescription = "Фото",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .widthIn(max = 220.dp)
                        .heightIn(max = 240.dp)
                        .combinedClickable(
                            onClick = { onOpen(url) },
                            onLongClick = onLongPress
                        )
                )

                // Время + галочки — полупрозрачная капсула поверх картинки.
                MessageMetaCapsule(
                    timeText = timeText,
                    isSentByMe = isSentByMe,
                    isRead = message.isRead,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                )
            }

            // Подпись к фото — под картинкой в том же скруглённом контейнере.
            if (hasCaption) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .widthIn(max = 220.dp)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

/**
 * Плашка даты по центру списка сообщений («Сегодня», «Вчера», «15 декабря»).
 * Полупрозрачная тёмная капсула с белым текстом — новый фон просвечивает сквозь неё.
 */
@Composable
private fun DayHeaderChip(timestamp: Long) {
    val label = remember(timestamp) { TimeUtils.formatDayLabel(timestamp) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black.copy(alpha = 0.28f))
                .padding(horizontal = 10.dp, vertical = 3.dp)
        )
    }
}

/**
 * Полупрозрачная тёмная капсула с временем отправки и галочками прочтения
 * (✓ / ✓✓). Размещается поверх фото в правом нижнем углу.
 */
@Composable
private fun MessageMetaCapsule(
    timeText: String,
    isSentByMe: Boolean,
    isRead: Boolean,
    modifier: Modifier = Modifier,
    backgroundAlpha: Float = 0.28f
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = backgroundAlpha))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = timeText,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White
        )
        // Галочки — только для своих сообщений.
        if (isSentByMe) {
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = if (isRead) "✓✓" else "✓",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * Карточка документа в пузыре: иконка, имя и размер; по клику — открыть,
 * по кнопке со стрелкой — сохранить файл в «Загрузки».
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileMessageContent(
    message: Message,
    onOpen: () -> Unit,
    onDownload: () -> Unit,
    onLongPress: () -> Unit
) {
    // Без внутренней карточки-обёртки (иначе получались «двойные поля»):
    // иконка, имя, размер и кнопка скачивания — прямо в пузыре сообщения.
    Row(
        modifier = Modifier
            .widthIn(min = 160.dp, max = 260.dp)
            .combinedClickable(onClick = onOpen, onLongClick = onLongPress),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.InsertDriveFile,
            contentDescription = "Файл",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(36.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = message.fileName ?: "Документ",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val size = MediaUtils.formatFileSize(message.fileSize)
            if (size.isNotBlank()) {
                Text(
                    text = size,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.width(4.dp))
        // Кнопка скачивания файла в память устройства.
        IconButton(onClick = onDownload, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = Icons.Default.Download,
                contentDescription = "Скачать файл",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

/**
 * Полноэкранный просмотрщик фото. В правом верхнем углу — кнопки скачивания
 * (сохранение в «Галерею» через MediaStore) и закрытия.
 */
@Composable
private fun ImageViewerDialog(
    url: String,
    token: String,
    fileName: String?,
    mimeType: String?,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val request = remember(url, token) {
        ImageRequest.Builder(context)
            .data(url)
            .addHeader("Authorization", "Bearer $token")
            .build()
    }

    // Скачивание текущего фото в память устройства (с авторизацией + уведомление).
    val download: () -> Unit = {
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                MediaUtils.downloadBytes(token, url)
            }
            val toast = when {
                bytes == null -> "Не удалось скачать фото"
                MediaUtils.saveToDownloads(
                    context, bytes, fileName ?: "photo", mimeType ?: "image/jpeg"
                ) -> "Фото сохранено в Галерею"
                else -> "Не удалось сохранить фото"
            }
            Toast.makeText(context, toast, Toast.LENGTH_LONG).show()
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = request,
                contentDescription = "Просмотр изображения",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
            ) {
                // Кнопка скачивания фото в память устройства.
                IconButton(onClick = download) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = "Скачать фото",
                        tint = Color.White
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Закрыть",
                        tint = Color.White
                    )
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

// ===== Константы жестов записи голосового =====
/**
 * Порог короткого тапа (мс): если палец отпущен быстрее — это тап и он
 * переключает режим записи (микрофон <-> камера). Удержание дольше порога
 * запускает запись выбранного формата.
 */
private const val RECORD_TAP_MAX_MS = 250L
/** Порог свайпа влево для отмены записи (dp). */
private const val RECORD_CANCEL_SWIPE_DP = 100f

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
    onPickImage: () -> Unit,
    onPickFile: () -> Unit,
    isEnabled: Boolean = true,
    isUploading: Boolean = false,
    // Режим круглой кнопки записи: микрофон (голосовое) / камера (видео-кружочек).
    recordMode: RecordMode = RecordMode.Voice,
    // Идёт запись голосового: панель превращается в капсулу записи.
    isRecordingVoice: Boolean = false,
    recordElapsedMs: Long = 0L,
    onSelectRecordMode: (RecordMode) -> Unit = {},
    onRecordStart: () -> Unit = {},
    onRecordStop: (cancelled: Boolean) -> Unit = {},
    // Короткий тап по круглой кнопке — переключение режима записи (микрофон <-> камера).
    onToggleMode: () -> Unit = {}
) {
    // Открыто меню вложения (скрепка).
    var menuExpanded by remember { mutableStateOf(false) }

    // Смещение пальца влево при записи (px) — сдвигает текст «< Сдвиньте для отмены».
    var dragOffsetPx by remember { mutableStateOf(0f) }
    val density = LocalDensity.current
    val cancelThresholdPx = with(density) { RECORD_CANCEL_SWIPE_DP.dp.toPx() }

    // Место справа под круглую кнопку: компактное в обычном состоянии (кнопка
    // 36.dp + зазор 4.dp до края капсулы), увеличенное во время записи голосового
    // (68.dp + ореол). Анимируем, чтобы кнопка плавно возвращалась к компактному.
    val endReserve by animateDpAsState(
        targetValue = if (isRecordingVoice) 94.dp else 44.dp,
        animationSpec = tween(180),
        label = "inputEndReserve"
    )

    // Контейнер: капсула ввода/записи + круглая кнопка справа, которая лежит
    // ПОВЕРХ капсулы (и потому может выступать за её границы с ореолом).
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp),
            shape = RoundedCornerShape(22.dp),
            // Плотная (непрозрачная) капсула ввода: сообщения под ней не
            // просвечивают; лёгкая тень отделяет её от обоев.
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 2.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    // Справа резервируем место под круглую кнопку (36.dp + зазор 4.dp),
                    // больше — только во время записи голосового.
                    .padding(start = 16.dp, end = endReserve),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Левая часть: поле ввода + скрепка ИЛИ капсула записи.
                // Всегда один Box(weight) — чтобы положение кнопки справа было
                // стабильным и жест удержания не терялся при старте записи.
                Box(modifier = Modifier.weight(1f)) {
                    if (isRecordingVoice) {
                        RecordingCapsuleContent(
                            elapsedMs = recordElapsedMs,
                            dragOffsetPx = dragOffsetPx,
                            cancelThresholdPx = cancelThresholdPx,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // Текстовое поле без собственной обводки.
                            BasicTextField(
                                value = newMessageText,
                                onValueChange = onTextChange,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 8.dp),
                                enabled = isEnabled && !isUploading,
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                decorationBox = { inner ->
                                    Box(contentAlignment = Alignment.CenterStart) {
                                        if (newMessageText.isEmpty()) {
                                            Text(
                                                text = "Сообщение...",
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        inner()
                                    }
                                }
                            )

                            // Скрепка — фото/файл + переключение режима записи.
                            Box {
                                IconButton(
                                    onClick = { menuExpanded = true },
                                    enabled = isEnabled && !isUploading,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AttachFile,
                                        contentDescription = "Прикрепить фото или файл",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Фото из галереи") },
                                        leadingIcon = { Icon(Icons.Default.Image, contentDescription = null) },
                                        onClick = { menuExpanded = false; onPickImage() }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Файл / документ") },
                                        leadingIcon = {
                                            Icon(Icons.AutoMirrored.Filled.InsertDriveFile, contentDescription = null)
                                        },
                                        onClick = { menuExpanded = false; onPickFile() }
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("Голосовое сообщение") },
                                        leadingIcon = { Icon(Icons.Default.Mic, contentDescription = null) },
                                        onClick = { menuExpanded = false; onSelectRecordMode(RecordMode.Voice) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Видеосообщение-кружочек") },
                                        leadingIcon = { Icon(Icons.Default.Videocam, contentDescription = null) },
                                        onClick = { menuExpanded = false; onSelectRecordMode(RecordMode.Video) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }


        // 3) Правая кнопка ПОВЕРХ капсулы: отправка текста ИЛИ запись.
        // Зазор 4.dp до правого края капсулы — кнопка не «прилипает» к краю.
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 4.dp)
        ) {
            val hasText = newMessageText.trim().isNotEmpty()
            when {
                isUploading -> {
                    Box(modifier = Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                    }
                }
                hasText && !isRecordingVoice -> {
                    val canSend = isEnabled
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(
                                if (canSend) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                            )
                            .clickable(enabled = canSend) { onSendClick() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Отправить",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                else -> {
                    RecordButton(
                        recordMode = recordMode,
                        isEnabled = isEnabled,
                        isRecording = isRecordingVoice,
                        cancelThresholdPx = cancelThresholdPx,
                        onDrag = { dragOffsetPx = it },
                        onRecordStart = onRecordStart,
                        onRecordStop = onRecordStop,
                        onToggleMode = onToggleMode
                    )
                }
            }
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


/** Читает байты файла по `content://` URI (галерея/документы). */
private fun readUriBytes(context: Context, uri: Uri): ByteArray? {
    return try {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    } catch (_: Exception) {
        null
    }
}

/** Читает отображаемое имя файла из `content://` URI (для подписи вложения). */
private fun queryDisplayName(context: Context, uri: Uri): String? {
    return try {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    } catch (_: Exception) {
        null
    }
}


// ==== НОВЫЕ КОМПОНЕНТЫ ЧАТА: РЕАКЦИИ, ДИАЛОГИ, ПОДПИСЬ ====

/**
 * Выбранное для отправки вложение (до подтверждения в диалоге предпросмотра).
 * Хранится в состоянии экрана, пока пользователь не нажмёт «Отправить».
 */
data class PendingMedia(
    val bytes: ByteArray,
    val name: String,
    val mime: String,
    val isImage: Boolean
) {
    // ByteArray не даёт структурного equals — сравниваем по значимым полям.
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PendingMedia) return false
        return name == other.name && mime == other.mime &&
            isImage == other.isImage && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        var result = bytes.contentHashCode()
        result = 31 * result + name.hashCode()
        result = 31 * result + mime.hashCode()
        result = 31 * result + isImage.hashCode()
        return result
    }
}

/** Панель быстрых реакций над контекстным меню (❤️ 👍 😂 😮 😢 🔥). */
@Composable
private fun ReactionQuickBar(onPick: (String) -> Unit) {
    Row(
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        QUICK_REACTIONS.forEach { emoji ->
            Text(
                text = emoji,
                fontSize = 20.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { onPick(emoji) }
                    .padding(6.dp)
            )
        }
    }
}

/**
 * Плашки поставленных реакций под сообщением. Своя реакция выделяется цветом;
 * нажатие на плашку добавляет/убирает реакцию (toggle).
 */
@Composable
private fun ReactionChips(
    reactions: List<MessageReaction>,
    currentUserId: String,
    onToggle: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        reactions.forEach { reaction ->
            val mine = reaction.reactedBy(currentUserId)
            Row(
                modifier = Modifier
                    .padding(end = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (mine) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                    )
                    .border(
                        width = 1.dp,
                        color = if (mine) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        } else {
                            Color.Transparent
                        },
                        shape = RoundedCornerShape(12.dp)
                    )
                    .clickable { onToggle(reaction.emoji) }
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = reaction.emoji, fontSize = 13.sp)
                if (reaction.count > 1) {
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = reaction.count.toString(),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}

/**
 * Диалог редактирования текста сообщения или подписи к фото/файлу (на русском).
 */
@Composable
private fun EditMessageDialog(
    initialText: String,
    isCaption: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialText) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = { Text(if (isCaption) "Изменить подпись" else "Изменить сообщение") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = false,
                maxLines = 6,
                placeholder = {
                    Text(if (isCaption) "Подпись к вложению" else "Текст сообщения")
                },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text) },
                enabled = text.isNotBlank()
            ) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

/**
 * Диалог подтверждения удаления сообщения/файла (полностью на русском).
 *
 * Чекбокс «Удалить только у …» задаёт область удаления:
 *  - снят  → удалить у всех (scope = "all");
 *  - стоит → удалить только у собеседника/других участников (scope = "others").
 */
@Composable
private fun DeleteMessageDialog(
    isFile: Boolean,
    isGroup: Boolean,
    peerName: String?,
    onDismiss: () -> Unit,
    onConfirm: (scope: String) -> Unit
) {
    var onlyOthers by remember { mutableStateOf(false) }
    val checkboxLabel = if (isGroup) {
        "Удалить только у других участников"
    } else {
        "Удалить только у ${peerName ?: "собеседника"}"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = { Text(if (isFile) "Удалить файл" else "Удалить сообщение") },
        text = {
            Column {
                Text("Вы уверены, что хотите удалить это сообщение?")
                Spacer(modifier = Modifier.height(8.dp))
                // Клик по строке тоже переключает чекбокс — удобнее попасть.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { onlyOthers = !onlyOthers }
                ) {
                    Checkbox(
                        checked = onlyOthers,
                        onCheckedChange = { onlyOthers = it }
                    )
                    Text(
                        text = checkboxLabel,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(if (onlyOthers) "others" else "all") }) {
                Text("Удалить", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

/**
 * Диалог предпросмотра выбранного вложения с полем «Добавить подпись...» и
 * кнопкой «Отправить»: позволяет отправить фото/документ сразу с подписью.
 */
@Composable
private fun MediaCaptionDialog(
    media: PendingMedia,
    onDismiss: () -> Unit,
    onSend: (String) -> Unit
) {
    var caption by remember { mutableStateOf("") }

    // Превью картинки: декодируем байты в фоне, чтобы не нагружать UI-поток.
    val preview by produceState<ImageBitmap?>(initialValue = null, media) {
        value = if (media.isImage) {
            withContext(Dispatchers.Default) {
                runCatching {
                    BitmapFactory
                        .decodeByteArray(media.bytes, 0, media.bytes.size)
                        ?.asImageBitmap()
                }.getOrNull()
            }
        } else {
            null
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = { Text(if (media.isImage) "Отправить фото" else "Отправить файл") },
        text = {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    val bitmap = preview
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = "Предпросмотр",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 240.dp)
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.InsertDriveFile,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = media.name,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it },
                    singleLine = false,
                    maxLines = 4,
                    placeholder = { Text("Добавить подпись...") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSend(caption) }) { Text("Отправить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

// ==== NEW CHAT COMPOSABLES BELOW ====


/**
 * Пузырь голосового сообщения: круглая кнопка Play/Pause, визуализация
 * звуковой волны (детерминированно по id) и длительность. Воспроизведение —
 * локальный [MediaPlayer] после скачивания файла с бэкенда (с авторизацией) в
 * кэш. По долгому нажатию — общее контекстное меню сообщения.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VoiceMessageBubble(
    message: Message,
    token: String,
    bubbleColor: Color,
    timeText: String,
    onLongPress: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var cachedFile by remember { mutableStateOf<File?>(null) }
    // Идёт скачивание файла с бэкенда (показываем спиннер вместо кнопки Play).
    var isLoading by remember { mutableStateOf(false) }
    // Загрузка/воспроизведение не удались — показываем плашку «Не удалось загрузить».
    var loadFailed by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { player?.release() }
            player = null
        }
    }

    // Готовим воспроизводимый файл: используем валидный кэш, иначе (нет файла /
    // пустой / битый) удаляем его и качаем заново. Любая ошибка → file = null,
    // БЕЗ необработанного исключения (иначе падало на SocketTimeoutException).
    val togglePlay: () -> Unit = {
        val current = player
        if (current != null && isPlaying) {
            runCatching { current.pause() }
            isPlaying = false
        } else if (isLoading) {
            // Уже качаем — повторный тап игнорируем.
            Unit
        } else {
            scope.launch {
                isLoading = true
                loadFailed = false
                try {
                    var file = cachedFile?.takeIf { MediaUtils.isUsableMediaFile(it) }
                    if (file == null) {
                        // Пустой/битый кэш убираем, чтобы не «ломать» MediaPlayer.
                        cachedFile?.let { runCatching { it.delete() } }
                        cachedFile = null
                        file = withContext(Dispatchers.IO) {
                            MediaUtils.downloadToCache(
                                context, token, message.mediaUrl.orEmpty(),
                                message.fileName ?: "voice.m4a"
                            )
                        }?.takeIf { MediaUtils.isUsableMediaFile(it) }
                        cachedFile = file
                    }

                    if (file == null) {
                        loadFailed = true
                        Toast.makeText(context, "Не удалось загрузить голосовое", Toast.LENGTH_SHORT).show()
                    } else {
                        val mp = player ?: MediaPlayer().also { player = it }
                        mp.reset()
                        mp.setDataSource(file.absolutePath)
                        mp.setOnCompletionListener { isPlaying = false }
                        // Ошибка кодека/потока: перехватываем (return true), чтобы
                        // система не роняла приложение, и сбрасываем состояние.
                        mp.setOnErrorListener { _, _, _ ->
                            isPlaying = false
                            runCatching { player?.reset() }
                            true
                        }
                        mp.prepare()
                        mp.start()
                        isPlaying = true
                    }
                } catch (e: Exception) {
                    // Любой сбой (сеть/подготовка плеера) — сбрасываем состояние.
                    Log.e("ChatScreen", "Ошибка воспроизведения голосового", e)
                    isPlaying = false
                    loadFailed = true
                    runCatching { player?.reset() }
                } finally {
                    isLoading = false
                }
            }
        }
    }

    // Детерминированная «дорожка» звука (стабильна для одного сообщения).
    val wave = remember(message.id) {
        val rnd = java.util.Random(message.id.hashCode().toLong())
        List(22) { 5 + rnd.nextInt(16) }
    }

    Row(
        modifier = Modifier
            .widthIn(min = 180.dp, max = 260.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(bubbleColor)
            .combinedClickable(onClick = togglePlay, onLongClick = onLongPress)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center
        ) {
            if (isLoading) {
                // Идёт скачивание — вместо иконки Play крутится индикатор.
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            } else {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) "Пауза" else "Воспроизвести",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.height(24.dp)
            ) {
                wave.forEach { h ->
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .height(h.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = MediaUtils.formatDuration(message.durationSec),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (message.isSentByMe) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (message.isRead) "✓✓" else "✓",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (message.isRead) Color(0xFF34B7F1)
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            // Плашка ошибки/повтора: тап по пузырю повторит загрузку.
            if (loadFailed) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Не удалось загрузить",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}


/** Тег логов загрузки/воспроизведения видео-кружочков (см. `adb logcat -s VideoNote`). */
private const val TAG_VIDEO_NOTE = "VideoNote"

/**
 * Применяет к [TextureView] матрицу **CenterCrop** для [mp]: видео масштабируется
 * так, чтобы полностью (без искажений пропорций и без чёрных полос по бокам)
 * заполнить круг 210 dp. `TextureView` (в отличие от `VideoView`/`SurfaceView`)
 * применяет матрицу к собственному содержимому через [TextureView.setTransform],
 * поэтому масштаб здесь реально работает.
 */
private fun applyCenterCrop(textureView: TextureView, mp: MediaPlayer) {
    if (mp.videoWidth <= 0 || mp.videoHeight <= 0) return
    val viewWidth = textureView.width.toFloat().coerceAtLeast(1f)
    val viewHeight = textureView.height.toFloat().coerceAtLeast(1f)
    val videoRatio = mp.videoWidth.toFloat() / mp.videoHeight.toFloat().coerceAtLeast(1f)
    val sx = (viewHeight * videoRatio) / viewWidth
    val sy = (viewWidth / videoRatio) / viewHeight
    val scale = maxOf(sx, sy)
    val matrix = Matrix().apply {
        setScale(scale, scale, viewWidth / 2f, viewHeight / 2f)
    }
    textureView.setTransform(matrix)
}

/**
 * Видеосообщение-кружочек: круглый плеер ([CircleShape], ~210.dp) без широких
 * полей пузыря. В левом нижнем углу — бейдж длительности, в правом нижнем —
 * полупрозрачная капсула времени/галочек. Тап — воспроизведение/пауза,
 * повторный тап по играющему видео переключает звук. Долгое нажатие — меню.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoNoteBubble(
    message: Message,
    token: String,
    timeText: String,
    onLongPress: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cachedFile by remember { mutableStateOf<File?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    // Идёт скачивание/подготовка файла (показываем спиннер поверх чёрного круга).
    var isLoading by remember { mutableStateOf(false) }
    // Загрузка/воспроизведение не удались — плашка «Не удалось загрузить».
    var loadFailed by remember { mutableStateOf(false) }
    val mediaPlayer = remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { mediaPlayer.value?.release() }
            mediaPlayer.value = null
        }
    }

    // Скачивает видео-кружочек в кэш (одна попытка за раз). Никогда не бросает
    // исключение: при любой сетевой ошибке или пустом/битом файле ставит
    // loadFailed и позволяет повторить по тапу. `isLoading` ВСЕГДА сбрасывается
    // в finally, поэтому спиннер не может «зависнуть» навсегда.
    val loadFile: () -> Unit = {
        if (isLoading) {
            Log.d(TAG_VIDEO_NOTE, "loadFile: уже качается, повторный запуск пропущен")
        } else {
            scope.launch {
                isLoading = true
                loadFailed = false
                val url = message.mediaUrl.orEmpty()
                Log.d(
                    TAG_VIDEO_NOTE,
                    "loadFile START: id=${message.id} mediaUrl='$url' file='${message.fileName}'"
                )
                try {
                    val downloaded = withContext(Dispatchers.IO) {
                        MediaUtils.downloadToCache(
                            context, token, url,
                            message.fileName ?: "video_note.mp4"
                        )
                    }
                    val file = downloaded?.takeIf { MediaUtils.isUsableMediaFile(it) }
                    cachedFile = file
                    if (file == null) {
                        loadFailed = true
                        Log.w(TAG_VIDEO_NOTE, "loadFile FAILED: файл не скачан (url='$url')")
                        Toast.makeText(context, "Не удалось загрузить видео", Toast.LENGTH_SHORT).show()
                    } else {
                        Log.d(
                            TAG_VIDEO_NOTE,
                            "loadFile OK: ${file.absolutePath} размер=${file.length()} байт"
                        )
                    }
                } catch (e: Exception) {
                    Log.e(TAG_VIDEO_NOTE, "loadFile EXCEPTION (url='$url')", e)
                    loadFailed = true
                    Toast.makeText(context, "Не удалось загрузить видео", Toast.LENGTH_SHORT).show()
                } finally {
                    // Гарантированно гасим спиннер — иначе он остаётся «вечным».
                    isLoading = false
                    Log.d(TAG_VIDEO_NOTE, "loadFile DONE: isLoading=false (url='$url')")
                }
            }
        }
    }

    // Автозагрузка: как только кружочек появился в ленте — сразу качаем файл,
    // чтобы не требовать тапа и не держать спиннер. Повторно грузим, только
    // если файла в кэше ещё нет (или предыдущая попытка не удалась).
    LaunchedEffect(message.id, message.mediaUrl) {
        Log.d(
            TAG_VIDEO_NOTE,
            "LaunchedEffect: кружочек появился id=${message.id} url='${message.mediaUrl}'"
        )
        if (cachedFile == null) {
            loadFile()
        }
    }

    // Круг-плеер + бейджи в отдельном Column: бейджи длительности/времени
    // вынесены ВНЕ `clip(CircleShape)` (под круг), иначе их срезает край круга.
    Column(
        horizontalAlignment = if (message.isSentByMe) Alignment.End else Alignment.Start
    ) {
    Box(
        modifier = Modifier
            .size(210.dp)
            .clip(CircleShape)
            .background(Color.Black)
            .combinedClickable(
                onClick = {
                    val mp = mediaPlayer.value
                    when {
                        mp != null && isPlaying -> {
                            runCatching { mp.pause() }
                            isPlaying = false
                        }
                        mp != null -> {
                            runCatching { mp.start() }
                            isPlaying = true
                        }
                        else -> loadFile()
                    }
                },
                onLongClick = onLongPress
            ),
        contentAlignment = Alignment.Center
    ) {
        // В плеер отдаём ТОЛЬКО существующий непустой файл, иначе показываем
        // кнопку Play (и при ошибке — плашку «повторить»).
        val file = cachedFile?.takeIf { MediaUtils.isUsableMediaFile(it) }
        if (file != null) {
            // TextureView + MediaPlayer: `VideoView` (SurfaceView) игнорирует
            // scaleX/scaleY внутри AndroidView и оставляет чёрные поля по бокам,
            // а `TextureView` применяет матрицу CenterCrop к собственному
            // содержимому — видео заполняет круг без полос.
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val textureView = TextureView(ctx)
                    textureView.surfaceTextureListener =
                        object : TextureView.SurfaceTextureListener {
                            override fun onSurfaceTextureAvailable(
                                surface: SurfaceTexture,
                                width: Int,
                                height: Int
                            ) {
                                Log.d(
                                    TAG_VIDEO_NOTE,
                                    "onSurfaceTextureAvailable: ${width}x$height ${file.name}"
                                )
                                val mp = MediaPlayer()
                                try {
                                    mp.setDataSource(file.absolutePath)
                                    mp.setSurface(Surface(surface))
                                    mp.isLooping = true
                                    mp.setVolume(
                                        if (muted) 0f else 1f,
                                        if (muted) 0f else 1f
                                    )
                                    // CenterCrop считаем и при узнавании размеров видео,
                                    // и по готовности плеера — сработает первый валидный.
                                    mp.setOnVideoSizeChangedListener { player, _, _ ->
                                        applyCenterCrop(textureView, player)
                                    }
                                    mp.setOnPreparedListener { player ->
                                        applyCenterCrop(textureView, player)
                                        // До нажатия Play показываем ПЕРВЫЙ КАДР (превью):
                                        // start()+seekTo(1)+pause() рисует кадр, поэтому
                                        // кружочек не остаётся чёрным до тапа.
                                        runCatching {
                                            player.start()
                                            player.seekTo(1)
                                            player.pause()
                                        }
                                        isPlaying = false
                                        Log.d(
                                            TAG_VIDEO_NOTE,
                                            "onPrepared: первый кадр превью ${file.name} " +
                                                "(${file.length()} байт)"
                                        )
                                    }
                                    // Ошибка кодека/потока/битого файла: перехватываем
                                    // (return true), убираем повреждённый кэш и показываем
                                    // «Не удалось загрузить».
                                    mp.setOnErrorListener { _, what, extra ->
                                        Log.w(
                                            TAG_VIDEO_NOTE,
                                            "onError: what=$what extra=$extra — сбрасываю плеер и кэш"
                                        )
                                        isPlaying = false
                                        runCatching { mediaPlayer.value?.release() }
                                        mediaPlayer.value = null
                                        cachedFile?.let { f -> runCatching { f.delete() } }
                                        cachedFile = null
                                        loadFailed = true
                                        true
                                    }
                                    mp.prepareAsync()
                                    mediaPlayer.value = mp
                                } catch (e: Exception) {
                                    Log.e(TAG_VIDEO_NOTE, "не удалось подготовить MediaPlayer", e)
                                    runCatching { mp.release() }
                                    mediaPlayer.value = null
                                    loadFailed = true
                                }
                            }

                            override fun onSurfaceTextureSizeChanged(
                                surface: SurfaceTexture,
                                width: Int,
                                height: Int
                            ) {
                                mediaPlayer.value?.let { applyCenterCrop(textureView, it) }
                            }

                            override fun onSurfaceTextureDestroyed(
                                surface: SurfaceTexture
                            ): Boolean {
                                // Освобождаем плеер вместе с поверхностью, иначе после
                                // пересоздания кружка останутся «висячие» ресурсы.
                                runCatching { mediaPlayer.value?.release() }
                                mediaPlayer.value = null
                                isPlaying = false
                                return true
                            }

                            override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                        }
                    textureView
                }
            )
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Видеосообщение",
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(56.dp)
                )
                // Плашка ошибки/повтора: тап по кружку повторит загрузку.
                if (loadFailed) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Не удалось загрузить",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // Индикатор загрузки поверх чёрного круга.
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(48.dp),
                strokeWidth = 3.dp,
                color = Color.White
            )
        }

        // Кнопка вкл/выкл звука (поверх видео, правый верх).
        if (isPlaying) {
            IconButton(
                onClick = {
                    muted = !muted
                    mediaPlayer.value?.setVolume(
                        if (muted) 0f else 1f,
                        if (muted) 0f else 1f
                    )
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(34.dp)
            ) {
                Icon(
                    imageVector = if (muted) Icons.AutoMirrored.Filled.VolumeOff
                    else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = if (muted) "Включить звук" else "Выключить звук",
                    tint = Color.White
                )
            }
        }

    }   // <- закрывается Box (круг)

    // Бейджи ВНЕ `clip(CircleShape)` — размещены ПОД кругом, край круга их
    // больше не срезает.
    Row(
        modifier = Modifier
            .width(210.dp)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Длительность ролика — мягкая полупрозрачная капсула (как в Telegram).
        Text(
            text = MediaUtils.formatDuration(message.durationSec),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black.copy(alpha = 0.28f))
                .padding(horizontal = 7.dp, vertical = 2.dp)
        )
        // Время сообщения и галочки прочтения — такая же мягкая капсула.
        MessageMetaCapsule(
            timeText = timeText,
            isSentByMe = message.isSentByMe,
            isRead = message.isRead,
            backgroundAlpha = 0.28f
        )
    }
    }   // <- закрывается Column
}


/**
 * Круглая кнопка записи: микрофон (голосовое) или камера (видео-кружочек).
 *
 * Короткий тап (быстрее [RECORD_TAP_MAX_MS]) — переключение режима записи
 * (микрофон <-> камера) с лёгким тактильным откликом.
 * Удержание (дольше [RECORD_TAP_MAX_MS]) — запись выбранного формата; отпускание
 * — отправка, свайп влево за порог [cancelThresholdPx] — отмена (drag отдаётся в
 * [onDrag]). Во время записи вокруг кнопки пульсирует полупрозрачный ореол.
 */
@Composable
private fun RecordButton(
    recordMode: RecordMode,
    isEnabled: Boolean,
    isRecording: Boolean,
    cancelThresholdPx: Float,
    onDrag: (Float) -> Unit,
    onRecordStart: () -> Unit,
    onRecordStop: (Boolean) -> Unit,
    onToggleMode: () -> Unit
) {
    val currentStart by rememberUpdatedState(onRecordStart)
    val currentStop by rememberUpdatedState(onRecordStop)
    val currentToggleMode by rememberUpdatedState(onToggleMode)
    val currentDrag by rememberUpdatedState(onDrag)
    val haptics = LocalHapticFeedback.current

    // Пульсация ореола-подсветки вокруг кнопки.
    val transition = rememberInfiniteTransition(label = "record")
    val pulse by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "pulse"
    )

    // Компактная кнопка в обычном состоянии (36.dp — ровный зазор 4.dp внутри
    // капсулы 44.dp) и увеличенная (68.dp) с ореолом — ТОЛЬКО во время активной
    // записи голосового. Переход плавный, поэтому после записи кнопка возвращается.
    val circleSize by animateDpAsState(
        targetValue = if (isRecording) 68.dp else 36.dp,
        animationSpec = tween(180),
        label = "recordCircle"
    )
    val boxSize by animateDpAsState(
        targetValue = if (isRecording) 86.dp else 36.dp,
        animationSpec = tween(180),
        label = "recordBox"
    )
    val iconSize by animateDpAsState(
        targetValue = if (isRecording) 30.dp else 20.dp,
        animationSpec = tween(180),
        label = "recordIcon"
    )

    Box(modifier = Modifier.size(boxSize), contentAlignment = Alignment.Center) {
        if (isRecording) {
            // Полупрозрачное пульсирующее внешнее кольцо-ореол (как в Telegram).
            Box(
                modifier = Modifier
                    .size(circleSize)
                    .scale(pulse)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
            )
        }
        Box(
            modifier = Modifier
                .size(circleSize)
                .clip(CircleShape)
                .background(
                    if (isEnabled) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                )
                .pointerInput(recordMode, isEnabled) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var dragX = 0f

                        // Ждём до порога короткого тапа: если палец отпущен раньше —
                        // это тап (переключаем режим), иначе — начинаем запись.
                        val tapReleased = withTimeoutOrNull(RECORD_TAP_MAX_MS) {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) return@withTimeoutOrNull true
                            }
                            false
                        }

                        if (tapReleased == true) {
                            // Короткий тап (< порога): тактильный отклик и
                            // переключение режима микрофон <-> камера (без записи).
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentToggleMode()
                            return@awaitEachGesture
                        }

                        // Удержание: старт записи выбранного формата (голосовое при
                        // микрофоне, видео-кружочек при камере) и слежение за
                        // дальнейшим удержанием / свайпом влево (отмена).
                        currentStart()
                        var cancelled = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            dragX += change.positionChange().x
                            currentDrag(dragX.coerceIn(-cancelThresholdPx * 2f, 0f))
                            if (dragX <= -cancelThresholdPx) cancelled = true
                            if (!change.pressed) break
                        }
                        // Отпускание — отправка; свайп влево — отмена.
                        currentDrag(0f)
                        currentStop(cancelled)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (recordMode == RecordMode.Voice) Icons.Default.Mic
                else Icons.Default.Videocam,
                contentDescription = if (recordMode == RecordMode.Voice) {
                    "Записать голосовое сообщение"
                } else {
                    "Записать видеосообщение-кружочек"
                },
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

/**
 * Содержимое капсулы записи голосового (как в Telegram): пульсирующая красная
 * точка + таймер `0:01,9` слева и подсказка «< Сдвиньте для отмены» по центру.
 * Подсказка сдвигается вместе с пальцем ([dragOffsetPx]) и меняет цвет при
 * достижении порога отмены.
 */
@Composable
private fun RecordingCapsuleContent(
    elapsedMs: Long,
    dragOffsetPx: Float,
    cancelThresholdPx: Float,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val offsetDp = with(density) { dragOffsetPx.toDp() }
    val passedThreshold = -dragOffsetPx >= cancelThresholdPx

    val transition = rememberInfiniteTransition(label = "dot")
    val dotAlpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
        label = "dotAlpha"
    )

    // Плавная смена цвета подсказки при достижении порога отмены.
    val hintColor by animateColorAsState(
        targetValue = if (passedThreshold) MaterialTheme.colorScheme.error
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(200),
        label = "hintColor"
    )

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(Color.Red.copy(alpha = dotAlpha))
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = MediaUtils.formatVoiceTimer(elapsedMs),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = if (passedThreshold) "Отпустите для отмены" else "< Сдвиньте для отмены",
            style = MaterialTheme.typography.bodySmall,
            color = hintColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .offset(x = offsetDp)
        )
    }
}



// ===== Хелперы CameraX =====

/**
 * Безопасный поиск [LifecycleOwner] по цепочке [ContextWrapper] от [LocalContext].
 *
 * ВАЖНО: `androidx.lifecycle.compose.LocalLifecycleOwner` бросает
 * `IllegalStateException: CompositionLocal LocalLifecycleOwner not present`, если
 * его не предоставила активность (activity-compose < 1.9). Хостинг-активность
 * (`ComponentActivity`) сама реализует `LifecycleOwner`, поэтому находим её через
 * контекст — это работает независимо от версии библиотек.
 */
private fun Context.findLifecycleOwner(): LifecycleOwner? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is LifecycleOwner) return ctx
        ctx = ctx.baseContext
    }
    return null
}

/**
 * Привязывает камеру к жизненному циклу, перебирая селекторы: выбранную камеру
 * ([lensFacing]), затем камеры по умолчанию. Возвращает `true`, если привязка
 * удалась (на эмуляторах/устройствах без одной из камер это не падает).
 */
private fun bindCamera(
    provider: ProcessCameraProvider,
    owner: LifecycleOwner,
    preview: Preview,
    videoCapture: VideoCapture<Recorder>,
    lensFacing: Int
): Boolean {
    val selectors = listOf(
        CameraSelector.Builder().requireLensFacing(lensFacing).build(),
        CameraSelector.DEFAULT_BACK_CAMERA,
        CameraSelector.DEFAULT_FRONT_CAMERA
    )
    for (selector in selectors) {
        try {
            provider.bindToLifecycle(owner, selector, preview, videoCapture)
            return true
        } catch (e: Exception) {
            Log.w("ChatScreen", "Камера недоступна для селектора", e)
        }
    }
    return false
}

/**
 * Полноэкранный оверлей записи видео-кружочка: размытый тёмный фон, крупный
 * живой предпросмотр камеры в круге с круговой шкалой времени, кнопка
 * переключения фронтальной/задней камеры (доступна во время записи) и кнопки
 * «Отмена»/«Отправить».
 */
@Composable
private fun VideoNoteRecordingOverlay(
    videoCapture: VideoCapture<Recorder>,
    seconds: Int,
    onStartRecording: () -> Unit,
    onCancel: () -> Unit,
    onSend: () -> Unit
) {
    val context = LocalContext.current
    // Безопасно достаём LifecycleOwner через цепочку ContextWrapper — так не
    // возникает краш «CompositionLocal LocalLifecycleOwner not present»
    // (androidx.lifecycle.compose.LocalLifecycleOwner отсутствует при
    // activity-compose < 1.9, как в этом проекте).
    val lifecycleOwner = remember(context) { context.findLifecycleOwner() }
    // COMPATIBLE = TextureView: корректно работает внутри круглого clip/оверлея
    // Compose (SurfaceView может давать сбои графического буфера).
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val providerState = remember { mutableStateOf<ProcessCameraProvider?>(null) }
    // Фронтальная камера по умолчанию (как у кружочков в мессенджерах).
    var lensFacing by remember { mutableStateOf(CameraSelector.LENS_FACING_FRONT) }

    // Привязка камеры к жизненному циклу; при смене камеры — перепривязка.
    LaunchedEffect(lensFacing, lifecycleOwner) {
        val owner = lifecycleOwner
        if (owner == null) {
            Log.e("ChatScreen", "LifecycleOwner не найден — запись видео недоступна")
            return@LaunchedEffect
        }
        try {
            val provider = ProcessCameraProvider.awaitInstance(context)
            providerState.value = provider
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }
            provider.unbindAll()
            // Привязываем выбранную камеру; если её нет на устройстве — любую доступную.
            val bound = bindCamera(provider, owner, preview, videoCapture, lensFacing)
            if (bound) {
                // Камера привязана — стартуем запись (повторные вызовы игнорируются,
                // поэтому смена камеры запись не перезапускает).
                onStartRecording()
            } else {
                Log.e("ChatScreen", "Ни одну камеру не удалось привязать")
            }
        } catch (e: Exception) {
            Log.e("ChatScreen", "Не удалось привязать камеру", e)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            // Освобождаем камеру при закрытии оверлея.
            runCatching { providerState.value?.unbindAll() }
        }
    }

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.75f)),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(240.dp)
                        .clip(CircleShape)
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { previewView }
                    )
                    // Круговая шкала времени (до 01:00).
                    CircularProgressIndicator(
                        progress = {
                            (seconds.toFloat() / MediaUtils.MAX_RECORDING_SECONDS).coerceIn(0f, 1f)
                        },
                        modifier = Modifier.fillMaxSize(),
                        strokeWidth = 4.dp,
                        color = Color.Red,
                        trackColor = Color.White.copy(alpha = 0.25f)
                    )
                    // Таймер сверху круга.
                    Text(
                        text = MediaUtils.formatDuration(seconds),
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 14.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Black.copy(alpha = 0.4f))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Кнопка переключения фронтальной/задней камеры — доступна во
                // время записи, без прерывания записи.
                IconButton(
                    onClick = {
                        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_FRONT) {
                            CameraSelector.LENS_FACING_BACK
                        } else {
                            CameraSelector.LENS_FACING_FRONT
                        }
                    },
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.2f))
                ) {
                    Icon(
                        imageVector = Icons.Default.Cameraswitch,
                        contentDescription = "Переключить камеру",
                        tint = Color.White
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    TextButton(onClick = onCancel) {
                        Text("Отмена", color = Color.White)
                    }
                    Button(onClick = onSend) {
                        Text("Отправить")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Видеосообщение-кружочек · до 01:00",
                    color = Color.White.copy(alpha = 0.8f),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

