package com.example.martfon.data.local

import android.content.Context
import com.example.martfon.ui.theme.ChatWallpaper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Хранение выбранных обоев чата в [android.content.SharedPreferences].
 *
 * Значение отдаётся потоком [selected] (`StateFlow`), поэтому Compose-экраны
 * подписываются на него и фон обновляется мгновенно во всех чатах. Выбор
 * переживает перезапуск приложения (хранится в SharedPreferences).
 *
 * Класс — синглтон ([getInstance]): один общий поток на всё приложение, чтобы
 * главный экран (настройки) и экран чата видели одно и то же значение.
 */
class WallpaperPreferences private constructor(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _selected = MutableStateFlow(read())

    /** Текущие выбранные обои. */
    val selected: StateFlow<ChatWallpaper> = _selected.asStateFlow()

    /** Сохраняет выбор в SharedPreferences и мгновенно обновляет [selected]. */
    fun setSelected(wallpaper: ChatWallpaper) {
        prefs.edit().putString(KEY_SELECTED, wallpaper.name).apply()
        _selected.value = wallpaper
    }

    private fun read(): ChatWallpaper =
        ChatWallpaper.fromKey(prefs.getString(KEY_SELECTED, null))

    companion object {
        const val PREFS_NAME = "chat_wallpaper_prefs"
        private const val KEY_SELECTED = "selected_wallpaper"

        @Volatile
        private var instance: WallpaperPreferences? = null

        /** Общий экземпляр на всё приложение (ленивая инициализация, потокобезопасно). */
        fun getInstance(context: Context): WallpaperPreferences =
            instance ?: synchronized(this) {
                instance ?: WallpaperPreferences(context).also { instance = it }
            }
    }
}
