package com.example.martfon.ui.theme

import androidx.compose.ui.graphics.Color

val Purple80 = Color(0xFFD0BCFF)
val PurpleGrey80 = Color(0xFFCCC2DC)
val Pink80 = Color(0xFFEFB8C8)

val Purple40 = Color(0xFF6650a4)
val PurpleGrey40 = Color(0xFF625b71)
val Pink40 = Color(0xFF7D5260)

/**
 * Фирменная палитра Martfon.
 *
 * Единый источник цветов бренда: используется во всех экранах,
 * чтобы палитра приложения (не «телеграмный» голубой) оставалась согласованной.
 * Меняешь цвет здесь — он меняется во всём приложении.
 */
object BrandPalette {

    /** Основной акцент: заголовок приложения, кнопка нового чата, бейджи непрочитанных. */
    val Indigo = Color(0xFF5B5CE6)

    /** Мягкий лавандовый фон активной вкладки в нижней капсуле. */
    val Lavender = Color(0xFFEAEAFE)

    /** Тёмно-индиговый текст и иконка активной вкладки. */
    val IndigoDark = Color(0xFF3730A3)

    /** Фон экрана: чистый светлый с лёгким холодным оттенком. */
    val Background = Color(0xFFF8F9FC)

    /** Поверхность карточек и плавающей капсулы: белая. */
    val Surface = Color(0xFFFFFFFF)

    /** Тонкая рамка капсулы и разделителей. */
    val Border = Color(0xFFE2E8F0)

    /** Приглушённый серо-синий: второстепенный текст и неактивные иконки. */
    val Muted = Color(0xFF8A93A6)

    /** Основной цвет текста. */
    val OnSurface = Color(0xFF1A1B25)

    /** Зелёный индикатор «в сети». */
    val Online = Color(0xFF22C55E)
}

