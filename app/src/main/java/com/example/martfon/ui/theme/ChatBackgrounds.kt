package com.example.martfon.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.martfon.R

/**
 * Обои (фон) чата — графические темы из `res/drawable`. Каждая тема рисуется
 * растянутой на весь экран картинкой (`ContentScale.Crop`), без дополнительных
 * фигур поверх, чтобы переписка легко читалась.
 *
 * Порядок тем совпадает с сеткой в настройках:
 *  1. [SAGE_DREAMS] — «Шалфейный (Классический)» (по умолчанию);
 *  2. [MYATA] — «Свежая мята»;
 *  3. [WINTER_MAGIC] — «Зимняя сказка»;
 *  4. [MIDNIGHT_CHRISTMAS] — «Рождественская ночь»;
 *  5. [SPIDER_VIBES] — «Человек-паук»;
 *  6. [MARVEL_UNIVERSE] — «Вселенная Marvel».
 */
enum class ChatWallpaper(
    /** Название для карточки в настройках. */
    val title: String,
    /** Ресурс картинки-обоев в `res/drawable`. */
    @param:DrawableRes val resId: Int
) {
    SAGE_DREAMS("Шалфейный (Классический)", R.drawable.sage_dreams),
    MYATA("Свежая мята", R.drawable.myata),
    WINTER_MAGIC("Зимняя сказка", R.drawable.winter_magic),
    MIDNIGHT_CHRISTMAS("Рождественская ночь", R.drawable.midnight_christmas),
    SPIDER_VIBES("Человек-паук", R.drawable.spider_vibes),
    MARVEL_UNIVERSE("Вселенная Marvel", R.drawable.marvel_universe);

    companion object {
        /** Тема по умолчанию — «Шалфейный (Классический)». */
        val default: ChatWallpaper = SAGE_DREAMS

        /** Восстанавливает тему по имени (сохранённому в SharedPreferences). */
        fun fromKey(key: String?): ChatWallpaper =
            values().firstOrNull { it.name == key } ?: default
    }
}

/**
 * Растягивает выбранные обои на всю доступную область (100% экрана чата).
 * Обычно вызывается с `Modifier.fillMaxSize()` в корневом `Box` экрана.
 */
@Composable
fun ChatWallpaperBackground(
    wallpaper: ChatWallpaper,
    modifier: Modifier = Modifier
) {
    Image(
        painter = painterResource(id = wallpaper.resId),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
    )
}

/**
 * Мини-превью обоев для настроек: карточка с миниатюрой самой картинки,
 * названием и отметкой активного выбора. По тапу вызывает [onClick].
 */
@Composable
fun ChatWallpaperPreviewCard(
    wallpaper: ChatWallpaper,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(96.dp)
                .clip(shape)
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) BrandPalette.Indigo else BrandPalette.Border,
                    shape = shape
                )
        ) {
            ChatWallpaperBackground(wallpaper, Modifier.fillMaxSize())
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(BrandPalette.Indigo),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "Выбрано",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = wallpaper.title,
            color = if (selected) BrandPalette.IndigoDark else BrandPalette.OnSurface,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            textAlign = TextAlign.Center,
            maxLines = 2
        )
    }
}
