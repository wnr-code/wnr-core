// =====================================================================
// Root build file — wnr-core 2.3.3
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
    // Koordinat SATU untuk semua kanal distribusi:
    //   JitPack      → com.github.wnr-code:wnr-core:<versi>
    //   GitHub Pkg   → com.github.wnr-code:wnr-core:<versi>
    //   mavenLocal   → com.github.wnr-code:wnr-core:<versi>
    // Dulu `com.wnr`, sehingga POM yang terbit berbeda dari koordinat di README dan
    // dependency antar modul (wnr-core → wnr-annotations) tidak dapat di-resolve
    // oleh konsumen. Sekarang identik dengan koordinat JitPack yang sudah dipakai.
    group = "com.github.wnr-code"
    version = providers.gradleProperty("wnrVersion").getOrElse("2.3.3")
}

tasks.register("clean", Delete::class) {
    delete(rootProject.layout.buildDirectory)
}
