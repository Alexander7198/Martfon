package com.example.martfon.domain.presentation.screens

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.martfon.data.network.dto.ChatDetailDto
import com.example.martfon.data.network.dto.ParticipantDto
import com.example.martfon.data.network.dto.UserDto
import com.example.martfon.domain.presentation.viewmodels.ChatInfoViewModel
import com.example.martfon.ui.theme.BrandPalette

/**
 * Экран информации о чате (открывается по тапу на шапку в [ChatScreen]).
 *
 * Для всех участников: аватар, название и полный список участников с пометкой
 * «Админ» у создателя. Для админа (role == "admin") дополнительно: смена
 * названия, загрузка аватарки из галереи, «Добавить участника» и удаление
 * обычных участников. Обычным участникам кнопки редактирования скрыты.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatInfoScreen(
    chatId: String,
    firebaseToken: String,
    onBack: () -> Unit,
    onLeft: () -> Unit = onBack,
    // Тап по участнику — открыть его профиль (обрабатывает ChatScreen).
    onOpenUserProfile: ((userId: String) -> Unit)? = null,
    viewModel: ChatInfoViewModel = viewModel()
) {
    LaunchedEffect(chatId, firebaseToken) {
        viewModel.setAuthToken(firebaseToken)
        viewModel.setChatId(chatId)
        viewModel.refresh()
    }

    val detail by viewModel.detail.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val error by viewModel.error.collectAsState()
    val candidates by viewModel.candidates.collectAsState()
    val isUploading by viewModel.isUploading.collectAsState()
    val left by viewModel.left.collectAsState()

    // После успешного выхода из группы закрываем этот экран и уходим на главный.
    LaunchedEffect(left) {
        if (left) onLeft()
    }

    val context = LocalContext.current

    // Всплывающее сообщение об ошибке (чтобы сбой загрузки был виден).
    LaunchedEffect(error) {
        if (!error.isNullOrBlank()) {
            Toast.makeText(context, error, Toast.LENGTH_LONG).show()
        }
    }

    // Выбор картинки из галереи для аватарки чата (только админ).
    val pickAvatar = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult

        val bytes = try {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        } catch (e: Exception) {
            null
        }
        if (bytes == null || bytes.isEmpty()) {
            Toast.makeText(context, "Не удалось прочитать изображение", Toast.LENGTH_LONG).show()
            return@rememberLauncherForActivityResult
        }

        // Конкретный MIME по сигнатуре байтов (getType() может вернуть image/*).
        val mime = sniffImageMime(bytes)
        val name = queryDisplayName(context, uri) ?: "chat_avatar"
        Log.d("ChatAvatar", "Выбрано изображение: uri=$uri, mime=$mime, size=${bytes.size} байт")
        viewModel.uploadAvatar(bytes, name, mime)
    }

    var showRename by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }
    var showLeaveConfirm by remember { mutableStateOf(false) }
    var participantPendingRemove by remember { mutableStateOf<ParticipantDto?>(null) }

    Scaffold(
        containerColor = BrandPalette.Background,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                title = {
                    Text(if (detail?.looksLikeGroup == true) "Информация о группе" else "Информация о чате")
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BrandPalette.Surface)
            )
        }
    ) { padding ->
        val d = detail
        when {
            d == null && isLoading -> {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = BrandPalette.Indigo)
                }
            }
            d == null -> {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    Text(error ?: "Не удалось загрузить чат", color = BrandPalette.Muted)
                }
            }
            else -> ChatInfoContent(
                modifier = Modifier.padding(padding),
                detail = d,
                isAdmin = d.isAdmin,
                isUploading = isUploading,
                errorMessage = error,
                onPickAvatar = { pickAvatar.launch("image/*") },
                onRename = { showRename = true },
                onAddParticipant = { viewModel.loadCandidates(); showAdd = true },
                onRemoveParticipant = { participantPendingRemove = it },
                onOpenUserProfile = onOpenUserProfile,
                onLeave = { showLeaveConfirm = true }
            )
        }
    }

    if (showRename && detail != null) {
        RenameDialog(
            initial = detail!!.displayTitle,
            onDismiss = { showRename = false },
            onConfirm = { viewModel.updateTitle(it); showRename = false }
        )
    }

    if (showAdd) {
        AddParticipantDialog(
            candidates = candidates,
            onDismiss = { showAdd = false },
            onPick = { viewModel.addParticipant(it); showAdd = false }
        )
    }

    participantPendingRemove?.let { p ->
        AlertDialog(
            onDismissRequest = { participantPendingRemove = null },
            title = { Text("Удалить участника?") },
            text = { Text("Пользователь «${p.title}» будет удалён из чата.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.removeParticipant(p.firebaseUid.orEmpty())
                    participantPendingRemove = null
                }) {
                    Text("Удалить", color = Color(0xFFD32F2F), fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { participantPendingRemove = null }) { Text("Отмена") }
            }
        )
    }

    if (showLeaveConfirm) {
        AlertDialog(
            onDismissRequest = { showLeaveConfirm = false },
            title = { Text("Выйти из группы?") },
            text = {
                Text(
                    "Вы покинете группу «${detail?.displayTitle ?: ""}». " +
                        "Вернуться можно будет только после повторного добавления."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showLeaveConfirm = false
                    viewModel.leaveChat()
                }) {
                    Text("Выйти", color = Color(0xFFD32F2F), fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveConfirm = false }) { Text("Отмена") }
            }
        )
    }
}

@Composable
private fun ChatInfoContent(
    modifier: Modifier,
    detail: ChatDetailDto,
    isAdmin: Boolean,
    isUploading: Boolean,
    errorMessage: String?,
    onPickAvatar: () -> Unit,
    onRename: () -> Unit,
    onAddParticipant: () -> Unit,
    onRemoveParticipant: (ParticipantDto) -> Unit,
    onOpenUserProfile: ((userId: String) -> Unit)?,
    onLeave: () -> Unit
) {
    LazyColumn(
        modifier = modifier.fillMaxSize().background(BrandPalette.Background)
    ) {
        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Avatar(title = detail.displayTitle, imageUrl = detail.avatarUrl, size = 96.dp)
                    if (isUploading) {
                        Box(
                            modifier = Modifier
                                .size(96.dp)
                                .clip(CircleShape)
                                .background(Color(0x66000000)),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier.size(32.dp),
                                strokeWidth = 3.dp
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    detail.displayTitle,
                    color = BrandPalette.OnSurface,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp
                )
                Spacer(Modifier.height(4.dp))
                Text("${detail.participants.size} участников", color = BrandPalette.Muted, fontSize = 14.sp)

                if (isAdmin) {
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ActionButton(icon = Icons.Filled.Edit, label = "Изменить", onClick = onRename)
                        ActionButton(icon = Icons.Filled.PhotoCamera, label = "Аватар", onClick = onPickAvatar)
                    }
                }
            }
        }

        item {
            Text(
                "Участники",
                color = BrandPalette.Muted, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 6.dp)
            )
        }

        items(
            items = detail.participants,
            key = { it.firebaseUid ?: it.hashCode().toString() }
        ) { p ->
            ParticipantRow(
                p = p,
                canRemove = isAdmin && !p.isAdmin,
                onRemove = { onRemoveParticipant(p) },
                onClick = {
                    p.firebaseUid?.takeIf { it.isNotBlank() }?.let { uid ->
                        onOpenUserProfile?.invoke(uid)
                    }
                }
            )
        }

        if (isAdmin) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onAddParticipant() }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = BrandPalette.Indigo)
                    Spacer(Modifier.width(12.dp))
                    Text("Добавить участника", color = BrandPalette.Indigo, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        errorMessage?.let { msg ->
            item { Text(msg, color = Color(0xFFD32F2F), modifier = Modifier.padding(16.dp)) }
        }

        // Красная кнопка «Выйти из группы» (только для групповых чатов).
        if (detail.looksLikeGroup) {
            item {
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onLeave,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Выйти из группы", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun ActionButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, BrandPalette.Indigo)
    ) {
        Icon(icon, contentDescription = null, tint = BrandPalette.Indigo, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = BrandPalette.Indigo)
    }
}

@Composable
private fun ParticipantRow(
    p: ParticipantDto,
    canRemove: Boolean,
    onRemove: () -> Unit,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = onClick != null) { onClick?.invoke() }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(title = p.title, imageUrl = p.avatarUrl, size = 48.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = p.title,
                color = BrandPalette.OnSurface,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (p.isAdmin) {
                Spacer(Modifier.height(3.dp))
                Surface(shape = RoundedCornerShape(8.dp), color = BrandPalette.Lavender) {
                    Text(
                        text = "Админ",
                        color = BrandPalette.IndigoDark,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }
        if (canRemove) {
            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "Удалить участника",
                    tint = Color(0xFFD32F2F)
                )
            }
        }
    }
}

/** Диалог смены названия чата (только для админа). */
@Composable
private fun RenameDialog(
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Название чата") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                placeholder = { Text("Введите название") }
            )
        },
        confirmButton = {
            TextButton(onClick = { if (text.isNotBlank()) onConfirm(text.trim()) }) {
                Text("Сохранить")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

/** Диалог «Добавить участника»: список пользователей, которых нет в чате. */
@Composable
private fun AddParticipantDialog(
    candidates: List<UserDto>,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Добавить участника") },
        text = {
            if (candidates.isEmpty()) {
                Text("Нет доступных пользователей", color = BrandPalette.Muted)
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    items(
                        items = candidates,
                        key = { it.firebaseUid ?: it.id ?: it.hashCode().toString() }
                    ) { u ->
                        val uid = u.firebaseUid
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = uid != null) { uid?.let(onPick) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Avatar(
                                title = u.displayName ?: u.phoneNumber ?: "?",
                                imageUrl = u.avatarUrl,
                                size = 40.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = u.displayName ?: u.phoneNumber ?: "Без имени",
                                    color = BrandPalette.OnSurface,
                                    fontWeight = FontWeight.SemiBold
                                )
                                u.phoneNumber?.let { Text(it, color = BrandPalette.Muted, fontSize = 13.sp) }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } }
    )
}

/** Читает отображаемое имя файла из content:// URI (для multipart). */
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

/** Определяет MIME картинки по сигнатуре байтов (image/png|jpeg|gif|webp). */
private fun sniffImageMime(bytes: ByteArray): String = when {
    bytes.size >= 8 &&
        bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
        bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte() -> "image/png"
    bytes.size >= 3 &&
        bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() &&
        bytes[2] == 0xFF.toByte() -> "image/jpeg"
    bytes.size >= 6 &&
        bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
        bytes[2] == 'F'.code.toByte() -> "image/gif"
    bytes.size >= 12 &&
        bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
        bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
        bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
        bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte() -> "image/webp"
    else -> "image/jpeg"
}
