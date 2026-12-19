plugins {
    alias(libs.plugins.kotlin.jvm)
    `java-library`
    `maven-publish`
}

description = "WNR Core — HTTP client, JSON toolkit, dan generator model/OpenAPI untuk Kotlin & Android"

// ===== Target bytecode: SATU sumber kebenaran (gradle.properties → wnr.jvmTarget) =====
// Toolchain tidak dipaku: build tetap jalan di JDK 17–27 apa pun (JDK 27 baru bisa
// menjalankan Gradle sejak 9.8). Hasil kompilasi tetap bytecode wnr.jvmTarget.
val wnrJvmTarget: Int = (findProperty("wnr.jvmTarget")
    ?: findProperty("wnrTargetJvm")   // nama lama, tetap didukung
    ?: "17").toString().toInt()

val wnrToolchainJvm: Int? = (findProperty("wnr.toolchainJvm"))?.toString()?.toIntOrNull()

require(wnrJvmTarget in 8..27) {
    "wnr.jvmTarget=$wnrJvmTarget tidak didukung (pakai 11, 17, 21, atau 25)"
}
require(wnrToolchainJvm == null || wnrToolchainJvm == wnrJvmTarget) {
    "wnr.toolchainJvm ($wnrToolchainJvm) harus sama dengan wnr.jvmTarget ($wnrJvmTarget); " +
        "kalau tidak, Kotlin dan Java mengompilasi ke versi bytecode berbeda."
}

java {
    val tc = wnrToolchainJvm
    if (tc != null) {
        toolchain { languageVersion.set(JavaLanguageVersion.of(tc)) }
    } else {
        // Tanpa toolchain: selaraskan target Java dengan Kotlin supaya tidak memicu
        // error Gradle "Inconsistent JVM-target compatibility".
        sourceCompatibility = JavaVersion.toVersion(wnrJvmTarget)
        targetCompatibility = JavaVersion.toVersion(wnrJvmTarget)
    }
    withSourcesJar()
    // Javadoc jar SENGAJA tidak dibuat: modul ini Kotlin-only sehingga Gradle hanya
    // menghasilkan jar javadoc kosong (~261 B) yang membingungkan konsumen.
    // Dokumentasi: README + docs/ + sources jar. (2.3.3)
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.fromTarget(wnrJvmTarget.toString()))
    }
}

tasks.withType<JavaCompile>().configureEach {
    // --release membatasi API JDK ke versi target (mis. tetap 17 walau javac-nya JDK 27).
    options.release.set(wnrJvmTarget)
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
    repositories {
        // Terbit ke GitHub Packages bila token tersedia (workflow publish.yml).
        // Tanpa token, `publishToMavenLocal` tetap jalan tanpa error.
        val ghToken: String? = System.getenv("GITHUB_TOKEN")
        val ghActor: String = System.getenv("GITHUB_ACTOR") ?: "wnr-code"
        if (!ghToken.isNullOrBlank()) {
            maven {
                name = "GitHubPackages"
                url = uri("https://maven.pkg.github.com/wnr-code/wnr-core")
                credentials {
                    username = ghActor
                    password = ghToken
                }
            }
        }
    }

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
                        name.set("wnr-code")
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
