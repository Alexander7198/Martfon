package com.example.martfon.data.local

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONArray
import org.json.JSONObject

/**
 * Один сохранённый на устройстве аккаунт (Step 5.3, мультиаккаунт).
 *
 * [uid] — `firebase_uid` пользователя (уникальный ключ аккаунта в списке),
 * [jwtToken] — выданный сервером токен сессии, [identifier] — телефон/Email,
 * которым пользователь входил (подпись в переключателе аккаунтов).
 */
data class SavedAccount(
    val uid: String,
    val jwtToken: String,
    val displayName: String?,
    val avatarUrl: String?,
    val identifier: String?
)

/**
 * Защищённое хранилище сессий (Step 5.2 / 5.3).
 *
 * Хранит выданный сервером **JWT-токен** и сопутствующие данные пользователя
 * (`firebase_uid`, отображаемое имя, аватар) в `EncryptedSharedPreferences` на
 * базе `MasterKey` (ключ шифрования создаётся и хранится в **Android Keystore**,
 * значения шифруются AES-256: ключи — SIV, значения — GCM). Обычный
 * DataStore/SharedPreferences токен больше не хранит.
 *
 * С Step 5.3 поддерживается **мультиаккаунт**: на устройстве лежит список
 * сохранённых аккаунтов ([SavedAccount], до [MAX_ACCOUNTS]) и `active_uid`
 * активного аккаунта. Геттеры [token]/[uid]/[displayName]/[avatarUrl] возвращают
 * данные активного аккаунта, а переключение ([switchAccount]) мгновенное.
 *
 * Токен читается синхронно при старте приложения (`MainActivity`): если его нет
 * или сервер вернул `401` (сессия отозвана/заблокирована) — невалидный аккаунт
 * удаляется ([removeAccount]): при наличии других аккаунтов происходит переход
 * на следующий, иначе состояние очищается и открывается экран входа.
 */
class TokenStorage private constructor(private val prefs: SharedPreferences) {

