
# 🧠 WNR Core Library

> Infinity++ Edition – AI-Enhanced Retrofit-Like HTTP Core with Kotlin Supremacy.

WNR Core adalah pustaka backend Android/Kotlin yang dirancang untuk mempercepat pengembangan aplikasi modern dengan fitur AI-Ready, smart annotations, dan eksekusi berbasis refleksi tingkat lanjut.

[![Build](https://img.shields.io/badge/build-passing-brightgreen?style=flat-square)](https://github.com/wnr-code/wnr-core/actions)
[![License](https://img.shields.io/badge/license-MIT-blue.svg?style=flat-square)](LICENSE)
[![Kotlin](https://img.shields.io/badge/kotlin-1.9.21-orange?style=flat-square)](https://kotlinlang.org)
[![JitPack](https://jitpack.io/v/wnr-code/wnr-core.svg)](https://jitpack.io/#wnr-code/wnr-core)
[![Platform](https://img.shields.io/badge/platform-JVM%20%7C%20Android-blue?style=flat-square)](#)
[![AI Engine](https://img.shields.io/badge/AI-wnr--intelli--AEP-purple?style=flat-square)](https://wnr.app)
[![Support](https://img.shields.io/badge/support-Trakteer-red?style=flat-square&logo=buy-me-a-coffee)](https://trakteer.id/anichinapk/tip?open=true)

---

## 🚀 Fitur Unggulan

- ✅ Anotasi HTTP lengkap (@GET, @POST, @Body, dll)
- 🔐 Circuit Breaker & Retry Manager siap pakai
- 🔁 Anti-duplicate request via fingerprint
- ⚡ Auto Model Generator dari JSON → data class Kotlin
- 🧪 JSON validator, parser, roundtrip test
- 📦 Dukungan `Gson` & `kotlinx.serialization`
- 📡 AI Engine: `@AiEnhanced`, SmartScan ready
- 📂 CLI tools: log reader, model CLI, doc generator
- ✨ Full Logging, Upload Tracker, Download Helper
- 🛠️ Terstruktur modular dan mendukung KMP (Android/JVM)

---

## 🧱 Struktur Modul

```
wnr-core/
├── core/             <- Komponen inti: Client, Request, Response, Interceptor, Retry, dsb
├── annotations/      <- Semua anotasi kustom: @GET, @POST, @Query, @AiEnhanced, dll
├── builder/          <- WnrClientBuilder & InvocationHandler berbasis anotasi
├── tools/            <- Model generator, CLI log reader, AI processor, Markdown generator
├── test/             <- Unit test JSON parser & validator
└── sample-app/       <- Contoh integrasi dengan aktivitas Android sederhana
```

---

## 🔧 Instalasi

Tambahkan ke `build.gradle.kts` project kamu:

```kotlin
dependencies {
    implementation("com.wnr:wnr-core:1.0.0")
}
```
Alternatip Github
```kotlin
dependencies {
    implementation("com.github.wnr-code:wnr-core:1.0.0")

}
```
---

## ✨ Highlight Kode

**Contoh Interface API:**
```kotlin
interface UserService {
    @GET("/users")
    suspend fun getUsers(): WnrResponse<List<User>>

    @POST("/login")
    fun login(@Body body: LoginRequest): WnrResponse<TokenResult>
}
```

**Eksekusi Otomatis:**
```kotlin
val api = WnrClientBuilder.create<UserService>("https://api.wnr.app")
val result = runBlocking { api.getUsers() }
```

---

## 🔍 AI & Dokumentasi

- `@AiEnhanced(model = "wnr-intelli-AEP")` → otomatis discan oleh `AiEnhancedProcessor`
- Kompatibel untuk dokumentasi Markdown, Auto Schema Generator, dan Swagger-like CLI
- Tersedia CLI tool: `WnrModelGenCli`, `AutoMarkdownDocGenerator`, `WnrLogReader`

---

## 📤 CLI Tools

Tersedia langsung untuk mode terminal:
- ✅ `ModelGeneratorTools`
- ✅ `AiEnhancedProcessor`
- ✅ `WnrLogReader`
- ✅ `AutoMarkdownDocGenerator`

---

## 📜 Lisensi

Kode ini dirilis bebas pakai untuk pengembangan aplikasi oleh komunitas WNR.

**Dukungan & Donasi:**  
[☕ Trakteer kami](https://trakteer.id/anichinapk/tip?open=true) jika kamu suka proyek ini ❤️

**Website:** [https://wnr.app](https://wnr.app)

---

## ✨ Powered by

```
╔════════════════════════════════════════════════════════════════════╗
║   ⚡ Powered by: wnr-intelli-AEP Engine                            ║
║   🧠 Mode: SmartScan AI Engine Runtime                             ║
║   🛠️  Kotlin 2.x Compatible | https://wnr.app                      ║
╚════════════════════════════════════════════════════════════════════╝
```
