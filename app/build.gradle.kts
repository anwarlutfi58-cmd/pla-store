plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Nomor versi naik otomatis: workflow GitHub Actions mengisi
// PLA_VERSION_CODE = 10000 + nomor run dan PLA_VERSION_NAME = 1.0.<nomor run>.
// Tanpa env (uji lokal) dipakai nilai dasar yang tetap di atas 1.
val plaVersionCode = System.getenv("PLA_VERSION_CODE")?.toIntOrNull() ?: 10001
val plaVersionName = System.getenv("PLA_VERSION_NAME")?.takeIf { it.isNotBlank() } ?: "1.0.1"

android {
    namespace = "id.pla.store"
    compileSdk = 34

    defaultConfig {
        applicationId = "id.pla.store"
        minSdk = 24
        targetSdk = 34
        versionCode = plaVersionCode
        versionName = plaVersionName
    }

    signingConfigs {
        create("plaRelease") {
            val keystorePath = System.getenv("PLA_KEYSTORE_FILE")
            if (!keystorePath.isNullOrBlank()) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("PLA_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("PLA_KEY_ALIAS")
                keyPassword = System.getenv("PLA_KEY_PASSWORD") ?: System.getenv("PLA_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("plaRelease")
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.work:work-runtime-ktx:2.9.0")

    testImplementation("junit:junit:4.13.2")
}
