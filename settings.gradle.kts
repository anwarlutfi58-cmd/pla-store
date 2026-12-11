pluginManagement {
    repositories {
        google()
        // Cermin resmi Maven Central dari Google ditaruh sebelum
        // mavenCentral(): repo.maven.apache.org kadang membalas
        // 429 Too Many Requests dan menggagalkan build (12 Des 2026).
        maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2") }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2") }
        mavenCentral()
    }
}
rootProject.name = "PLA Store"
include(":app")
