package com.example.martfon.domain.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.martfon.domain.presentation.viewmodels.AuthStep
import com.example.martfon.domain.presentation.viewmodels.AuthUiState
import com.example.martfon.domain.presentation.viewmodels.AuthViewModel
import com.example.martfon.ui.theme.BrandPalette

/**
 * Боевой экран входа/регистрации по телефону или Email (Step 5.2).
 *
 * Три шага: (1) телефон/Email → код; (2) 6-значный код; (3) облачный пароль 2FA
 * (или экран ввода имени нового пользователя). Поддерживает 429-блокировку
 * (30/60 мин) с обратным отсчётом, `dev_code`-подсказку для отладки и сброс 2FA
 * через резервный Email. После успешного входа вызывает [onLoggedIn].
 */
@Composable
fun AuthScreen(
    onLoggedIn: () -> Unit,
    isAddingAccount: Boolean = false,
    onBack: (() -> Unit)? = null,
    viewModel: AuthViewModel = viewModel()
) {
    val state by viewModel.state.collectAsState()
    val loggedIn by viewModel.loggedIn.collectAsState()

    // Сбрасываем флоу при каждом входе на экран (вход или добавление аккаунта):
    // ViewModel живёт в Activity и иначе сохранил бы прошлое состояние/успех.
    LaunchedEffect(isAddingAccount) {
        viewModel.reset()
    }

    LaunchedEffect(loggedIn) {
        if (loggedIn) onLoggedIn()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BrandPalette.Background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (isAddingAccount) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { onBack?.invoke() }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Назад",
                        tint = BrandPalette.Indigo
                    )
                }
                Text(
                    text = "Добавить аккаунт",
                    color = BrandPalette.OnSurface,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp
                )
            }
            Spacer(Modifier.height(12.dp))
        } else {
            Spacer(Modifier.height(48.dp))
        }
        Text(
            text = "Martfon",
            color = BrandPalette.Indigo,
            fontWeight = FontWeight.Bold,
            fontSize = 30.sp
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = when (state.step) {
                AuthStep.IDENTIFIER -> "Войдите или создайте аккаунт по телефону или Email"
                AuthStep.CODE -> "Введите 6-значный код"
                AuthStep.TWO_FA -> "Двухфакторная защита"
                AuthStep.NAME -> "Как вас зовут?"
            },
            color = BrandPalette.Muted,
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(28.dp))

        when (state.step) {
            AuthStep.IDENTIFIER -> IdentifierStep(
                state = state,
                onRequestCode = { viewModel.requestCode(it) }
            )
            AuthStep.CODE -> CodeStep(
                state = state,
                onVerify = { viewModel.verifyCode(it) },
                onResend = { viewModel.resendCode() }
            )
            AuthStep.TWO_FA -> TwoFaStep(
                state = state,
                onVerify2fa = { viewModel.verify2fa(it) },
                onForgotPassword = { viewModel.startRecovery() },
                onSubmitRecovery = { viewModel.submitRecoveryCode(it) },
                onCancelRecovery = { viewModel.cancelRecovery() }
            )
            AuthStep.NAME -> NameStep(
                state = state,
                onSubmit = { viewModel.submitName(it) }
            )
        }

        Spacer(Modifier.height(40.dp))
    }
}

// ================= Шаг 1: телефон/Email =================

