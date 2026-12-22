# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html
#
# ============================================================================
# R8 (release: isMinifyEnabled = true, isShrinkResources = true)
# ============================================================================
# Gson/Retrofit обращаются к полям JSON-моделей через рефлексию по именам и
# аннотации @SerializedName, а Room генерирует код, ссылающийся на сущности по
# имени класса. Поэтому соответствующие классы и аннотации нельзя обфусцировать
# или удалять.

# --- Сохранить метаданные, нужные рефлексии (Gson/Retrofit/Kotlin) ---------
-keepattributes Signature
-keepattributes *Annotation*
-keepattributes RuntimeVisibleAnnotations
-keepattributes RuntimeVisibleParameterAnnotations
-keepattributes InnerClasses
-keepattributes EnclosingMethod

# --- DTO сетевого слоя (Gson/Retrofit) ------------------------------------
# ChatDto, ChatDetailDto, UserDto, MessageDto, AuthDtos, Status*, Login* и т.д.
-keep class com.example.martfon.data.network.dto.** { *; }
-keepclassmembers class com.example.martfon.data.network.dto.** { *; }

# Любые поля, помеченные @SerializedName, — не переименовывать.
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# --- Retrofit-интерфейсы (реализуются динамически через рефлексию) ----------
-keep interface com.example.martfon.data.network.api.** { *; }

# --- Room: сущности / DAO / база ------------------------------------------
-keep class com.example.martfon.data.local.** { *; }
-keep @androidx.room.Entity class * { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase { *; }

# --- Kotlin / корутины -----------------------------------------------------
-keepclassmembers class kotlin.Metadata { public <methods>; }
-dontwarn kotlin.**
-dontwarn kotlinx.coroutines.**

# --- OkHttp / Okio / Gson --------------------------------------------------
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
-dontwarn com.google.gson.**

# --- Coil (загрузка изображений) ------------------------------------------
-dontwarn coil.**

# --- androidx.security (EncryptedSharedPreferences) / Tink -----------------
-dontwarn com.google.crypto.tink.**
-dontwarn androidx.security.**

# --- Firebase / Google Play Services (BOM подключён) -----------------------
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**

# --- org.jetbrains.annotations исключён из зависимостей (см. build.gradle) -
-dontwarn org.jetbrains.annotations.**

# --- Сохранить номера строк для читаемых стектрейсов -----------------------
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
