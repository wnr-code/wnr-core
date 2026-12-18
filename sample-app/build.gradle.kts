plugins {
    kotlin("jvm")
    application
}

description = "Contoh pemakaian wnr-core (JVM, tanpa Android SDK)"

dependencies {
    implementation(project(":wnr-core"))
    implementation(project(":wnr-tools"))
}

application {
    mainClass.set("com.sample.app.SampleApp")
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
}
