plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.liliplayer.tv"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.liliplayer.tv"
        minSdk = 23
        targetSdk = 35
        versionCode = 14
        versionName = "0.8.4"
    }

    // Debug derlemeler (geliştirme): herkese açık, gizli olmayan debug anahtarı.
    // Release derleme (yayın): GERÇEK anahtar yalnızca ortam değişkenlerinden okunur (GitHub Actions secrets);
    // depoda anahtar veya şifre yoktur. Değişkenler yoksa release APK imzasız çıkar (kurulamaz): yanlışlıkla
    // debug anahtarıyla yayın yapılamaz.
    val releaseKeystore: String? = System.getenv("LILI_KEYSTORE_FILE")
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("LILI_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("LILI_KEY_ALIAS")
                keyPassword = System.getenv("LILI_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.icons)
    implementation(libs.tv.material)
    implementation(libs.core.ktx)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    implementation(libs.retrofit)
    implementation(libs.retrofit.gson)
    implementation(libs.okhttp)
    implementation(libs.coil.compose)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.hls)
    implementation(libs.media3.dash)
    implementation(libs.media3.okhttp)
    implementation(libs.media3.ui)
    implementation(libs.coroutines.android)
    ksp(libs.room.compiler)
    testImplementation(libs.junit)
}
