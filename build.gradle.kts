// =====================================================================
// Root build file — wnr-core 2.0.0
//
// Toolchain: Kotlin 2.1.x (JVM), Java 17.
// Versi dependency diatur di gradle/libs.versions.toml.
// =====================================================================

plugins {
    alias(libs.plugins.kotlin.jvm) apply false
}

allprojects {
    group = "com.wnr"
    version = "2.0.0"

    repositories {
        mavenCentral()
        google()
    }
}

tasks.register("clean", Delete::class) {
    delete(rootProject.layout.buildDirectory)
}
