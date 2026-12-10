package com.example.martfon.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(
    primary = Purple80,
    secondary = PurpleGrey80,
    tertiary = Pink80
)

/**
 * Светлая схема приложения на основе фирменной палитры [BrandPalette]
 * (индиго-акцент, лавандовая подсветка, светлый холодный фон).
 */
private val LightColorScheme = lightColorScheme(
    primary = BrandPalette.Indigo,
    onPrimary = Color.White,
    primaryContainer = BrandPalette.Lavender,
    onPrimaryContainer = BrandPalette.IndigoDark,
    secondary = BrandPalette.IndigoDark,
    onSecondary = Color.White,
    secondaryContainer = BrandPalette.Lavender,
    onSecondaryContainer = BrandPalette.IndigoDark,
    tertiary = BrandPalette.Indigo,
    onTertiary = Color.White,
    background = BrandPalette.Background,
    onBackground = BrandPalette.OnSurface,
    surface = BrandPalette.Surface,
    onSurface = BrandPalette.OnSurface,
    surfaceVariant = BrandPalette.Lavender,
    onSurfaceVariant = BrandPalette.Muted,
    outline = BrandPalette.Border,
    outlineVariant = BrandPalette.Border
)

@Composable
fun MartfonTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color (Material You) отключён, чтобы всегда использовалась фирменная палитра.
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}