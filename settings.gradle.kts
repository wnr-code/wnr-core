// Modular project: library `:wnr-core` + contoh pemakaian `:sample-app`.
// Versi dependency & plugin: gradle/libs.versions.toml (version catalog).

pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        google()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        mavenCentral()
        google()
    }
}

rootProject.name = "wnr-core"

// SDK modular: anotasi (tanpa dependensi) → core (runtime) → tools (generator)
include(":wnr-annotations")
include(":wnr-core")
include(":wnr-tools")
include(":sample-app")
