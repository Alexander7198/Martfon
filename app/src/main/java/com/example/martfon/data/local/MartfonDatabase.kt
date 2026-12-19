package com.example.martfon.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Локальная база Room — офлайн-кэш чатов и сообщений (Этап 4).
 *
 * Экран списка чатов и экран переписки сначала показывают данные из этой базы
 * (мгновенно, без спиннера), а параллельно подтягивают свежие данные с сервера
 * и обновляют кэш. `fallbackToDestructiveMigration(dropAllTables = true)` — при
 * повышении версии схемы старая БД пересобирается заново (кэш не является
 * источником истины, поэтому потеря данных при миграции допустима).
 */
@Database(
    entities = [CachedChatEntity::class, CachedMessageEntity::class],
    version = 1,
    exportSchema = false
)
abstract class MartfonDatabase : RoomDatabase() {

    abstract fun cachedChatDao(): CachedChatDao
    abstract fun cachedMessageDao(): CachedMessageDao

    companion object {
        private const val DB_NAME = "martfon.db"

        @Volatile
        private var instance: MartfonDatabase? = null

        /** Process-wide одиночка базы (создаётся лениво при первом обращении). */
        fun get(context: Context): MartfonDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    MartfonDatabase::class.java,
                    DB_NAME
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
    }
}
