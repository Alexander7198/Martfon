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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.martfon.data.local.SavedAccount
import com.example.martfon.domain.presentation.viewmodels.ProfileViewModel
import com.example.martfon.ui.theme.BrandPalette

/** Максимальная длина текста «О себе» (совпадает с лимитом бэкенда). */
private const val MAX_BIO = 140

/**
 * Экран «Профиль» (Этап 3): крупный аватар с кнопкой камеры, имя и «О себе»
 * с редактированием, статус, ID/телефон и выход. Выбранный фон чата настраивается
 * на вкладке «Настройки».
 *
 * После смены имени/аватара вызывает [onProfileUpdated], чтобы имя/фото сразу
 * обновились в нижней капсуле и списке чатов (сквозная синхронизация).
 */
@Composable
fun ProfileScreen(
    firebaseToken: String,
    fallbackName: String,
    fallbackAvatarUrl: String?,
    onLogout: () -> Unit,
    onProfileUpdated: (displayName: String?, avatarUrl: String?) -> Unit,
    // Мультиаккаунт (Step 5.3): переключение на другой аккаунт и добавление нового.
    onAccountSwitched: () -> Unit = {},
    onAddAccount: () -> Unit = {},
    viewModel: ProfileViewModel = viewModel()
) {
    val context = LocalContext.current

    LaunchedEffect(firebaseToken) {
        viewModel.setAuthToken(firebaseToken)
        viewModel.refresh()
        viewModel.refreshAccounts()
    }

    val profile by viewModel.profile.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isUploading by viewModel.isUploading.collectAsState()
    val error by viewModel.error.collectAsState()
    val status by viewModel.status.collectAsState()
    val accounts by viewModel.accounts.collectAsState()
    val activeUid by viewModel.activeUid.collectAsState()

    val displayName = profile?.displayName?.takeIf { it.isNotBlank() } ?: fallbackName
    val avatarUrl = profile?.avatarUrl ?: fallbackAvatarUrl

    // Синхронизация наверх: свежие имя/аватар сразу уходят в капсулу и списки.
    LaunchedEffect(profile) {
        profile?.let { onProfileUpdated(it.displayName, it.avatarUrl) }
    }

    // Короткий тост об ошибке/успехе.
    LaunchedEffect(status, error) {
        val text = error ?: status
        if (!text.isNullOrBlank()) {
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
            if (error != null) viewModel.clearError() else viewModel.consumeStatus()
        }
    }

    var showEditDialog by remember { mutableStateOf(false) }

    // Открыт экран «Устройства и безопасность» (сессии + облачный пароль 2FA).
    var showSecurity by remember { mutableStateOf(false) }
    if (showSecurity) {
        SecurityScreen(
            firebaseToken = firebaseToken,
            onBack = { showSecurity = false }
        )
        return
    }

    // Выбор изображения из галереи → сжатие и загрузка аватара.
    val pickAvatar = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val bytes = readUriBytes(context, uri)
        if (bytes == null || bytes.isEmpty()) {
            Toast.makeText(context, "Не удалось прочитать изображение", Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }
        viewModel.uploadAvatar(bytes, uriFileName(context, uri) ?: "avatar.jpg", "image/jpeg")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(20.dp))
        Text(
            text = "Профиль",
            color = BrandPalette.Indigo,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            modifier = Modifier.align(Alignment.Start)
        )
        Spacer(Modifier.height(28.dp))

        // Крупный аватар + кнопка-камера для смены фото.
        Box(contentAlignment = Alignment.Center) {
            Avatar(
                title = displayName.ifBlank { "Я" },
                imageUrl = avatarUrl,
                size = 120.dp
            )
            if (isUploading) {
                Box(
                    modifier = Modifier
                        .size(120.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.35f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(34.dp),
                        strokeWidth = 3.dp,
                        color = Color.White
                    )
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(BrandPalette.Indigo)
                    .clickable(enabled = !isUploading) { pickAvatar.launch("image/*") },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PhotoCamera,
                    contentDescription = "Сменить фото",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        // Имя + кнопка редактирования.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = displayName.ifBlank { "Гость" },
                color = BrandPalette.OnSurface,
                fontWeight = FontWeight.SemiBold,
                fontSize = 20.sp
            )
            Spacer(Modifier.width(6.dp))
            IconButton(onClick = { showEditDialog = true }) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = "Редактировать профиль",
                    tint = BrandPalette.Indigo,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Статус «в сети».
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(BrandPalette.Online)
            )
            Spacer(Modifier.width(6.dp))
            Text(text = "в сети", color = BrandPalette.Online, fontSize = 14.sp)
        }

        Spacer(Modifier.height(20.dp))

        // Карточка «Аккаунты» (Step 5.3): мгновенное переключение между
        // сохранёнными на устройстве аккаунтами + добавление нового.
        AccountsCard(
            accounts = accounts,
            activeUid = activeUid,
            canAdd = accounts.size < viewModel.maxAccounts,
            onSelect = { account ->
                if (account.uid != activeUid && viewModel.switchAccount(account.uid)) {
                    Toast.makeText(
                        context,
                        "Аккаунт переключён: " +
                            (account.displayName ?: account.identifier ?: account.uid),
                        Toast.LENGTH_SHORT
                    ).show()
                    onAccountSwitched()
                }
            },
            onAdd = onAddAccount
        )
        Spacer(Modifier.height(12.dp))

        // Блок «О себе».
        ProfileInfoCard(
            title = "О себе",
            value = profile?.bio?.takeIf { it.isNotBlank() } ?: "Добавить информацию о себе",
            placeholder = profile?.bio.isNullOrBlank(),
            onEdit = { showEditDialog = true }
        )
        Spacer(Modifier.height(12.dp))

        // Информация об аккаунте (ID / телефон).
        ProfileInfoCard(
            title = "Аккаунт",
            value = buildString {
                // Показываем реальный `firebase_uid` (токен — это JWT, его не светим).
                append("ID: ${profile?.firebaseUid ?: firebaseToken}")
                val phone = profile?.phoneNumber
                if (!phone.isNullOrBlank()) append("\nТелефон: $phone")
            },
            placeholder = false,
            onEdit = null
        )

        Spacer(Modifier.height(12.dp))

        // Раздел «Устройства и безопасность» (активные сессии + облачный пароль).
        SecurityEntryCard(onClick = { showSecurity = true })

        Spacer(Modifier.height(24.dp))

        OutlinedButton(
            onClick = {
                // «Выйти»: удаляем ТОЛЬКО текущий аккаунт (TokenStorage.removeAccount
                // в MainActivity). Если на устройстве есть другие аккаунты —
                // мгновенно переключаемся на следующий, иначе открывается вход.
                onLogout()
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, BrandPalette.Border)
        ) {
            Text(text = "Выйти", color = BrandPalette.Indigo, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(120.dp))
    }

    if (showEditDialog) {
        EditProfileDialog(
            initialName = displayName,
            initialBio = profile?.bio.orEmpty(),
            isLoading = isLoading,
            onDismiss = { showEditDialog = false },
            onSave = { name, bio ->
                showEditDialog = false
                viewModel.updateProfile(name, bio)
            }
        )
    }
}