@Composable
private fun IdentifierStep(state: AuthUiState, onRequestCode: (String) -> Unit) {
    var identifier by remember { mutableStateOf("") }
    val locked = state.lockRemaining > 0
    val canSubmit = !state.isLoading && !locked && identifier.trim().isNotEmpty()

    OutlinedTextField(
        value = identifier,
        onValueChange = { identifier = it },
        label = { Text("Телефон или Email") },
        placeholder = { Text("+79991234567 или name@mail.ru") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        modifier = Modifier.fillMaxWidth(),
        colors = authFieldColors()
    )
    Spacer(Modifier.height(18.dp))
    PrimaryButton(text = "Получить код", isLoading = state.isLoading, enabled = canSubmit) {
        onRequestCode(identifier)
    }
    if (locked) {
        Spacer(Modifier.height(12.dp))
        StatusText(
            "Слишком много попыток. Повторите через ${formatDuration(state.lockRemaining)}.",
            isError = true
        )
    }
    ErrorNotice(state)
}

// ================= Имя нового пользователя =================

@Composable
private fun NameStep(state: AuthUiState, onSubmit: (String) -> Unit) {
    var name by remember { mutableStateOf("") }

    OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        label = { Text("Ваше имя") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        colors = authFieldColors()
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = "Это имя увидят ваши собеседники.",
        color = BrandPalette.Muted,
        fontSize = 12.sp
    )
    Spacer(Modifier.height(18.dp))
    PrimaryButton(
        text = "Продолжить",
        isLoading = state.isLoading,
        enabled = !state.isLoading && name.trim().isNotEmpty()
    ) { onSubmit(name) }
    ErrorNotice(state)
}

// ================= Общие компоненты =================

@Composable
private fun authFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = BrandPalette.Indigo,
    unfocusedBorderColor = BrandPalette.Border,
    cursorColor = BrandPalette.Indigo
)

