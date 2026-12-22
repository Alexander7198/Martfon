import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    // KSP — кодогенерация Room (@Entity/@Dao/@Database). Версия KSP совпадает с
    // версией Kotlin (2.3.10). kapt убран: в связке с Room он падал на метаданных
    // Kotlin 2.3 ([MissingType]) — KSP эту проблему не имеет.
    alias(libs.plugins.ksp)
    id("com.google.gms.google-services")
}

configurations {
    implementation {
        exclude(group = "org.jetbrains", module = "annotations")
    }
}

android {
    namespace = "com.example.martfon"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.example.martfon"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            // Локальная разработка: адрес компьютера в локальной сети
            // (телефон подключается к бэкенду по http://192.168.43.174:8080).
            buildConfigField("String", "API_BASE_URL", "\"http://192.168.43.174:8080\"")
        }
        release {
            isMinifyEnabled = true      // R8: обфускация + удаление неиспользуемого кода
            isShrinkResources = true    // удаление неиспользуемых ресурсов
            // Прод-адрес по умолчанию — https://api.martfon.ru. Переопределяется
            // без правки кода через параметр сборки:
            //   .\gradlew.bat assembleRelease -PAPI_BASE_URL=https://staging.martfon.ru
            val apiBaseUrl = (project.findProperty("API_BASE_URL") as String?)
                ?: "https://api.martfon.ru"
            buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
    }

    buildFeatures {
        compose = true
        // BuildConfig нужен для генерации поля API_BASE_URL (адрес бэкенда,
        // свой для debug/release — см. buildTypes ниже и ApiConfig.kt).
        buildConfig = true
    }
}

dependencies {
    // Основные зависимости Android
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.0")
    implementation("androidx.activity:activity-compose:1.8.0")

    // Jetpack Compose - обновленная версия BOM
    implementation(platform("androidx.compose:compose-bom:2024.02.00"))  // ← ОБНОВЛЕНО
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")  // ← БЕЗ ВЕРСИИ (берется из BOM)
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.0")
    implementation("androidx.navigation:navigation-compose:2.7.7")

    // Для отладки
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    // База данных Room (локальный офлайн-кэш чатов и сообщений, Этап 4).
    // Компилятор аннотаций Room генерируется через KSP (см. plugins выше).
    // Версия 2.8.5 — совместима с Kotlin 2.3.10.
    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")

    // Сеть
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")

    // Kotlin Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.0")

    // Coil для изображений
    implementation("io.coil-kt:coil-compose:2.5.0")

    // Firebase
    implementation(platform("com.google.firebase:firebase-bom:33.12.0"))
    implementation("com.google.firebase:firebase-auth-ktx")
    implementation("com.google.android.gms:play-services-auth:20.7.0")

    // AndroidX
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    implementation("androidx.constraintlayout:constraintlayout:2.2.1")
    implementation("com.google.android.material:material:1.12.0")

    // DataStore (общие настройки пользователя)
    implementation("androidx.datastore:datastore-preferences:1.0.0")

    // Защищённое хранилище JWT-токена (EncryptedSharedPreferences на базе
    // Android Keystore — Step 5.2). 1.1.0-alpha06 даёт API MasterKey.
    implementation("androidx.security:security-crypto:1.1.0-alpha06")

    // CameraX — запись видеосообщений-кружочков (PreviewView + VideoCapture/Recorder).
    implementation("androidx.camera:camera-core:1.4.2")
    implementation("androidx.camera:camera-camera2:1.4.2")
    implementation("androidx.camera:camera-lifecycle:1.4.2")
    implementation("androidx.camera:camera-view:1.4.2")
    // LocalLifecycleOwner для привязки CameraX к жизненному циклу Compose-экрана.
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.0")

    // Тесты: JVM-юнит-тесты (app/src/test) и инструментальные (app/src/androidTest)
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
}