plugins {
    alias(libs.plugins.kotlin.jvm)
    `java-library`
    `maven-publish`
}

description = "WNR Core Tools — generator model JSON, OpenAPI/Markdown, CLI"

java {
    toolchain { languageVersion.set(JavaLanguageVersion.of(17)) }
    withSourcesJar()
}

// Target bytecode: default 17, turunkan ke 11 untuk Android lama via -PwnrTargetJvm=11
val wnrTargetJvm: Int = (findProperty("wnrTargetJvm") as String?)?.toIntOrNull() ?: 17

kotlin {
    compilerOptions {
        jvmTarget.set(
            when (wnrTargetJvm) {
                11 -> org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11
                21 -> org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21
                else -> org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
            }
        )
    }
}

dependencies {
    api(project(":wnr-core"))
    implementation(libs.kotlin.reflect)

    testImplementation(libs.bundles.testing)
}

tasks.withType<Test>().configureEach {
    useJUnit()
    testLogging { events("passed", "skipped", "failed") }
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            from(components["java"])
            pom {
                name.set("wnr-tools")
                description.set("Generator model, OpenAPI, dan dokumentasi untuk wnr-core")
                url.set("https://github.com/wnr-code/wnr-core")
                licenses {
                    license {
                        name.set("MIT")
                        url.set("https://opensource.org/licenses/MIT")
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