@Composable
private fun PrimaryButton(
    text: String,
    isLoading: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = BrandPalette.Indigo,
            contentColor = Color.White
        )
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = Color.White
            )
        } else {
            Text(text = text, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun StatusText(text: String, isError: Boolean) {
    Text(
        text = text,
        color = if (isError) Color(0xFFD32F2F) else BrandPalette.Indigo,
        fontSize = 13.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun ErrorNotice(state: AuthUiState) {
    state.error?.let {
        Spacer(Modifier.height(14.dp))
        StatusText(it, isError = true)
    }
    state.notice?.let {
        Spacer(Modifier.height(14.dp))
        StatusText(it, isError = false)
    }
}

/** Форматирует секунды в «mm:ss». */
private fun formatDuration(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    return "%02d:%02d".format(safe / 60, safe % 60)
}

// ================= Шаг 2: 6-значный код =================

@Composable
private fun CodeStep(
    state: AuthUiState,
    onVerify: (String) -> Unit,
    onResend: () -> Unit
) {
    var code by remember { mutableStateOf("") }
    val locked = state.lockRemaining > 0

    Text(
        text = "Код отправлен на ${state.identifier}",
        color = BrandPalette.OnSurface,
        fontSize = 14.sp
    )
    Spacer(Modifier.height(18.dp))

    DigitCodeField(
        code = code,
        enabled = !state.isLoading && !locked,
        onCodeChange = { code = it }
    )

    Spacer(Modifier.height(12.dp))
    Text(
        text = if (state.codeExpiresIn > 0) {
            "Код действует: ${formatDuration(state.codeExpiresIn)}"
        } else {
            "Срок действия кода истёк — запросите новый"
        },
        color = if (state.codeExpiresIn > 0) BrandPalette.Muted else Color(0xFFD32F2F),
        fontSize = 13.sp
    )

    // Подсказка-чип `dev_code` (сервер в режиме разработки) — тап автозаполняет поле.
    state.devCode?.let { dev ->
        Spacer(Modifier.height(12.dp))
        DevCodeChip(devCode = dev, onClick = { code = dev })
    }

    Spacer(Modifier.height(18.dp))
    PrimaryButton(
        text = "Войти",
        isLoading = state.isLoading,
        enabled = !state.isLoading && !locked && code.length == 6
    ) { onVerify(code) }

    Spacer(Modifier.height(6.dp))
    TextButton(
        onClick = onResend,
        enabled = state.resendAfter == 0 && !state.isLoading && !locked
    ) {
        Text(
            text = if (state.resendAfter > 0) {
                "Отправить код повторно (${formatDuration(state.resendAfter)})"
            } else {
                "Отправить код повторно"
            },
            color = if (state.resendAfter > 0) BrandPalette.Muted else BrandPalette.Indigo,
            fontWeight = FontWeight.SemiBold
        )
    }
    if (locked) {
        Spacer(Modifier.height(10.dp))
        StatusText(
            "Слишком много попыток. Повторите через ${formatDuration(state.lockRemaining)}.",
            isError = true
        )
    }
    ErrorNotice(state)
}

// ================= Шаг 3: облачный пароль 2FA =================

@Composable
private fun TwoFaStep(
    state: AuthUiState,
    onVerify2fa: (String) -> Unit,
    onForgotPassword: () -> Unit,
    onSubmitRecovery: (String) -> Unit,
    onCancelRecovery: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var recoveryCode by remember { mutableStateOf("") }
    val locked = state.lockRemaining > 0

    if (!state.recoveryMode) {
        Text(
            text = "Введите облачный пароль",
            color = BrandPalette.OnSurface,
            fontSize = 14.sp
        )
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Облачный пароль") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
            colors = authFieldColors()
        )
        Spacer(Modifier.height(18.dp))
        PrimaryButton(
            text = "Войти",
            isLoading = state.isLoading,
            enabled = !state.isLoading && !locked && password.isNotBlank()
        ) { onVerify2fa(password) }
        Spacer(Modifier.height(6.dp))
        TextButton(onClick = onForgotPassword, enabled = !state.isLoading && !locked) {
            Text(
                text = "Забыли пароль?",
                color = BrandPalette.Indigo,
                fontWeight = FontWeight.SemiBold
            )
        }
    } else {
        Text(
            text = "Сброс пароля. Код отправлен на резервный Email" +
                (state.recoveryEmail?.let { " ($it)" } ?: "") + ".",
            color = BrandPalette.OnSurface,
            fontSize = 14.sp
        )
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = recoveryCode,
            onValueChange = { recoveryCode = it.filter { ch -> ch.isDigit() }.take(6) },
            label = { Text("Код из письма") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
            colors = authFieldColors()
        )
        if (state.recoveryRemaining > 0) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Код действует: ${formatDuration(state.recoveryRemaining)}",
                color = BrandPalette.Muted,
                fontSize = 13.sp
            )
        }
        state.recoveryDevCode?.let { dev ->
            Spacer(Modifier.height(12.dp))
            DevCodeChip(devCode = dev, onClick = { recoveryCode = dev })
        }
        Spacer(Modifier.height(18.dp))
        PrimaryButton(
            text = "Сбросить пароль",
            isLoading = state.isLoading,
            enabled = !state.isLoading && recoveryCode.length == 6
        ) { onSubmitRecovery(recoveryCode) }
        Spacer(Modifier.height(6.dp))
        TextButton(onClick = onCancelRecovery, enabled = !state.isLoading) {
            Text(text = "Отмена", color = BrandPalette.Indigo)
        }
    }
    if (locked) {
        Spacer(Modifier.height(10.dp))
        StatusText(
            "Слишком много попыток. Повторите через ${formatDuration(state.lockRemaining)}.",
            isError = true
        )
    }
    ErrorNotice(state)
}
// ================= Поля ввода кода и dev-подсказка =================

/**
 * Ячейки ввода 6 цифр: ряд из шести квадратов с невидимым `BasicTextField`
 * поверх — тап по любой ячейке открывает цифровую клавиатуру. Ввод фильтруется
 * до цифр и ограничен 6 символами.
 */
@Composable
private fun DigitCodeField(
    code: String,
    enabled: Boolean,
    onCodeChange: (String) -> Unit
) {
    val focusRequester = remember { FocusRequester() }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(6) { index ->
                val digit = code.getOrNull(index)?.toString().orEmpty()
                val filled = index < code.length
                Box(
                    modifier = Modifier
                        .size(width = 44.dp, height = 54.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (filled) BrandPalette.Lavender else BrandPalette.Surface)
                        .border(1.dp, BrandPalette.Border, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = digit,
                        color = BrandPalette.OnSurface,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp
                    )
                }
            }
        }
        BasicTextField(
            value = code,
            onValueChange = { new -> onCodeChange(new.filter { it.isDigit() }.take(6)) },
            enabled = enabled,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            cursorBrush = SolidColor(Color.Transparent),
            textStyle = TextStyle(color = Color.Transparent, fontSize = 1.sp),
            modifier = Modifier
                .matchParentSize()
                .focusRequester(focusRequester)
        )
    }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
}

/** Кликабельная подсказка с `dev_code` (только в режиме разработки сервера). */
@Composable
private fun DevCodeChip(devCode: String, onClick: () -> Unit) {
    Surface(
        color = BrandPalette.Lavender,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = "Код для теста: $devCode (нажмите, чтобы подставить)",
            color = BrandPalette.Indigo,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}



