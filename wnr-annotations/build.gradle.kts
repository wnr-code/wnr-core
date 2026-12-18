plugins {
    alias(libs.plugins.kotlin.jvm)
    `java-library`
    `maven-publish`
}

description = "WNR Core — anotasi HTTP (@GET, @POST, @Query, @Part, …) tanpa dependensi runtime"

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

publishing {
    publications {
        create<MavenPublication>("maven") {
            from(components["java"])
            pom {
                name.set("wnr-annotations")
                description.set("Anotasi HTTP wnr-core (ringan, tanpa dependensi)")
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
