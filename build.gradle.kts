// Top-level build file
// Versi plugin sama persis dengan PLA Installer yang sudah terbukti
// hijau: AGP 8.5.2 + Kotlin 1.9.24. Plugin Compose compiler TIDAK
// dideklarasikan di sini (baru ada sejak Kotlin 2.0); versi compiler
// Compose dipatok lewat composeOptions.kotlinCompilerExtensionVersion
// di app/build.gradle.kts.
plugins {
    id("com.android.application") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "1.9.24" apply false
}
