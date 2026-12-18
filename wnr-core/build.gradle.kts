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

kotlin {
    compilerOptions {
        // Bisa diturunkan ke JVM_11 lewat -PwnrTargetJvm=11 untuk Android lama.
        val target = (findProperty("wnrTargetJvm") as String?)?.toInt() ?: 17
        jvmTarget.set(
            when (target) {
                11 -> org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11
                17 -> org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
                21 -> org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21
                else -> org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
            }
        )
        freeCompilerArgs.add("-Xjvm-default=all")
    }
}

dependencies {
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