    companion object {
        /** Имя защищённого файла настроек. */
        private const val FILE_NAME = "martfon_secure_session"
        /** Имя «обычного» файла-фолбэка, если Keystore недоступен. */
        private const val FALLBACK_FILE_NAME = "martfon_secure_session_fallback"

        private const val KEY_TOKEN = "jwt_token"
        private const val KEY_UID = "uid"
        private const val KEY_DISPLAY_NAME = "display_name"
        private const val KEY_AVATAR_URL = "avatar_url"
        /** JSON-массив сохранённых аккаунтов (Step 5.3). */
        private const val KEY_ACCOUNTS = "saved_accounts"
        /** `firebase_uid` активного аккаунта (Step 5.3). */
        private const val KEY_ACTIVE_UID = "active_uid"

        /** Максимум одновременно сохранённых аккаунтов на устройстве. */
        const val MAX_ACCOUNTS = 5

        @Volatile
        private var instance: TokenStorage? = null

        /** Единственный экземпляр на процесс (создание Keystore-ключа недёшево). */
        fun get(context: Context): TokenStorage =
            instance ?: synchronized(this) {
                instance ?: create(context.applicationContext).also { instance = it }
            }

        private fun create(appContext: Context): TokenStorage {
            return try {
                val masterKey = MasterKey.Builder(appContext)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                val prefs = EncryptedSharedPreferences.create(
                    appContext,
                    FILE_NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
                TokenStorage(prefs)
            } catch (e: Exception) {
                // Keystore/файл повреждён (например, после смены блокировки экрана
                // или переустановки) — не роняем приложение: сессия «сбрасывается»,
                // пользователь войдёт заново. Токен всё равно не остаётся валидным.
                Log.e("TokenStorage", "EncryptedSharedPreferences недоступны, фолбэк", e)
                val fallback = appContext.getSharedPreferences(
                    FALLBACK_FILE_NAME, Context.MODE_PRIVATE
                )
                TokenStorage(fallback)
            }
        }
    }

    // ================= Аккаунты =================

    /** Все сохранённые на устройстве аккаунты (до [MAX_ACCOUNTS]). */
    fun getSavedAccounts(): List<SavedAccount> = readAccounts()

    /** Есть ли сохранённые аккаунты. */
    val hasAccounts: Boolean get() = readAccounts().isNotEmpty()

    /**
     * Uid активного аккаунта (`null`, если аккаунтов нет). Если сохранённый
     * `active_uid` отсутствует в списке — активным считается первый аккаунт.
     */
    val activeUid: String?
        get() {
            val list = readAccounts()
            if (list.isEmpty()) return null
            val stored = prefs.getString(KEY_ACTIVE_UID, null)?.takeIf { it.isNotBlank() }
            return if (stored != null && list.any { it.uid == stored }) stored else list.first().uid
        }

    /** Данные активного аккаунта (или `null`, если аккаунтов нет). */
    val activeAccount: SavedAccount?
        get() {
            val list = readAccounts()
            if (list.isEmpty()) return null
            val uid = activeUid
            return list.firstOrNull { it.uid == uid } ?: list.first()
        }

    /** Сохранённый JWT-токен активного аккаунта (или `null`). */
    val token: String? get() = activeAccount?.jwtToken?.takeIf { it.isNotBlank() }

    /** `firebase_uid` активного пользователя (для кэша и определения «своих» сообщений). */
    val uid: String? get() = activeAccount?.uid?.takeIf { it.isNotBlank() }

    /** Отображаемое имя активного пользователя. */
    val displayName: String? get() = activeAccount?.displayName

    /** Ссылка на личный аватар активного пользователя. */
    val avatarUrl: String? get() = activeAccount?.avatarUrl

    /**
     * Добавляет новый аккаунт или обновляет существующий (по `uid`) и делает его
     * активным. Если аккаунтов уже [MAX_ACCOUNTS] — вытесняется самый старый.
     */
    fun saveAccount(account: SavedAccount) {
        val list = readAccounts().toMutableList()
        val idx = list.indexOfFirst { it.uid == account.uid }
        if (idx >= 0) {
            list[idx] = account
        } else {
            while (list.size >= MAX_ACCOUNTS) {
                val victim = list.firstOrNull { it.uid != account.uid } ?: break
                list.remove(victim)
            }
            list.add(account)
        }
        writeAccounts(list)
        prefs.edit().putString(KEY_ACTIVE_UID, account.uid).apply()
        syncLegacy(account)
    }

    /**
     * Сохраняет токен и данные профиля как аккаунт (совместимость со старым
     * API без `identifier`). Также делает аккаунт активным.
     */
    fun save(token: String, uid: String?, displayName: String?, avatarUrl: String?) {
        val safeUid = uid?.trim()?.takeIf { it.isNotBlank() } ?: token.trim()
        val existing = getSavedAccounts().firstOrNull { it.uid == safeUid }
        saveAccount(
            SavedAccount(
                uid = safeUid,
                jwtToken = token,
                displayName = displayName,
                avatarUrl = avatarUrl,
                identifier = existing?.identifier
            )
        )
    }

    /** Делает выбранный аккаунт активным. Возвращает `true`, если аккаунт найден. */
    fun switchAccount(uid: String): Boolean {
        val list = readAccounts()
        val account = list.firstOrNull { it.uid == uid } ?: return false
        prefs.edit().putString(KEY_ACTIVE_UID, uid).apply()
        syncLegacy(account)
        return true
    }

    /**
     * Обновляет имя и аватар активного аккаунта — и в «текущих» полях, и внутри
     * списка [SavedAccount].
     */
    fun updateProfile(displayName: String?, avatarUrl: String?) {
        val uid = activeUid ?: return
        val list = readAccounts().toMutableList()
        val idx = list.indexOfFirst { it.uid == uid }
        if (idx < 0) return
        list[idx] = list[idx].copy(displayName = displayName, avatarUrl = avatarUrl)
        writeAccounts(list)
        syncLegacy(list[idx])
    }

    /**
     * Удаляет аккаунт (кнопка «Выйти»). Если остались другие аккаунты — активным
     * становится следующий (первый из списка), иначе состояние полностью
     * очищается. Возвращает новый активный аккаунт или `null`, если аккаунтов не
     * осталось.
     */
    fun removeAccount(uid: String): SavedAccount? {
        val list = readAccounts().toMutableList()
        val removedAny = list.removeAll { it.uid == uid }
        if (!removedAny) return activeAccount
        if (list.isEmpty()) {
            clear()
            return null
        }
        writeAccounts(list)
        val stored = prefs.getString(KEY_ACTIVE_UID, null)
        val nextUid =
            if (stored != null && list.any { it.uid == stored }) stored else list.first().uid
        prefs.edit().putString(KEY_ACTIVE_UID, nextUid).apply()
        val next = list.firstOrNull { it.uid == nextUid } ?: list.first()
        syncLegacy(next)
        return next
    }

    /** Полностью очищает сессию и список аккаунтов (выход / ответ 401). */
    fun clear() {
        prefs.edit().clear().apply()
    }

    // ================= Внутреннее (JSON-сериализация списка) =================

    /**
     * Читает список аккаунтов. Если списка нет, но есть одиночная сессия
     * (Step 5.2) — она «мигрируется» в список из одного аккаунта, чтобы прежний
     * вход не терялся после обновления приложения.
     */
    private fun readAccounts(): List<SavedAccount> {
        val list = mutableListOf<SavedAccount>()
        val raw = prefs.getString(KEY_ACCOUNTS, null)
        if (!raw.isNullOrBlank()) {
            try {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val uid = o.optString("uid", "").trim()
                    val token = o.optString("token", "")
                    if (uid.isBlank() && token.isBlank()) continue
                    list.add(
                        SavedAccount(
                            uid = uid.ifBlank { token },
                            jwtToken = token,
                            displayName = o.stringOrNull("display_name"),
                            avatarUrl = o.stringOrNull("avatar_url"),
                            identifier = o.stringOrNull("identifier")
                        )
                    )
                }
            } catch (e: Exception) {
                Log.e("TokenStorage", "Не удалось прочитать список аккаунтов", e)
            }
        }
        if (list.isEmpty()) {
            // Миграция одиночной сессии (Step 5.2) в список аккаунтов.
            val legacyToken = prefs.getString(KEY_TOKEN, null)?.takeIf { it.isNotBlank() }
            if (legacyToken != null) {
                list.add(
                    SavedAccount(
                        uid = prefs.getString(KEY_UID, null)?.trim()?.takeIf { it.isNotBlank() }
                            ?: legacyToken,
                        jwtToken = legacyToken,
                        displayName = prefs.getString(KEY_DISPLAY_NAME, null),
                        avatarUrl = prefs.getString(KEY_AVATAR_URL, null),
                        identifier = null
                    )
                )
            }
        }
        return list
    }

