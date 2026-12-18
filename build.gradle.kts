// =====================================================================
// Root build file — wnr-core
// Catatan audit: file ini SEBELUMNYA TIDAK ADA (dihapus di commit terakhir),
// sehingga project tidak bisa di-build sama sekali.
// =====================================================================

plugins {
    kotlin("jvm") version "1.9.24" apply false
}

allprojects {
    group = "com.wnr"
    version = "1.1.0"

    repositories {
        mavenCentral()
        google()
    }
}

tasks.register("clean", Delete::class) {
    delete(rootProject.layout.buildDirectory)
}