/** Пункт «Устройства и безопасность» — переход в раздел безопасности. */
@Composable
private fun SecurityEntryCard(onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = BrandPalette.Surface,
        border = BorderStroke(1.dp, BrandPalette.Border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = BrandPalette.Indigo,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Устройства и безопасность",
                    color = BrandPalette.OnSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Сессии, облачный пароль (2FA)",
                    color = BrandPalette.Muted,
                    fontSize = 13.sp
                )
            }
        }
    }
}

/**
 * Карточка «Аккаунты» (Step 5.3): список сохранённых на устройстве аккаунтов с
 * мгновенным переключением в один тап (как в Telegram) и кнопкой добавления
 * нового (если сохранено меньше [TokenStorage.MAX_ACCOUNTS]).
 */
@Composable
private fun AccountsCard(
    accounts: List<SavedAccount>,
    activeUid: String?,
    canAdd: Boolean,
    onSelect: (SavedAccount) -> Unit,
    onAdd: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = BrandPalette.Surface,
        border = BorderStroke(1.dp, BrandPalette.Border)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                text = "Аккаунты",
                color = BrandPalette.Muted,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            accounts.forEach { account ->
                val isActive = account.uid == activeUid
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(account) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Avatar(
                        title = account.displayName ?: account.identifier ?: "Аккаунт",
                        imageUrl = account.avatarUrl,
                        size = 40.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = account.displayName?.takeIf { it.isNotBlank() }
                                ?: "Без имени",
                            color = BrandPalette.OnSurface,
                            fontSize = 15.sp,
                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal
                        )
                        val subtitle = account.identifier ?: account.uid
                        if (subtitle.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = subtitle,
                                color = BrandPalette.Muted,
                                fontSize = 13.sp
                            )
                        }
                    }
                    if (isActive) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "Активный аккаунт",
                            tint = BrandPalette.Indigo,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            if (canAdd) {
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onAdd)
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        tint = BrandPalette.Indigo,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "+ Добавить аккаунт",
                        color = BrandPalette.Indigo,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

/** Карточка с заголовком и значением (для «О себе» и данных аккаунта). */
@Composable
private fun ProfileInfoCard(
    title: String,
    value: String,
    placeholder: Boolean,
    onEdit: (() -> Unit)?
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = BrandPalette.Surface,
        border = BorderStroke(1.dp, BrandPalette.Border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = BrandPalette.Muted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = value,
                    color = if (placeholder) BrandPalette.Muted else BrandPalette.OnSurface,
                    fontSize = 15.sp
                )
            }
            if (onEdit != null) {
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "Редактировать",
                        tint = BrandPalette.Indigo,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/** Диалог редактирования имени и «О себе» с кнопкой «Сохранить». */
@Composable
private fun EditProfileDialog(
    initialName: String,
    initialBio: String,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var bio by remember { mutableStateOf(initialBio) }
    val nameOk = name.trim().isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = "Редактировать профиль", fontWeight = FontWeight.SemiBold) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Имя") },
                    singleLine = true,
                    isError = !nameOk,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = bio,
                    onValueChange = { if (it.length <= MAX_BIO) bio = it },
                    label = { Text("О себе") },
                    supportingText = { Text("${bio.length}/$MAX_BIO") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, bio) }, enabled = nameOk && !isLoading) {
                Text(
                    text = "Сохранить",
                    color = BrandPalette.Indigo,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

/** Читает байты выбранного из галереи изображения. */
private fun readUriBytes(context: Context, uri: Uri): ByteArray? {
    return try {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    } catch (e: Exception) {
        Log.e("UserProfile", "Не удалось прочитать изображение", e)
        null
    }
}

/** Имя выбранного файла (для расширения объекта в Storage). */
private fun uriFileName(context: Context, uri: Uri): String? {
    return try {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    } catch (_: Exception) {
        null
    }
}

