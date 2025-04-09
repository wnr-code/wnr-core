plugins {
    kotlin("jvm") version "1.9.21"
    kotlin("plugin.serialization") version "1.9.21"
    `maven-publish`
}

group = "com.wnr"
version = "1.0.0"

repositories {
    mavenCentral()
}

dependencies {
    // Kotlin stdlib
    implementation(kotlin("stdlib"))

    // Gson + Kotlinx Serialization
    implementation("com.google.code.gson:gson:2.10.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.0")

    // OkHttp for HTTP client
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Unit Testing
    testImplementation(kotlin("test"))
    testImplementation("junit:junit:4.13.2")
}

tasks.test {
    useJUnit()
}

publishing {
    publications {
        create<MavenPublication>("wnrokeCore") {
            from(components["java"])
            groupId = "com.wnr"
            artifactId = "wnroke-core"
            version = "1.0.0"

            pom {
                name.set("Wnroke Core")
                description.set("Core runtime tools & HTTP client by WNR (AI-ready)")
                url.set("https://wnr.app")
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
            }
        }
    }
}
