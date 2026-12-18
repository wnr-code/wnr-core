plugins {
    alias(libs.plugins.kotlin.jvm)
    `java-library`
    `maven-publish`
}

description = "WNR Core — HTTP client, JSON toolkit, dan generator model/OpenAPI untuk Kotlin & Android"

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
    withSourcesJar()
    withJavadocJar()
}

// Target bytecode: default 17, turunkan ke 11 untuk Android lama via -PwnrTargetJvm=11
val wnrTargetJvm: Int = (findProperty("wnrTargetJvm") as String?)?.toIntOrNull() ?: 17

kotlin {
    compilerOptions {
        jvmTarget.set(
            when (wnrTargetJvm) {
                11 -> org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11
                17 -> org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
                21 -> org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21
                else -> org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
            }
        )
    }
}

dependencies {
    // ==== Modul internal SDK ====
    api(project(":wnr-annotations"))

    // ==== API publik (muncul di signature library) ====
    api(libs.okhttp)
    api(libs.gson)
    api(libs.kotlinx.coroutines.core)
    api(libs.kotlinx.serialization.json)

    // ==== Implementasi internal ====
    implementation(libs.kotlin.reflect)

    // ==== Testing ====
    testImplementation(libs.bundles.testing)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.kotlinx.coroutines.test)
}

// Javadoc tidak wajib sukses penuh pada modul Kotlin-only (jangan gagalkan build).
tasks.withType<Javadoc>().configureEach {
    isFailOnError = false
}

tasks.withType<Test>().configureEach {
    useJUnit()
    testLogging {
        events("passed", "skipped", "failed")
        showStandardStreams = true
    }
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            from(components["java"])
            pom {
                name.set("wnr-core")
                description.set("HTTP core, JSON toolkit, model & OpenAPI generator untuk Kotlin/Android")
                url.set("https://github.com/wnr-code/wnr-core")
                licenses {
                    license {
                        name.set("MIT")
                        url.set("https://opensource.org/licenses/MIT")
                    }
                }
                developers {
                    developer {
                        id.set("wnr-code")
                        url.set("https://github.com/wnr-code")
                    }
                }
                scm {
                    url.set("https://github.com/wnr-code/wnr-core")
                    connection.set("scm:git:https://github.com/wnr-code/wnr-core.git")
                }
            }
        }
    }
}