    private fun writeAccounts(list: List<SavedAccount>) {
        val arr = JSONArray()
        for (a in list) {
            arr.put(
                JSONObject().apply {
                    put("uid", a.uid)
                    put("token", a.jwtToken)
                    putNullable("display_name", a.displayName)
                    putNullable("avatar_url", a.avatarUrl)
                    putNullable("identifier", a.identifier)
                }
            )
        }
        prefs.edit().putString(KEY_ACCOUNTS, arr.toString()).apply()
    }

    /** Держит «legacy»-ключи активного аккаунта синхронными с активным списком. */
    private fun syncLegacy(account: SavedAccount?) {
        val editor = prefs.edit()
        if (account == null) {
            editor.remove(KEY_TOKEN)
                .remove(KEY_UID)
                .remove(KEY_DISPLAY_NAME)
                .remove(KEY_AVATAR_URL)
        } else {
            editor.putString(KEY_TOKEN, account.jwtToken)
                .putString(KEY_UID, account.uid)
                .putString(KEY_DISPLAY_NAME, account.displayName)
                .putString(KEY_AVATAR_URL, account.avatarUrl)
        }
        editor.apply()
    }
}

/** Читает строку из JSON, трактуя пустую строку как `null`. */
private fun JSONObject.stringOrNull(key: String): String? {
    if (isNull(key)) return null
    return optString(key, "").takeIf { it.isNotBlank() }
}

/** Кладёт строку в JSON, сохраняя `null` как `JSONObject.NULL`. */
private fun JSONObject.putNullable(key: String, value: String?) {
    put(key, value ?: JSONObject.NULL)
}
