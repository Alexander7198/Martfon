package com.example.martfon.domain.presentation.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.martfon.data.network.ApiConfig
import com.example.martfon.data.network.dto.CommonGroupDto
import com.example.martfon.domain.presentation.viewmodels.UserProfileViewModel
import com.example.martfon.domain.util.TimeUtils
import com.example.martfon.ui.theme.BrandPalette

/** Вкладки нижнего блока профиля. «Общие группы» — рабочая, остальные — заглушки. */
private enum class ProfileTab(val title: String) {
    GROUPS("Общие группы"),
    MEDIA("Медиа"),
    GIFTS("Подарки")
}

/** Текст-заглушка для ещё не готовых функций/разделов. */
private const val STUB_FEATURE = "Функция скоро появится"
private const val STUB_SECTION = "Раздел в разработке"

/**
 * Экран профиля ДРУГОГО пользователя в стиле Telegram (открывается по тапу на
 * аватар/имя в чате, на участника группы или на шапку личного чата).
 *
 * Сверху — полноширинная шапка-фото (или градиент с инициалами) с мягким
 * тёмным градиентом, именем и живым статусом; ниже — ряд быстрых кнопок
 * (рабочая «Чат» + заглушки «Звук»/«Звонок»/«Видео»), карточки «О себе» и
 * «Телефон / ID» (с копированием) и вкладки «Общие группы» (рабочая),
 * «Медиа»/«Подарки» (заглушки).
 *
 * @param onOpenChat рабочая кнопка «Чат»: открыть/создать личный чат.
 * @param onOpenGroup переход в общий групповой чат по тапу.
 */
@Composable
fun UserProfileScreen(
    userId: String,
    firebaseToken: String,
    onBack: () -> Unit,
    onOpenChat: (userId: String, title: String) -> Unit = { _, _ -> },
    onOpenGroup: (chatId: String, title: String) -> Unit = { _, _ -> },
    viewModel: UserProfileViewModel = viewModel()
) {
    LaunchedEffect(userId, firebaseToken) {
        viewModel.setAuthToken(firebaseToken)
        viewModel.setUserId(userId)
        viewModel.refresh()
    }

    val profile by viewModel.profile.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val error by viewModel.error.collectAsState()

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val displayName = profile?.displayName?.takeIf { it.isNotBlank() }
        ?: profile?.phoneNumber?.takeIf { it.isNotBlank() }
        ?: userId

    // Живой статус: «в сети» или «был(а) ...».
    val online = profile?.online == true
    val statusText = when {
        online -> "в сети"
        !profile?.lastSeen.isNullOrBlank() -> TimeUtils.formatLastSeen(profile?.lastSeen)
        else -> ""
    }

    var selectedTab by remember { mutableStateOf(ProfileTab.GROUPS) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BrandPalette.Background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
        ) {
            // 1) Верхняя полноширинная шапка-фото + кнопка «Назад».
            ProfileHeader(
                displayName = displayName,
                avatarUrl = profile?.avatarUrl,
                statusText = statusText,
                online = online,
                onBack = onBack
            )

            // 2) Ряд быстрых кнопок под фото.
            QuickActionsRow(
                onChat = { onOpenChat(userId, displayName) },
                onStub = { Toast.makeText(context, STUB_FEATURE, Toast.LENGTH_SHORT).show() }
            )

            when {
                // Первичная загрузка (данных профиля ещё нет).
                isLoading && profile == null -> {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = BrandPalette.Indigo)
                    }
                }

                // Не удалось загрузить / пользователь не найден.
                profile == null && !error.isNullOrBlank() -> {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(error ?: "", color = BrandPalette.Muted, fontSize = 15.sp)
                    }
                }

                else -> {
                    Spacer(Modifier.height(2.dp))

                    // 3) Карточка «О себе».
                    InfoCard(
                        title = "О себе",
                        value = profile?.bio?.takeIf { it.isNotBlank() } ?: "Не указано",
                        muted = profile?.bio.isNullOrBlank(),
                        onCopy = null
                    )
                    Spacer(Modifier.height(10.dp))

                    // 4) Карточка «Телефон / ID» (с копированием по тапу).
                    val phoneOrId = profile?.phoneNumber?.takeIf { it.isNotBlank() }
                        ?: profile?.firebaseUid?.takeIf { it.isNotBlank() }
                        ?: userId
                    InfoCard(
                        title = "Телефон / ID",
                        value = phoneOrId,
                        muted = false,
                        onCopy = {
                            clipboard.setText(AnnotatedString(phoneOrId))
                            Toast.makeText(context, "Скопировано", Toast.LENGTH_SHORT).show()
                        }
                    )

                    Spacer(Modifier.height(16.dp))

                    // 5) Нижний блок вкладок.
                    ProfileTabsRow(selected = selectedTab, onSelect = { selectedTab = it })
                    Spacer(Modifier.height(12.dp))

                    when (selectedTab) {
                        ProfileTab.GROUPS -> CommonGroupsList(
                            groups = profile?.commonGroups ?: emptyList(),
                            onOpenGroup = onOpenGroup
                        )
                        else -> StubSection()
                    }
                }
            }

            Spacer(Modifier.height(28.dp))
        }
    }
}

/**
 * Верхняя полноширинная шапка профиля: фото на всю ширину (или градиент с
 * инициалами), мягкий тёмный градиент снизу, поверх которого белым шрифтом
 * выводится имя и живой статус; сверху слева — полупрозрачная круглая «Назад».
 */
