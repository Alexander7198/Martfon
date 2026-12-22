package com.example.martfon.domain.presentation.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.martfon.data.network.dto.SessionDto
import com.example.martfon.domain.presentation.viewmodels.SecurityViewModel
import com.example.martfon.domain.util.TimeUtils
import com.example.martfon.ui.theme.BrandPalette

/**
 * Экран «Устройства и безопасность» (Step 5.2).
 *
 * Показывает активные сессии устройств (с бейджами «Текущее устройство» /
 * «Доверенное»), позволяет завершить все прочие сеансы (`POST
 * /api/sessions/terminate-others`) или отдельную сессию (`DELETE
 * /api/sessions/<id>`), а также установить/сменить облачный пароль 2FA и
 * указать резервный Email (`POST /api/auth/2fa`). Ответ `403` (новая сессия на
 * 24-часовом карантине) выводится понятным текстом сервера.
 */
@Composable
fun SecurityScreen(
    firebaseToken: String,
    onBack: () -> Unit,
    viewModel: SecurityViewModel = viewModel()
) {
    val context = LocalContext.current

    LaunchedEffect(firebaseToken) {
        viewModel.setAuthToken(firebaseToken)
        viewModel.load()
    }

    val sessions by viewModel.sessions.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isSaving2fa by viewModel.isSaving2fa.collectAsState()
    val error by viewModel.error.collectAsState()
    val status by viewModel.status.collectAsState()

    // Тост об ошибке/успехе (единообразно с экраном «Профиль»).
    LaunchedEffect(status, error) {
        val text = error ?: status
        if (!text.isNullOrBlank()) {
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
            if (error != null) viewModel.clearError() else viewModel.consumeStatus()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BrandPalette.Background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
    ) {
        // Шапка с кнопкой «Назад».
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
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
                text = "Устройства и безопасность",
                color = BrandPalette.Indigo,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp
            )
        }

        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            SectionTitle("Активные сессии")

            if (isLoading && sessions.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = BrandPalette.Indigo)
                }
            } else if (sessions.isEmpty()) {
                Text(
                    text = "Нет активных сессий",
                    color = BrandPalette.Muted,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                sessions.forEach { session ->
                    SessionCard(
                        session = session,
                        onTerminate = { session.id?.let { viewModel.terminateSession(it) } }
                    )
                    Spacer(Modifier.height(10.dp))
                }
            }

            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = { viewModel.terminateOthers() },
                enabled = sessions.any { !it.isCurrent && !it.isRevoked },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, BrandPalette.Border)
            ) {
                Text(
                    text = "Завершить все другие сеансы",
                    color = BrandPalette.Indigo,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(Modifier.height(26.dp))

            SectionTitle("Облачный пароль (2FA)")
            TwoFactorCard(
                isSaving = isSaving2fa,
                onSave = { password, recovery -> viewModel.setTwoFactor(password, recovery) }
            )

            Spacer(Modifier.height(40.dp))
        }
    }
}

/** Заголовок раздела. */
@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        color = BrandPalette.Indigo,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)
    )
}

/** Карточка одной активной сессии устройства. */
@Composable
private fun SessionCard(session: SessionDto, onTerminate: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = BrandPalette.Surface,
        border = BorderStroke(1.dp, BrandPalette.Border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(BrandPalette.Lavender, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PhoneAndroid,
                    contentDescription = null,
                    tint = BrandPalette.Indigo,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = session.displayName,
                    color = BrandPalette.OnSurface,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = sessionMeta(session),
                    color = BrandPalette.Muted,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(6.dp))
                Row {
                    if (session.isCurrent) {
                        SessionBadge("Текущее устройство", BrandPalette.Indigo)
                    }
                    if (session.isTrusted) {
                        if (session.isCurrent) Spacer(Modifier.width(6.dp))
                        SessionBadge("Доверенное", BrandPalette.Online)
                    }
                }
            }
            if (!session.isCurrent && !session.isRevoked) {
                TextButton(onClick = onTerminate) {
                    Text(text = "Завершить", color = BrandPalette.Indigo)
                }
            }
        }
    }
}

/** Строка «IP: … · активность: …» для карточки сессии. */
private fun sessionMeta(session: SessionDto): String {
    val parts = mutableListOf<String>()
    session.ipAddress?.takeIf { it.isNotBlank() }?.let { parts.add("IP: $it") }
    session.lastActiveAt?.takeIf { it.isNotBlank() }?.let {
        parts.add("активность: ${TimeUtils.formatLastSeen(it)}")
    }
    return if (parts.isEmpty()) "Активность неизвестна" else parts.joinToString("  ·  ")
}

/** Небольшой цветной бейдж (текущее устройство / доверенное). */
@Composable
private fun SessionBadge(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.12f),
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

/** Форма установки/смены облачного пароля 2FA и резервного Email. */
@Composable
private fun TwoFactorCard(isSaving: Boolean, onSave: (String, String?) -> Unit) {
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var recoveryEmail by remember { mutableStateOf("") }

    val passwordOk = password.trim().length >= 4
    val match = password == confirm
    val canSave = passwordOk && match && !isSaving

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = BrandPalette.Surface,
        border = BorderStroke(1.dp, BrandPalette.Border)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Пароль запрашивается при входе с нового устройства. " +
                    "Резервный Email нужен для восстановления доступа.",
                color = BrandPalette.Muted,
                fontSize = 12.sp
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Облачный пароль") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                isError = password.isNotEmpty() && !passwordOk,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = BrandPalette.Indigo,
                    unfocusedBorderColor = BrandPalette.Border,
                    cursorColor = BrandPalette.Indigo
                )
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = confirm,
                onValueChange = { confirm = it },
                label = { Text("Повторите пароль") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                isError = confirm.isNotEmpty() && !match,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = BrandPalette.Indigo,
                    unfocusedBorderColor = BrandPalette.Border,
                    cursorColor = BrandPalette.Indigo
                )
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = recoveryEmail,
                onValueChange = { recoveryEmail = it },
                label = { Text("Резервный Email") },
                placeholder = { Text("name@example.com") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = BrandPalette.Indigo,
                    unfocusedBorderColor = BrandPalette.Border,
                    cursorColor = BrandPalette.Indigo
                )
            )
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = { onSave(password.trim(), recoveryEmail.trim().ifBlank { null }) },
                enabled = canSave,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = BrandPalette.Indigo,
                    contentColor = Color.White
                )
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                } else {
                    Text(text = "Сохранить", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}


