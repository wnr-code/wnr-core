// =====================================================================
// Root build file — wnr-core 2.3.0
//
// Matriks toolchain yang DIDUKUNG:
//   Gradle 9.9.4 (wrapper) · Kotlin 2.5.0 · JDK 17–27 untuk menjalankan Gradle
//   Bytecode target default 17 (ubah di gradle.properties → wnr.jvmTarget)
//
// Kenapa Gradle 9.9.4: menjalankan Gradle di JDK 27 baru didukung sejak Gradle
// 9.8.0 (tabel kompatibilitas resmi Gradle); wrapper sebelumnya (8.11.1) berhenti
// di JDK 23. Lihat docs/KOMPATIBILITAS-JDK.md.
//
// Repositori diatur terpusat di settings.gradle.kts (dependencyResolutionManagement).
// Versi dependency diatur di gradle/libs.versions.toml.
// =====================================================================

plugins {
    alias(libs.plugins.kotlin.jvm) apply false
}

allprojects {
    group = "com.wnr"
    version = "2.3.0"
}

tasks.register("clean", Delete::class) {
    delete(rootProject.layout.buildDirectory)
}
