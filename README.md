# 🧠 WNR Core 2.0.0

> Toolkit Kotlin serba-bisa untuk aplikasi modern: HTTP client, API beranotasi gaya Retrofit,
> toolkit JSON, generator model **dan** OpenAPI, plus retry / circuit breaker / mock / metrik —
> semuanya dalam satu library tanpa Android SDK.

[![Kotlin](https://img.shields.io/badge/kotlin-2.1.x-orange?style=flat-square)](https://kotlinlang.org)
[![JVM](https://img.shields.io/badge/JVM-17%2B-blue?style=flat-square)](#-kompatibilitas)
[![Android](https://img.shields.io/badge/Android-API%2021%2B%20(desugaring)-green?style=flat-square)](#-kompatibilitas)
[![License](https://img.shields.io/badge/license-MIT-blue.svg?style=flat-square)](LICENSE)
[![Tests](https://img.shields.io/badge/tests-49%20lulus-brightgreen?style=flat-square)](#-verifikasi)

**Repo:** <https://github.com/wnr-code/wnr-core>
**Panduan lengkap (Bahasa Indonesia):** [`docs/PANDUAN.md`](docs/PANDUAN.md)
**Riwayat versi:** [`CHANGELOG.md`](CHANGELOG.md) · **Audit & perbaikan:** [`AUDIT_REPORT.md`](AUDIT_REPORT.md) · **Status fitur:** [`FEATURES.md`](FEATURES.md)

---

## Daftar isi

1. [Apa itu WNR Core?](#-apa-itu-wnr-core)
2. [Bisa dipakai untuk apa saja?](#-bisa-dipakai-untuk-apa-saja)
3. [Pasang](#-pasang)
4. [Mulai cepat](#-mulai-cepat)
5. [Fitur 2.0.0 (baru)](#-fitur-200-baru)
6. [Peta modul & kelas](#-peta-modul--kelas)
7. [Kompatibilitas](#-kompatibilitas)
8. [Migrasi dari 1.x ke 2.0](#-migrasi-dari-1x-ke-20)
9. [Verifikasi](#-verifikasi)
10. [Batasan yang jujur](#-batasan-yang-jujur)

---

## 🎯 Apa itu WNR Core?

WNR Core adalah **library inti (core library) untuk aplikasi Kotlin/Android** yang biasanya
harus Anda rakit sendiri dari 5–8 library berbeda:

| Kebutuhan sehari-hari | Biasanya pakai | Di WNR Core |
|---|---|---|
| Request HTTP + retry + timeout | OkHttp + Retrofit + interceptor manual | `WnrClient` + `RetryManager` |
| Interface API yang rapi | Retrofit | `WnrClientBuilder` (dynamic proxy, cukup interface + anotasi) |
| Parsing JSON ke model | Gson / Moshi / kotlinx.serialization | `JsonParser` **dan** `KotlinxJsonParser` |
| Membuat data class dari JSON | manual / plugin | `AutoModelGenerator`, `ModelGeneratorTools` |
| Validasi response rusak | manual | `JsonValidator` |
| Dokumentasi API | manual / Swagger | `OpenApiGenerator` (JSON + Markdown dari interface) |
| Testing tanpa backend | MockWebServer | `MockEngine` bawaan |
| Menjaga server dari spam request | library tambahan | `TokenBucket` + `RateLimitInterceptor` |
| Observability | Micrometer/OpenTelemetry | `WnrMetrics` (ringan, tanpa dependensi) |

Intinya: **satu dependensi, banyak kemampuan**, dengan gaya pemakaian Kotlin yang idiomatis
(`suspend`, `Flow`, `sealed class`, DSL builder).

---

## 💡 Bisa dipakai untuk apa saja?

Penjelasan rinci ada di [`docs/PANDUAN.md`](docs/PANDUAN.md). Ringkasnya:

1. **Aplikasi Android** — lapisan network bersih (MVVM/MVI), state UI lewat `WnrResponse`,
   load-more lewat `Pager`, gambar/file lewat `Downloader` (resume + SHA-256).
2. **Backend Kotlin (Ktor/Spring)** — HTTP client untuk memanggil API pihak ketiga dengan
   retry, circuit breaker, rate limit, dan metrik.
3. **CLI & tooling developer** — generator model dari contoh JSON, generator OpenAPI,
   pembaca log, semua bisa dijalankan dari command line.
4. **SDK / library publik** — bungkus REST API menjadi SDK Kotlin yang enak dipakai
   (interface + anotasi + tipe hasil yang aman).
5. **Data pipeline / ETL kecil** — ambil halaman demi halaman (`Pager`), ekstrak field
   tanpa model (`JsonQuery`), validasi (`JsonValidator`), tulis ke file.
6. **Testing & demo** — `MockEngine` membuat aplikasi bisa jalan tanpa backend; UI bisa
   di-screenshot dengan data palsu yang deterministik.
7. **Dokumentasi otomatis** — `OpenApiGenerator` mengubah kode menjadi spesifikasi
   OpenAPI 3.0.3 + tabel Markdown untuk README.

---

## 📦 Pasang

### JitPack (paling cepat)

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        mavenCentral()
        maven("https://jitpack.io")
    }
}

// build.gradle.kts
dependencies {
    implementation("com.github.wnr-code:wnr-core:2.0.0")
}
```

### Build dari source

```bash
git clone https://github.com/wnr-code/wnr-core.git
cd wnr-core
./gradlew :wnr-core:build        # (butuh Gradle 8.x + JDK 17)
./gradlew :sample-app:run        # demo lengkap tanpa jaringan
```

> **Catatan:** repo ini belum menyertakan Gradle Wrapper (`gradlew`). Pakai Gradle 8.5+ yang
> sudah terpasang, atau jalankan `gradle wrapper` sekali di mesin Anda. Semua source sudah
> diverifikasi bisa dikompilasi tanpa Gradle (lihat [Verifikasi](#-verifikasi)).

---

## 🚀 Mulai cepat

### 1) Request biasa

```kotlin
val client = WnrClient.Builder()
    .baseUrl("https://api.example.com")
    .enableLogging(true)
    .build()

val res: WnrResponse<String> = client.get("/users", mapOf("page" to "1"))

when (res) {
    is WnrResponse.Success -> println(res.data)
    is WnrResponse.Error   -> println("Gagal ${res.code}: ${res.message}")
    WnrResponse.Loading    -> println("loading…")
}
```

### 2) Interface beranotasi (gaya Retrofit)

```kotlin
interface UserApi {
    @GET("/users/{id}")
    suspend fun getUser(@Path("id") id: Long): WnrResponse<User>

    @GET("/users")
    suspend fun list(@Query("page") page: Int, @QueryMap extra: Map<String, String>): WnrResponse<List<User>>

    @POST("/users")
    suspend fun create(@Body user: User): WnrResponse<User>

    @Multipart
    @POST("/avatar")
    suspend fun upload(@Part("file") file: File): WnrResponse<String>
}

val api = WnrClientBuilder.build<UserApi>("https://api.example.com")
val user = api.getUser(7)       // suspend, sudah diparse otomatis
```

### 3) JSON ➜ model & dokumentasi

```kotlin
val files = ModelGeneratorTools.generate(sampleJson, ModelGeneratorTools.Options(rootName = "User"))
files.forEach { (nama, isi) -> println("// $nama\n$isi") }

val openApiJson = OpenApiGenerator.generate(listOf(UserApi::class.java))
```

### 4) Testing tanpa backend

```kotlin
WnrCoreConfig.enableMocking = true
MockEngine.json("/users/1", """{"id":1,"name":"Ani"}""")

val user = api.getUser(1)   // tidak menyentuh jaringan
```

---

## ✨ Fitur 2.0.0 (baru)

| Fitur | Kelas | Kegunaan |
|---|---|---|
| Upload multipart | `@Multipart`, `@Part` | kirim file/byte/JSON sebagai form-data |
| Parameter massal | `@QueryMap`, `@FieldMap`, `@HeaderMap`, `@Url` | query/header dinamis tanpa banyak parameter |
| Ambil JSON tanpa model | `JsonQuery` | `JsonQuery.int(json, "data.items[0].id")` |
| Paginasi otomatis | `Pager`, `Page` | `pages()` (Flow) dan `all()` |
| Gabung request identik | `RequestCoalescer`, `WnrClient.getCoalesced()` | 10 pemanggil bersamaan → 1 request |
| Batas laju request | `TokenBucket`, `RateLimitInterceptor`, `Builder.rateLimit()` | lindungi server & kuota API |
| Mesin mock | `MockEngine`, `@Mockable` | demo, screenshot test, QA manual |
| Metrik runtime | `WnrMetrics` | total/sukses/gagal/retry, avg & p95, per-endpoint |
| Download serius | `Downloader` | resume (HTTP Range), SHA-256, progress |
| HTTP cache | `Builder.cache(dir, maxBytes)` | respons GET tersimpan di disk |
| Helper respons | `map`, `flatMap`, `recover`, `zip`, `getOrElse`, `toResult` | komposisi hasil tanpa `when` berulang |
| Generator OpenAPI | `OpenApiGenerator` | OpenAPI 3.0.3 (JSON) + Markdown dari interface |
| Model generator lebih pintar | `JsonSampleMerger` | array dengan bentuk berbeda → satu class union, field hilang jadi nullable |
| Build modern | version catalog, Kotlin 2.1, JVM 17 | mudah di-update, tidak ada versi tersebar |

---

## 🗺 Peta modul & kelas

```
com.wnr.core
├── WnrClient                HTTP client + cache + mock + metrik + coalescing
├── WnrRequest / WnrResponse / WnrResponseExt / WnrResponseFunctionalExt
├── RetryManager             backoff eksponensial + jitter
├── CircuitBreaker           putus sirkuit saat server terus gagal
├── TokenBucket / RateLimitInterceptor
├── RequestCoalescer         gabung request identik
├── Pager / Page             paginasi
├── JsonQuery                akses JSON via path
├── MockEngine               response palsu
├── WnrMetrics               metrik runtime
├── Downloader               download resume + checksum
├── JsonParser / KotlinxJsonParser / JsonValidator / JsonSchemaExporter
├── Logger / WnrCoreConfig / WnrBanner
└── interceptor (auth token, anti-duplicate, fingerprint, progress)

com.wnr.builder
├── WnrClientBuilder         bangun implementasi interface dari anotasi
├── WnrInvocationHandler     mesin proxy (suspend / blocking / Flow)
└── WnrServiceGenerator

com.wnr.annotations          @GET @POST @PUT @DELETE @PATCH @Query @QueryMap @Path
                             @Header @HeaderMap @Body @Field @FieldMap @Multipart @Part
                             @Url @FormUrlEncoded @Headers @RetryPolicy @Mockable @Idempotent

com.wnr.tools                ModelGeneratorTools, AutoModelGenerator, RecursiveModelGenerator,
                             OpenApiGenerator, AutoMarkdownDocGenerator, WnrModelGenCli, WnrLogReader
```

---

## 🧩 Kompatibilitas

| Komponen | Versi |
|---|---|
| Kotlin | 2.1.x (dikompilasi & diuji dengan 2.5.0 juga) |
| JVM target | 17 (bisa diturunkan: `-PwnrTargetJvm=11`) |
| Java toolchain | 17+ |
| OkHttp | 4.12.0 (API stabil; 5.x bisa dipakai dengan mengganti versi di `gradle/libs.versions.toml`) |
| Gson | 2.11.0 |
| kotlinx-coroutines | 1.9.0 |
| kotlinx-serialization | 1.7.3 (opsional, hanya bila memakai `KotlinxJsonParser`) |
| Android | API 21+ dengan core library desugaring (Java 8+ API) |
| Gradle | 8.5+ (version catalog) |

Versi dependency **hanya** didefinisikan di [`gradle/libs.versions.toml`](gradle/libs.versions.toml).

---

## 🔁 Migrasi dari 1.x ke 2.0

| 1.x | 2.0 | Keterangan |
|---|---|---|
| `res.getThrowable()` | `res.throwableOrNull()` | menghindari bentrok dengan getter `throwable` |
| `WnrResponse.map {}` (extension) | `res.map {}` (member) | tetap kompatibel, perilaku sama |
| `enableMocking` (belum berfungsi) | `enableMocking` + `MockEngine` | sekarang benar-benar bekerja |
| `jvmTarget = 11` | `jvmTarget = 17` | turunkan dengan `-PwnrTargetJvm=11` |
| `@Part` tanpa mesin multipart | `@Multipart` + `@Part` | lihat `PANDUAN.md` |
| Versi tersebar di build file | `gradle/libs.versions.toml` | ubah satu tempat |
| — | `WnrCoreConfig.VERSION` | versi bisa dibaca saat runtime |

Breaking change yang perlu dicek: `WnrResponse.recover()` sekarang mengembalikan `WnrResponse<T>`
(bukan `T`), dan `WnrResponse.Loading` tetap `object` (bukan `data class`).

---

## ✅ Verifikasi

Bukti yang bisa Anda ulang sendiri (lihat `AUDIT_REPORT.md` untuk detail):

- **Kompilasi:** seluruh source (library + test + sample) → **0 error**, 257 class.
- **Unit test:** **49 lulus, 0 gagal** (6 kelas test, termasuk 14 test fitur 2.0.0).
- **Sample app:** berjalan end-to-end tanpa jaringan (banner, generator model, validator,
  JsonQuery, Pager, MockEngine, OpenAPI, metrik).
- **Generator:** JSON → `data class` → dikompilasi ulang dengan `kotlinc` → berhasil.

---

## ⚠️ Batasan yang jujur

Supaya tidak ada ekspektasi berlebih:

1. **Bukan Retrofit pengganti penuh.** Belum ada `@Streaming` untuk respons besar, belum ada
   `CallAdapter`/`ConverterFactory` yang bisa di-plug, belum ada dukungan KMP (multiplatform).
2. **MockEngine bekerja pada level client**, bukan pada level engine OkHttp. Cocok untuk
   demo & test manual; untuk test otomatis presisi tinggi gunakan MockWebServer.
3. **`WnrClientTest` (8 test integrasi MockWebServer)** sudah ditulis dan ikut dikompilasi,
   tetapi belum pernah dijalankan di lingkungan ini karena MockWebServer butuh runtime nyata.
4. **Gradle Wrapper belum ada** di repo; lihat catatan di bagian Pasang.
5. **Belum ada JaCoCo/coverage report** dan belum dipublikasikan ke Maven Central
   (distribusi saat ini lewat JitPack).
6. **Dokumentasi KDoc** belum 100% lengkap di semua kelas lama (kelas baru 2.0.0 ber-KDoc).

---

## 📄 Lisensi

MIT — lihat [`LICENSE`](LICENSE). Dibuat oleh [wnr-code](https://github.com/wnr-code).
