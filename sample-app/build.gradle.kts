plugins {
    kotlin("jvm")
    application
}

description = "Contoh pemakaian wnr-core (JVM, tanpa Android SDK)"

// ===== Target bytecode: SATU sumber kebenaran (gradle.properties → wnr.jvmTarget) =====
val wnrJvmTarget: Int = (findProperty("wnr.jvmTarget")
    ?: findProperty("wnrTargetJvm")
    ?: "17").toString().toInt()

val wnrToolchainJvm: Int? = (findProperty("wnr.toolchainJvm"))?.toString()?.toIntOrNull()

require(wnrJvmTarget in 8..27) {
    "wnr.jvmTarget=$wnrJvmTarget tidak didukung (pakai 11, 17, 21, atau 25)"
}
require(wnrToolchainJvm == null || wnrToolchainJvm == wnrJvmTarget) {
    "wnr.toolchainJvm ($wnrToolchainJvm) harus sama dengan wnr.jvmTarget ($wnrJvmTarget)."
}

dependencies {
    implementation(project(":wnr-core"))
    implementation(project(":wnr-tools"))
}

application {
    mainClass.set("com.sample.app.SampleApp")
}

java {
    val tc = wnrToolchainJvm
    if (tc != null) {
        toolchain { languageVersion.set(JavaLanguageVersion.of(tc)) }
    } else {
        sourceCompatibility = JavaVersion.toVersion(wnrJvmTarget)
        targetCompatibility = JavaVersion.toVersion(wnrJvmTarget)
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.fromTarget(wnrJvmTarget.toString()))
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(wnrJvmTarget)
}

// ===== Demo API sungguhan (butuh internet) =====
// ./gradlew :sample-app:liveDemo
tasks.register<JavaExec>("liveDemo") {
    group = "application"
    description = "Demo nyata memakai API publik https://v1.quran.cgs.my.id/api"
    classpath = sourceSets["main"].runtimeClasspath
    // `fun main` top-level di QuranLiveDemo.kt menghasilkan kelas QuranLiveDemoKt
    mainClass.set("com.sample.app.QuranLiveDemoKt")
}
