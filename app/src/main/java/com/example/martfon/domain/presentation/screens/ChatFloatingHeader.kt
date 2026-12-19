package com.example.martfon.domain.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.martfon.data.network.dto.ParticipantDto
import com.example.martfon.ui.theme.BrandPalette

/**
 * «Парящая» капсула в стиле матового стекла: полупрозрачная поверхность,
 * тонкая светлая обводка и лёгкая тень. Используется для плавающей шапки чата.
 */
@Composable
private fun GlassPill(
    shape: Shape,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = shape,
        // Плотная (непрозрачная) капсула: сообщения под ней не просвечивают.
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.5f)),
        shadowElevation = 2.dp
    ) {
        content()
    }
}

/**
 * Плавающая верхняя панель чата из трёх отдельных «парящих» капсул поверх обоев:
 *  - левый островок — круглая кнопка «Назад» (если есть куда возвращаться);
 *  - центральная капсула — аватар, название и строка статуса (клик по аватару/
 *    названию открывает информацию о чате, клик по статусу — список участников)
 *    и кнопка быстрого переключения аккаунта (⇄) с выпадающим меню;
 *  - правый островок — круглая кнопка выхода из чата/группы.
 *
 * Панель не перекрывает список: фон прозрачный, а сообщения при прокрутке уходят
 * ПОД капсулы (см. `contentPadding` у списка сообщений в `ChatScreen`).
 */
@Composable
fun FloatingChatHeader(
    modifier: Modifier = Modifier,
    showBack: Boolean,
    onBack: () -> Unit,
    title: String,
    avatarUrl: String?,
    onInfoClick: () -> Unit,
    groupChat: Boolean,
    participantCount: Int,
    onlineCount: Int,
    privateStatusText: String?,
    privateOnline: Boolean,
    // Офлайн: сервер недоступен, показываем сохранённые из Room сообщения.
    // В центральной капсуле под названием чата выводится «Ожидание сети...».
    isOffline: Boolean = false,
    onParticipantsClick: () -> Unit,
    participants: List<ParticipantDto>,
    participantsLoading: Boolean,
    currentUid: String,
    menuExpanded: Boolean,
    onMenuExpandedChange: (Boolean) -> Unit,
    onSwitchUser: (String) -> Unit,
    onLogout: () -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1) Левый островок — назад.
        if (showBack) {
            GlassPill(shape = CircleShape, modifier = Modifier.size(44.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Назад",
                        tint = BrandPalette.IndigoDark,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // 2) Центральная капсула: аватар + название/статус + переключение аккаунта.
        GlassPill(
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .weight(1f)
                .height(46.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.clickable(onClick = onInfoClick),
                    contentAlignment = Alignment.Center
                ) {
                    Avatar(title = title, imageUrl = avatarUrl, size = 34.dp)
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onInfoClick)
                ) {
                    Text(
                        text = title,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isOffline) {
                        // Офлайн: сервер недоступен, на экране сохранённые из Room
                        // сообщения. Компактный статус прямо под названием чата
                        // (заменяет прежнюю чёрную плашку поверх первого сообщения).
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFFB020))
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Ожидание сети...",
                                style = MaterialTheme.typography.bodySmall,
                                color = BrandPalette.Muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else if (groupChat && participantCount > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable(onClick = onParticipantsClick)
                        ) {
                            if (onlineCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(BrandPalette.Online)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                text = participantsLabel(participantCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = BrandPalette.Muted,
                                maxLines = 1
                            )
                            if (onlineCount > 0) {
                                Text(
                                    text = ", ",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BrandPalette.Muted
                                )
                                Text(
                                    text = "$onlineCount в сети",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BrandPalette.Online,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    } else if (!groupChat && privateStatusText != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (privateOnline) BrandPalette.Online else Color.Gray)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = privateStatusText,
                                style = MaterialTheme.typography.bodySmall,
                                color = BrandPalette.Muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                // Кнопка быстрого переключения аккаунта ⇄ с выпадающим меню.
                Box {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable(
                                enabled = !participantsLoading && participants.isNotEmpty(),
                                onClick = { onMenuExpandedChange(true) }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (participantsLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.SwapHoriz,
                                contentDescription = "Сменить аккаунт (участники чата)",
                                tint = BrandPalette.IndigoDark,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { onMenuExpandedChange(false) }
                    ) {
                        participants.forEach { participant ->
                            val uid = participant.firebaseUid
                            val isCurrent = uid != null && uid == currentUid
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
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
                                    onMenuExpandedChange(false)
                                    if (uid != null && !isCurrent) {
                                        onSwitchUser(uid)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        // 3) Правый островок — выход/меню чата.
        GlassPill(shape = CircleShape, modifier = Modifier.size(44.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(onClick = onLogout),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                    contentDescription = "Выйти",
                    tint = BrandPalette.IndigoDark,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
