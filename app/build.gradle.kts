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
    // Antarmuka Compose Material 3 dengan sistem desain PLA bersama
    // (id.pla.design.PlaDesign), sama persis dengan PLA Installer.
    buildFeatures {
        compose = true
    }
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    // Uji semantik Standar Akses PLA berjalan di JVM (Robolectric)
    // di CI, tanpa emulator: pohon semantik yang sama yang dibaca
    // pembaca layar diperiksa sebelum rilis.
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
    lint {
        abortOnError = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.00")
    implementation(composeBom)
    testImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.work:work-runtime-ktx:2.9.0")

    debugImplementation("androidx.compose.ui:ui-test-manifest")

    testImplementation("junit:junit:4.13.2")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("org.robolectric:robolectric:4.13")
}