@Composable
private fun ProfileHeader(
    displayName: String,
    avatarUrl: String?,
    statusText: String,
    online: Boolean,
    onBack: () -> Unit
) {
    val resolved = ApiConfig.resolveMedia(avatarUrl)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(300.dp)
    ) {
        // Фон: фото на всю ширину или красивый градиент с крупными инициалами.
        if (!resolved.isNullOrBlank()) {
            AsyncImage(
                model = resolved,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(BrandPalette.Indigo, BrandPalette.IndigoDark)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initialsOf(displayName),
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 96.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Мягкий тёмный градиент снизу — под ним белый текст читается чётко.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.62f)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                    )
                )
        )

        // Имя + статус поверх градиента (внизу слева).
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 20.dp, end = 20.dp, bottom = 18.dp)
        ) {
            Text(
                text = displayName,
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (statusText.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (online) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(BrandPalette.Online)
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = statusText,
                        color = if (online) BrandPalette.Online else Color.White.copy(alpha = 0.85f),
                        fontSize = 14.sp
                    )
                }
            }
        }

        // Полупрозрачная круглая кнопка «Назад» с учётом статус-бара.
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 12.dp, top = 8.dp)
                .size(40.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.32f))
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Назад",
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/** Крупные инициалы для заглушки-фото (до двух первых букв слов имени). */
private fun initialsOf(name: String): String {
    val parts = name.trim().split(' ').filter { it.isNotBlank() }
    val letters = when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(1)
        else -> parts[0].take(1) + parts[1].take(1)
    }
    return letters.uppercase()
}

/** Ряд быстрых кнопок под фото: рабочая «Чат» + заглушки «Звук»/«Звонок»/«Видео». */
@Composable
private fun QuickActionsRow(
    onChat: () -> Unit,
    onStub: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        QuickAction(
            icon = Icons.AutoMirrored.Filled.Chat,
            label = "Чат",
            modifier = Modifier.weight(1f),
            onClick = onChat
        )
        QuickAction(
            icon = Icons.Filled.Notifications,
            label = "Звук",
            modifier = Modifier.weight(1f),
            onClick = { onStub(STUB_FEATURE) }
        )
        QuickAction(
            icon = Icons.Filled.Call,
            label = "Звонок",
            modifier = Modifier.weight(1f),
            onClick = { onStub(STUB_FEATURE) }
        )
        QuickAction(
            icon = Icons.Filled.Videocam,
            label = "Видео",
            modifier = Modifier.weight(1f),
            onClick = { onStub(STUB_FEATURE) }
        )
    }
}

/** Полупрозрачная карточка-кнопка быстрого действия (стиль Telegram). */
@Composable
private fun QuickAction(
    icon: ImageVector,
    label: String,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .height(64.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = BrandPalette.Indigo.copy(alpha = 0.08f)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = BrandPalette.Indigo,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = label,
                color = BrandPalette.IndigoDark,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

/** Информационная карточка (заголовок + значение, опционально копирование). */
@Composable
private fun InfoCard(
    title: String,
    value: String,
    muted: Boolean,
    onCopy: (() -> Unit)?
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clickable(enabled = onCopy != null) { onCopy?.invoke() },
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
                    color = if (muted) BrandPalette.Muted else BrandPalette.OnSurface,
                    fontSize = 15.sp
                )
            }
            if (onCopy != null) {
                Icon(
                    imageVector = Icons.Filled.ContentCopy,
                    contentDescription = "Скопировать",
                    tint = BrandPalette.Indigo,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/** Нижний блок вкладок профиля (сегментированный переключатель). */
@Composable
private fun ProfileTabsRow(
    selected: ProfileTab,
    onSelect: (ProfileTab) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(14.dp),
        color = BrandPalette.Surface,
        border = BorderStroke(1.dp, BrandPalette.Border)
    ) {
        Row(modifier = Modifier
            .fillMaxWidth()
            .padding(4.dp)) {
            ProfileTab.values().forEach { tab ->
                val isSelected = tab == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) BrandPalette.Lavender else Color.Transparent)
                        .clickable { onSelect(tab) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab.title,
                        color = if (isSelected) BrandPalette.IndigoDark else BrandPalette.Muted,
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }
    }
}

/** Вкладка «Общие группы»: список общих групп с переходом в чат по тапу. */
@Composable
private fun CommonGroupsList(
    groups: List<CommonGroupDto>,
    onOpenGroup: (chatId: String, title: String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        if (groups.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = BrandPalette.Surface,
                border = BorderStroke(1.dp, BrandPalette.Border)
            ) {
                Text(
                    text = "Нет общих групп",
                    color = BrandPalette.Muted,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(16.dp)
                )
            }
            return@Column
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(BrandPalette.Surface),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            groups.forEach { group ->
                val id = group.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !id.isNullOrBlank()) {
                            if (!id.isNullOrBlank()) onOpenGroup(id, group.displayTitle)
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Avatar(
                        title = group.displayTitle,
                        imageUrl = group.avatarUrl,
                        size = 44.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = group.displayTitle,
                            color = BrandPalette.OnSurface,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Группа",
                            color = BrandPalette.Muted,
                            fontSize = 12.sp
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.Groups,
                        contentDescription = null,
                        tint = BrandPalette.Muted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/** Плашка-заглушка для вкладок «Медиа» и «Подарки» (разделы в разработке). */
@Composable
private fun StubSection() {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(16.dp),
        color = BrandPalette.Surface,
        border = BorderStroke(1.dp, BrandPalette.Border)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Filled.Image,
                contentDescription = null,
                tint = BrandPalette.Muted,
                modifier = Modifier.size(36.dp)
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = STUB_SECTION,
                color = BrandPalette.Muted,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
