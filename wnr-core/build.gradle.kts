plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    `maven-publish`
}

group = "com.wnr"
version = "1.0.0"

repositories {
    mavenCentral()
}

dependencies {
    implementation(kotlin("stdlib"))

    // JSON libraries
    implementation("com.google.code.gson:gson:2.10.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.0")

    // HTTP client
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Unit testing
    testImplementation(kotlin("test"))
    testImplementation("junit:junit:4.13.2")
}

tasks.test {
    useJUnit()
}

publishing {
    publications {
        create<MavenPublication>("wnrCore") {
            from(components["java"])
            groupId = "com.wnr"
            artifactId = "wnr-core"
            version = "1.0.0"

            pom {
                name.set("WNR Core")
                description.set("AI-enhanced HTTP core library with Kotlin")
                url.set("https://github.com/wnr-code/wnr-core")
                licenses {
                    license {
                        name.set("MIT License")
                        url.set("https://opensource.org/licenses/MIT")
                    }
                }
                developers {
                    developer {
                        id.set("aep")
                        name.set("AEP Developer")
                        url.set("https://wnr.app")
                    }
                }
                scm {
                    connection.set("scm:git:https://github.com/wnr-code/wnr-core.git")
                    developerConnection.set("scm:git:ssh://git@github.com:wnr-code/wnr-core.git")
                    url.set("https://github.com/wnr-code/wnr-core")
                }
            }
        }
    }

    repositories {
        mavenLocal()
    }
}
