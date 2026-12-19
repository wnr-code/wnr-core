# 🧠 WNR Core 2.3.3 — SDK modular Kotlin

> Toolkit produksi untuk aplikasi Kotlin: HTTP client, API beranotasi gaya Retrofit,
> toolkit JSON, generator model & OpenAPI, retry/circuit breaker/rate limit/mock/metrik,
> streaming download — semuanya dalam **4 modul Gradle** yang bisa dibuka langsung di
> Android Studio, IntelliJ IDEA, atau proyek backend Kotlin.

[![Kotlin](https://img.shields.io/badge/kotlin-2.5.0-orange?style=flat-square)](https://kotlinlang.org)
[![Gradle](https://img.shields.io/badge/gradle-9.9.4%20(wrapper)-02303A?style=flat-square)](#-mulai-cepat)
[![JVM](https://img.shields.io/badge/JVM-17%E2%80%9327-blue?style=flat-square)](#-kompatibilitas)
[![Android](https://img.shields.io/badge/Android-API%2021%2B%20(desugaring)-green?style=flat-square)](#-integrasi-ide)
[![License](https://img.shields.io/badge/license-MIT-blue.svg?style=flat-square)](LICENSE)
[![Tests](https://img.shields.io/badge/tests-151%20lulus-brightgreen?style=flat-square)](#-verifikasi--audit)
[![CI](https://github.com/wnr-code/wnr-core/actions/workflows/ci.yml/badge.svg)](https://github.com/wnr-code/wnr-core/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/wnr-code/wnr-core?style=flat-square&label=release)](https://github.com/wnr-code/wnr-core/releases)

**Repo:** <https://github.com/wnr-code/wnr-core>

| Dokumen | Isi |
|---|---|
| [`docs/PANDUAN.md`](docs/PANDUAN.md) | panduan lengkap 16 bab + cookbook (Bahasa Indonesia) |
| [`docs/INTEGRASI-IDE.md`](docs/INTEGRASI-IDE.md) | Android Studio, IntelliJ IDEA, backend Kotlin, Maven |
| [`docs/KOMPATIBILITAS-JDK.md`](docs/KOMPATIBILITAS-JDK.md) | **JDK 17–27**: syarat Gradle, sumber versi, troubleshooting |
| [`docs/VERSI-FITUR.md`](docs/VERSI-FITUR.md) | fitur tiap versi + cara pakainya |
| [`docs/AUDIT-FUNGSIONAL.md`](docs/AUDIT-FUNGSIONAL.md) | **audit terbaru (2.3.1)**: 26 defect fungsional (F-01…F-30), sebelum/sesudah, bukti CI & batasan |
| [`docs/CI.md`](docs/CI.md) | **CI GitHub Actions**: matriks JDK 17–27, hasil build nyata, cara pakai |
| [`docs/PUBLIKASI.md`](docs/PUBLIKASI.md) | **instalasi untuk pemakai** (JitPack / GitHub Packages / Maven / jar) + proses rilis |
| [`docs/LIVE-API.md`](docs/LIVE-API.md) | **integration test ke API sungguhan** (`v1.quran.cgs.my.id`): 8 test + demo, hasil nyata |
| [`CONTRIBUTING.md`](CONTRIBUTING.md) · [`SECURITY.md`](SECURITY.md) | cara berkontribusi · cara melaporkan kerentanan |
| [`docs/AUDIT-2.3.0.md`](docs/AUDIT-2.3.0.md) | audit dependensi + 7 defect (D-01…D-07), bukti & batasan |
| [`docs/AUDIT-2.1.1.md`](docs/AUDIT-2.1.1.md) | audit kedua: 16 bug, perbaikan, bukti, risiko |
| [`docs/AUDIT-2.1.0.md`](docs/AUDIT-2.1.0.md) | audit pertama (modularisasi) |
| [`FEATURES.md`](FEATURES.md) | status ✅/🟡/❌ setiap fitur |
| [`CHANGELOG.md`](CHANGELOG.md) | riwayat versi |
| [`AUDIT_REPORT.md`](AUDIT_REPORT.md) | audit besar 1.1.0 (118 error kompilasi → 0) |

---

## Daftar isi

1. [Apa itu WNR Core?](#-apa-itu-wnr-core)
2. [SDK modular (4 modul)](#-sdk-modular-4-modul)
3. [Bisa dipakai untuk apa saja?](#-bisa-dipakai-untuk-apa-saja)
4. [Mulai cepat](#-mulai-cepat)
5. [Fitur 2.1.1 (perbaikan)](#-fitur-211-perbaikan-bug)
6. [Fitur 2.1.0](#-fitur-210)
7. [Fitur 2.0.0](#-fitur-200)
7. [Kompatibilitas](#-kompatibilitas)
8. [Migrasi](#-migrasi)
9. [Verifikasi & audit](#-verifikasi--audit)
10. [Batasan yang jujur](#-batasan-yang-jujur)

---

## 🎯 Apa itu WNR Core?

WNR Core adalah **lapisan network + toolkit** yang biasanya harus Anda rakit dari 5–8 library:

| Kebutuhan | Biasanya | Di WNR Core |
|---|---|---|
| HTTP + retry + timeout | OkHttp + Retrofit + interceptor manual | `WnrClient` + `RetryManager` |
| Interface API rapi | Retrofit | `WnrClientBuilder` (interface + anotasi) |
| Parsing JSON | Gson/Moshi/kotlinx | `JsonParser` + `KotlinxJsonParser` + **`WnrConverter` (SPI)** |
| Model dari JSON | manual/plugin | `AutoModelGenerator`, `ModelGeneratorTools` |
| Validasi response | manual | `JsonValidator` |
| Dokumentasi API | manual/Swagger | `OpenApiGenerator` (OpenAPI 3.0.3 + Markdown) |
| Test tanpa backend | MockWebServer | `MockEngine` |
| Proteksi server | library lain | `TokenBucket` + `RateLimitInterceptor` |
| Observability | Micrometer/OTel | `WnrMetrics` (tanpa dependensi) |

Gaya Kotlin idiomatis: `suspend`, `Flow`, `sealed class`, DSL builder — tanpa Android SDK.

---

## 🧩 SDK modular (4 modul)

```
wnr-core/                  ← root project
├── wnr-annotations/       ← anotasi saja (@GET, @POST, @Query, @Part, …), nol dependensi
├── wnr-core/              ← runtime: client, JSON, response, paginasi, mock, metrik
├── wnr-tools/             ← generator model/OpenAPI/Markdown + CLI (butuh wnr-core)
└── sample-app/            ← demo JVM yang bisa langsung dijalankan
```

```
wnr-annotations  ←  wnr-core  ←  wnr-tools  ←  sample-app
```

| Modul | Isi | Kapan dipakai |
|---|---|---|
| `wnr-annotations` | 76 class anotasi, tanpa dependensi | modul kontrak API di proyek multi-modul |
| `wnr-core` | 108 class runtime | pemakaian normal (99% kasus) |
| `wnr-tools` | 23 class generator & CLI | saat build/dev saja — jangan dimasukkan ke APK |
| `sample-app` | demo | referensi pemakaian |

Setiap modul **dikompilasi & diuji terpisah** (audit modular) — tidak ada siklus dependensi,
tidak ada akses `internal` antar modul.

---

## 💡 Bisa dipakai untuk apa saja?

Rincian + contoh kode: [`docs/PANDUAN.md`](docs/PANDUAN.md).

1. **Aplikasi Android** — layer network MVVM/MVI, state UI lewat `WnrResponse`, load-more `Pager`,
   file besar `Downloader` (resume + SHA-256), streaming `@Streaming`.
2. **Backend Kotlin (Ktor/Spring)** — client API pihak ketiga dengan retry, circuit breaker,
   rate limit, metrik, dan konverter JSON sesuai selera.
3. **CLI & tooling** — generator model dari JSON, generator OpenAPI, pembaca log.
4. **SDK publik** — bungkus REST API jadi SDK Kotlin yang aman tipe.
5. **Data pipeline** — `Pager` + `JsonQuery` + `JsonValidator`.
6. **Testing/demo** — `MockEngine` membuat aplikasi jalan tanpa backend.
7. **Dokumentasi otomatis** — `OpenApiGenerator` (JSON + Markdown) dari kode.

---

## 🚀 Mulai cepat

### Wrapper sudah tersedia (Gradle 9.9.4)

```bash
git clone https://github.com/wnr-code/wnr-core.git
cd wnr-core
./gradlew build                     # compile + test semua modul
./gradlew :sample-app:run           # demo end-to-end tanpa jaringan
./gradlew publishToMavenLocal       # pasang ke ~/.m2 untuk proyek lain
```

Buka dengan **Android Studio / IntelliJ IDEA** → *Open* → pilih folder root. Detail:
[`docs/INTEGRASI-IDE.md`](docs/INTEGRASI-IDE.md).

### Sebagai dependency

Koordinatnya **sama di semua kanal**: `com.github.wnr-code:wnr-core:<versi>`.

```kotlin
// settings.gradle.kts — JitPack, tanpa token (paling mudah)
dependencyResolutionManagement {
    repositories {
        mavenCentral()
        maven("https://jitpack.io")
    }
}

// build.gradle.kts
dependencies {
    // JitPack memakai NAMA TAG sebagai versi -> tulis v2.3.3
    implementation("com.github.wnr-code:wnr-core:v2.3.3")           // runtime
    // implementation("com.github.wnr-code:wnr-annotations:v2.3.3") // hanya kontrak
    // implementation("com.github.wnr-code:wnr-tools:v2.3.3")        // generator (build-time)
}
```

| Kanal | Perlu token? | Catatan |
|---|---|---|
| **JitPack** | tidak | build dari tag → versi **`v2.3.3`** (nama tag). ✅ `status: ok`, 3 modul, JDK 17 ([status](https://jitpack.io/api/builds/com.github.wnr-code/wnr-core/v2.3.3)) |
| **GitHub Packages** | ya (`read:packages`) | terbit otomatis saat tag di-push → versi **`2.3.3`** |
| **mavenLocal** | tidak | `./gradlew publishToMavenLocal` untuk fork/offline |
| **Jar langsung** | tidak | unduh dari [Releases](https://github.com/wnr-code/wnr-core/releases) |

Rincian + troubleshooting (`401`, `Could not find`, desugaring Android):
[`docs/PUBLIKASI.md`](docs/PUBLIKASI.md).

### Contoh 30 detik

```kotlin
interface UserApi {
    @GET("/users/{id}")
    suspend fun getUser(@Path("id") id: Long): WnrResponse<User>

    @Multipart
    @POST("/avatar")
    suspend fun upload(@Part("file") file: File): WnrResponse<String>

    @Streaming
    @GET("/export.ndjson")
    suspend fun export(): WnrResponse<StreamedResponse>
}

val api = WnrClientBuilder.build<UserApi>("https://api.example.com")

when (val res = api.getUser(7)) {
    is WnrResponse.Success -> println(res.data)
    is WnrResponse.Error   -> println("${res.code}: ${res.message} (retry-after=${res.retryAfterMs})")
    WnrResponse.Loading    -> println("loading…")
}
```

---

## 📦 Distribusi (2.3.2 → 2.3.3) — siap dipakai orang lain

Fokus rilis ini **distribusi**, bukan fitur baru: artefak benar-benar bisa diambil dan
dipakai proyek lain, dengan koordinat yang sama di semua kanal.

| Hal | 2.3.1 | 2.3.2 |
|---|---|---|
| Koordinat Maven | `com.wnr:…` (mavenLocal) vs `com.github.wnr-code:…` (JitPack) — **berbeda** | **satu**: `com.github.wnr-code:wnr-core:<versi>` |
| Dependency antar modul di POM | `com.wnr:wnr-annotations` → tidak bisa di-resolve konsumen | ikut koordinat yang benar |
| GitHub Packages | ❌ | ✅ terbit otomatis saat Release (`publish.yml`) |
| Bukti artefak bisa dipakai | tidak ada | ✅ job CI **`konsumen`**: proyek Gradle terpisah memakai jar |
| Metadata POM | sebagian | lengkap (name, description, url, license, developers, scm) |
| `jitpack.yml` | ❌ | ✅ JDK 17 eksplisit |
| Berkas komunitas | ❌ | ✅ `CONTRIBUTING.md`, `SECURITY.md`, `CODE_OF_CONDUCT.md`, template issue/PR |
| Versi ter-sinkron | manual | dicek CI (`gradle.properties` vs `WnrCoreConfig.VERSION`) |

Install (JitPack, tanpa token):

```kotlin
// settings.gradle.kts
repositories { mavenCentral(); maven("https://jitpack.io") }
// build.gradle.kts
dependencies { implementation("com.github.wnr-code:wnr-core:v2.3.3") }
```

Kanal lain (GitHub Packages, mavenLocal, jar, Maven XML) + troubleshooting:
[`docs/PUBLIKASI.md`](docs/PUBLIKASI.md).

## ✅ CI sungguhan (GitHub Actions) — celah verifikasi sudah ditutup

`./gradlew build` dengan **dependensi asli** kini dijalankan di runner GitHub:
JDK **17 / 21 / 25 / 27** semuanya hijau, dan XML JUnit melaporkan
**151 test, 151 lulus, 0 gagal (17 kelas)**, plus demo `sample-app` end-to-end.
Detail + cara pakai: [`docs/CI.md`](docs/CI.md).

Selain build, ada **integration test ke API publik sungguhan**
([`v1.quran.cgs.my.id`](https://v1.quran.cgs.my.id/api)): **8 test lulus** — GET + parsing
model, `JsonQuery`, `@GET/@Path`, 404 sebagai `Error`, streaming, metrik, dan coalescing
(`coalescedJoins=2` pada jaringan nyata). Detail: [`docs/LIVE-API.md`](docs/LIVE-API.md).

```bash
# jalankan sendiri
./gradlew clean build          # semua modul + seluruh test (tanpa internet)
git push origin <branch>       # CI jalan otomatis (push ke main atau arena/**)

# integration test live (dilewati bila env kosong)
WNR_LIVE_API=https://v1.quran.cgs.my.id/api ./gradlew :wnr-core:test --tests "*LiveApiTest*"
./gradlew :sample-app:liveDemo # demo yang mencetak hasil ke layar
```

## 🧪 Fitur 2.3.1 — audit fungsional (setiap fitur dibuktikan bekerja)

Rilis ini tidak menambah API publik baru; fokusnya **memastikan fitur yang sudah ada
benar-benar bekerja**, lalu memperbaiki 23 perilaku yang ternyata salah. Rincian
sebelum/sesudah + bukti: [`docs/AUDIT-FUNGSIONAL.md`](docs/AUDIT-FUNGSIONAL.md).

| # | Dulu (salah) | Sekarang |
|---|---|---|
| F-01 | Request dibatalkan → slot coalescing gagal permanen | pembersihan `NonCancellable`, slot bebas |
| F-02 | Mock rule `/user` cocok juga untuk `/superuser` | pencocokan pada batas segmen |
| F-03 | `JsonQuery` path rusak mengembalikan elemen induk | mengembalikan `null` |
| F-04 | Cache fingerprint tumbuh tanpa batas | maks 2000 entri + pemadatan file |
| F-05 | Respons 5xx tidak dicatat → aksi bisa terkirim dua kali | dicatat (4xx tetap tidak) |
| F-06 | Metrik mencatat 200 untuk semua status | status asli (201/204/3xx) |
| F-07 | Log circuit breaker menembus `silentMode` | default mati + hormati `silentMode` |
| F-08 | `CancellationException` jadi `Error(-1)` | dilempar ulang, `cancel()` berefek |
| F-09 | `WnrResponse<Unit>` = error; body kosong = `Success(null)` | `Success(Unit)` / `Error(-2)` jelas |
| F-13 | `List<Int>` dianggap invalid, `List<Objek>` menerima objek | validasi koleksi benar |
| F-15 | `@Path(null)` lolos → URL berisi `{id}` | `requireNotNull` + cek placeholder |
| F-16 | Angka > 2^31 jadi `Int`/`int32` | `Double` / `number/double` |
| F-17 | `responseType` OpenAPI selalu kosong | terisi dari `WnrResponse<T>`/`Flow<T>` |
| F-18 | `kotlin.collections.List` bocor ke dokumen | nama tipe bersih + `items`/`nullable` |
| F-19 | `Retry-After` raksasa → retry instan | di-clamp `Long.MAX_VALUE` |
| F-20 | `[1,"a"]` jadi `List<Long>` | `List<Any?>` |
| F-21 | `Categoris`, `Addresss` | `Category`, `Address` |
| F-22 | `MultipartBody.Part` dikirim sebagai JSON | multipart asli |
| F-23 | `enableMetrics` tidak berpengaruh | dua saklar bekerja |
| F-24 | `parse<Unit>()` gagal; `safeParseOr` abaikan converter | benar keduanya |
| F-25 | `zip()` membuang `retryAfterMs` | dipertahankan |
| F-26 | Path `WnrRequest` mentah | di-encode + error jelas |
| F-27 | Coalescing berbagi respons antar kredensial | kunci memuat hash token/header |
| F-28 | Mock membangun `Response` tanpa `protocol` → exception di OkHttp asli | `Protocol.HTTP_1_1` ditambahkan |
| F-29 | Test `@Test` non-`Unit` → JUnit `initializationError` | semua test `: Unit` |
| F-30 | `encodedPath()` dihapus di OkHttp 5 → build gagal | properti `.encodedPath` |

**Perubahan perilaku** (API tetap kompatibel, hanya memengaruhi input yang dulu salah):

```kotlin
WnrCoreConfig.enableMetrics = true        // sekarang benar-benar mengaktifkan metrik
WnrResponse.Success("").parse<Unit>()     // Success(Unit) — dulu Error
WnrResponse.Success("").parse<User>()     // Error(-2) "Body response kosong" — dulu Success(null)
```
## ⬆️ Fitur 2.3.0 — upgrade dependensi + audit perbaikan

Semua perubahan **backward-compatible**; detail & bukti: [`docs/AUDIT-2.3.0.md`](docs/AUDIT-2.3.0.md).

| Dependensi | Sebelum | Sesudah |
|---|---|---|
| OkHttp + mockwebserver | 4.12.0 | **5.5.1** (`Response.body` non-null) |
| Gson | 2.10.1 | **2.15.0** |
| kotlinx-coroutines | 1.7.3 | **1.11.0** (1.12 masih RC & breaking) |
| kotlinx-serialization-json | 1.6.3 | **1.13.0** |
| JUnit 4 | 4.13.2 | 4.13.2 (final) |

Defect yang diperbaiki:

| # | Dulu | Sekarang |
|---|---|---|
| D-01 | Upload berbeda diblokir sebagai "duplikat" karena fingerprint body streaming disamakan | fingerprint `null` → dedupe dilewati (`RequestFingerprint.fromOrNull`) |
| D-02 | Entri history kedaluwarsa menumpuk bila hanya dibaca | `exists()`/`size()`/`getAll()` ikut membersihkan |
| D-03 | `{nama:"Ani"}`, `01`, `{"a":1} xyz` dianggap JSON valid | validator ketat RFC 8259 (`JsonSyntax`) |
| D-04 | `List<*>`/`Map` memberi error palsu; elemen non-object diabaikan | validasi per-elemen + pesan `items[0]` |
| D-05 | `?token=…` dan `"password":"…"` tercetak di log | `Logger.redactUrl` / `Logger.redactJson` |
| D-06 | Timeout `DownloadHelper` beku setelah pemakaian pertama | client dibangun ulang saat config berubah |
| D-07 | `flush()` tiap 8 KB saat upload | flush sekali di akhir |

```kotlin
// API baru yang bisa langsung dipakai
val aman = Logger.redactUrl("https://api.example.com/x?token=abc&page=2")
// https://api.example.com/x?token=███&page=2

JsonParser.isValidJson("""{nama:"Ani"}""")   // false — dulu true
DownloadHelper.invalidateClient()             // paksa timeout baru dipakai
```

## ☕ Fitur 2.2.0 — kompatibel JDK 17 s/d 27

Rilis ini **tidak mengubah API**; fokusnya membuat proyek benar-benar bisa di-build di
JDK modern (termasuk **JDK 27** yang Anda pakai sekarang).

| Masalah sebelum 2.2.0 | Sesudah |
|---|---|
| Wrapper Gradle **8.11.1** hanya bisa jalan sampai JDK 23 → di JDK 24+ `./gradlew` gagal start | Wrapper **9.9.4** (JDK 27 butuh ≥ 9.8.0) |
| Kotlin **2.1.0** (Gradle 9 tidak didukung) | Kotlin **2.5.0** (min. Gradle 8.14, diuji bersama Gradle 9.x) |
| `toolchain 17` dipaku di 4 file → `No matching toolchains found` bila mesin hanya punya JDK 27 | toolchain mengikuti JDK yang menjalankan Gradle; bytecode tetap 17 |
| `-PwnrTargetJvm=21` menghasilkan toolchain 17 + target 21 (mustahil) | satu properti `wnr.jvmTarget`, divalidasi |
| `sample-app` hardcode 17, mengabaikan properti | mengikuti `wnr.jvmTarget` |

```properties
# gradle.properties — satu sumber kebenaran
wnr.jvmTarget=17      # 11 / 17 / 21 / 25
```

```bash
./gradlew build                 # jalan di JDK 17–27
./gradlew build -Pwnr.toolchainJvm=17   # opsional: paku JDK kompilasi
```

Detail & tabel resmi: [`docs/KOMPATIBILITAS-JDK.md`](docs/KOMPATIBILITAS-JDK.md).

## 🐞 Fitur 2.1.1 (perbaikan bug)

Tidak ada API baru — rilis ini menutup **16 bug** hasil audit kedua
(detail & bukti: [`docs/AUDIT-2.1.1.md`](docs/AUDIT-2.1.1.md)).

| # | Bug yang diperbaiki | Sebelum | Sesudah |
|---|---|---|---|
| 1 | **Payload fungsi `suspend`** (wildcard `? super T`) | `WnrResponse<User>` berisi **String** → `ClassCastException` | model ter-parse benar |
| 2 | Circuit breaker menghitung 4xx | 404/401 berulang memblokir semua request | hanya error transien (5xx/408/429) |
| 3 | Fungsi bertipe `String` | `ClassCastException` | body dikembalikan sebagai `String` |
| 4 | `@Path` tanpa encoding | spasi/slash merusak URL | `%20` / `%2F` |
| 5 | Map bernilai `null` | terkirim `"null"` | entri dilewati |
| 6 | `@Field` tanpa `@FormUrlEncoded` / `@Body` pada GET | diabaikan diam-diam / error teknis | pesan jelas |
| 7 | `debugMode` tidak mengaktifkan log | log hilang | `enableLogging \|\| debugMode` |
| 8 | `User-Agent` selalu ditimpa | UA khusus hilang | hanya bila kosong |
| 9 | Query `WnrRequest` memakai `+` | `ani+budi` | `ani%20budi` |
| 10 | `parse()` mengabaikan konverter | Moshi/kustom tidak dipakai | memakai `WnrCoreConfig.converter` |
| 11 | CLI: `--input` dkk diabaikan, stdin tidak ada | perintah gagal senyap | alias opsi + `-i -` |
| 12 | `map {}` membuang `retryAfterMs` | info retry hilang | diteruskan |
| 13 | `Downloader` klaim checksum tanpa verifikasi | laporan palsu | hash dihitung & dibandingkan |
| 14 | `executeStreaming` tidak masuk metrik | statistik bolong | tercatat |
| 15 | Mock tanpa rule selalu ke jaringan | demo tidak deterministik | `mockFallbackToNetwork` |
| 16 | `TokenBucket` bisa menggantung; `clear()` race | hang / race | `require(count <= capacity)`, `clear()` dihapus |
| 17 | **Coalescer: klaim slot tidak atomik** | dua pemanggil jadi "pemilik" → request terkirim 2× (terbukti 3/400) | klaim atomik satu `withLock` |
| 18 | Coalescer: pembatalan pemilik menulari penumpang | penumpang ikut `CancellationException` | jadi `Error(-1, "dibatalkan")` |
| 19 | `TokenBucket` menerima `count` negatif | token **bertambah** melebihi kapasitas | `require(count in 1..capacity)` |
| 20 | Waktu tunggu dipotong (333 dari 333,3 ms) | tidur dua kali | dibulatkan ke atas |
| 21 | **RateLimitInterceptor** tidak memeriksa hasil `tryAcquire` | batas laju bisa jebol | `tryAcquireWaiting` + batas waktu |
| 22 | Coalescing hanya bisa diatur global | tak bisa per-request | parameter `coalesce` |

```kotlin
// Bukti paling terasa — sekarang benar-benar model:
val res: WnrResponse<User> = api.getUser(7)     // 2.1.0: isinya String → crash
println(res.getOrNull()?.name)

// 404 berulang tidak lagi membuka circuit breaker:
repeat(10) { api.cari("tidak-ada") }
```

## ✨ Fitur 2.1.0

| Fitur | Kelas | Kegunaan |
|---|---|---|
| **SDK modular** | `wnr-annotations` / `wnr-core` / `wnr-tools` | dependensi minimal per kebutuhan |
| **Gradle Wrapper** | `./gradlew` (9.9.4) | langsung bisa dibuka & di-build di IDE, JDK 17–27 |
| **Retry-After (RFC 7231)** | `RetryManager.parseRetryAfter`, `WnrResponse.Error.retryAfterMs` | retry mengikuti saran server, bukan menebak |
| **Konverter JSON (SPI)** | `WnrConverter`, `GsonConverter`, `RecordingConverter` | ganti ke Moshi/Jackson/kustom tanpa ubah library |
| **Streaming body** | `@Streaming`, `StreamedResponse`, `WnrClient.executeStreaming` | file besar tanpa membanjiri RAM |
| **Publikasi Maven** | `publishToMavenLocal`, POM lengkap | dipakai proyek lain tanpa JitPack |
| **Dokumentasi integrasi** | `docs/INTEGRASI-IDE.md` | Android Studio, IntelliJ, backend, Maven |

## ✨ Fitur 2.0.0

| Fitur | Kelas |
|---|---|
| Upload multipart + `@QueryMap/@FieldMap/@HeaderMap/@Url` | `WnrInvocationHandler` |
| JSON tanpa model | `JsonQuery` |
| Paginasi | `Pager`, `Page` |
| Gabung request identik | `RequestCoalescer`, `getCoalesced()` |
| Batas laju | `TokenBucket`, `RateLimitInterceptor` |
| Mock engine | `MockEngine`, `@Mockable` |
| Metrik runtime | `WnrMetrics` |
| Download resume + SHA-256 | `Downloader` |
| HTTP cache | `Builder.cache()` |
| Generator OpenAPI + Markdown | `OpenApiGenerator` |
| Model union array | `ModelGeneratorTools` (`mergeArrayElements`) |
| JSON Schema draft-07 | `JsonSchemaExporter` |
| Helper respons | `map/flatMap/recover/mapError/peek/zip/getOrElse/toResult` |

---

## 🧩 Kompatibilitas

| Komponen | Versi |
|---|---|
| Kotlin | 2.5.0 (plugin) — source kompatibel Kotlin 2.x |
| Gradle | 8.14+ (wrapper 9.9.4, wajib untuk JDK 24+) |
| JVM target | 17 (`gradle.properties` → `wnr.jvmTarget`, boleh 11/17/21/25) |
| Java toolchain | mengikuti JDK yang menjalankan Gradle (17–27) |
| JDK yang didukung | 17 s/d 27 |
| OkHttp | 5.5.1 (`Response.body` non-null; tetap kompatibel OkHttp 4) |
| Gson | 2.15.0 |
| kotlinx-coroutines | 1.11.0 |
| kotlinx-serialization | 1.13.0 (opsional) |
| JUnit 4 | 4.13.2 (test) |
| Android | API 21+, core library desugaring |
| Maven/JitPack | `com.wnr:wnr-core` / `com.github.wnr-code:wnr-core` |

Semua versi dependency ada di [`gradle/libs.versions.toml`](gradle/libs.versions.toml).

---

## 🔁 Migrasi

### 2.3.2 → 2.3.3 (tanpa perubahan API)

| Perubahan | Dampak | Tindakan |
|---|---|---|
| Publikasi GitHub Packages dipicu **tag push** | artefak tersedia beberapa menit setelah tag, tanpa menunggu Release | tidak ada |
| `wnr-core-<versi>-javadoc.jar` tidak lagi dibuat | dulu berisi kosong (~261 B) | dokumentasi pakai README/`docs/` + `-sources.jar` |
| tag dicek cocok dengan `wnrVersion` di CI | salah tag = build merah, bukan artefak salah versi | tidak ada |

```kotlin
implementation("com.github.wnr-code:wnr-core:2.3.3")   // GitHub Packages / mavenLocal
implementation("com.github.wnr-code:wnr-core:v2.3.3")  // JitPack (nama tag)
```

### 2.3.1 → 2.3.2 (distribusi; satu perubahan koordinat)

| Perubahan | Dampak | Tindakan |
|---|---|---|
| `group` proyek → `com.github.wnr-code` | artefak `mavenLocal` kini bernama `com.github.wnr-code:wnr-core` (dulu `com.wnr:wnr-core`) | ganti koordinat bila memakai `publishToMavenLocal` |
| POM dependency antar modul diperbaiki | `wnr-core` versi terbit kini benar-benar bisa me-resolve `wnr-annotations` | hapus deklarasi manual `wnr-annotations` bila ada |
| GitHub Packages aktif | bisa dipakai tanpa JitPack (butuh `read:packages`) | lihat `docs/PUBLIKASI.md` §2B |

```kotlin
implementation("com.github.wnr-code:wnr-core:2.3.2")
```

### 2.3.0 → 2.3.1 (audit fungsional; API sama, perilaku salah diperbaiki)

Tidak ada API dihapus. Perubahan perilaku yang perlu diketahui (semua hanya pada kasus
yang dulu **salah**):

| Perubahan | Dampak | Tindakan |
|---|---|---|
| `enableMetrics` sekarang benar-benar mengaktifkan metrik (F-23) | metrik yang dulu kosong kini terisi | tidak ada |
| Respons 5xx dicatat anti-duplikat (F-05) | request identik berikutnya dalam jendela duplikat diblokir | tidak ada (ini yang diinginkan) |
| `WnrResponse<Unit>` → `Success(Unit)`, body kosong + model → `Error(-2)` (F-09/F-24) | kode yang mengandalkan `Success(null)` perlu memeriksa `Error` | tangani `Error(-2)` |
| `CancellationException` tidak lagi jadi `Error(-1)` (F-08) | `cancel()` benar-benar membatalkan; jangan `catch (e: Exception)` di sekitar call | pakai `try/catch` spesifik |
| Coalescing memisahkan kredensial (F-27) | dua token berbeda tidak lagi berbagi respons | tidak ada (lebih aman) |
| `WnrRequest.buildUrl()` meng-encode path & menolak placeholder kosong (F-26) | URL dengan spasi/`/` di path parameter kini benar | isi semua `@Path` |
| `circuitBreakerDebugLog` default `false` (F-07) | log CB tidak lagi muncul tanpa diminta | set `true` bila perlu |

```kotlin
implementation("com.github.wnr-code:wnr-core:2.3.1")
```

### 2.2.0 → 2.3.0 (aditif; perlu tahu 3 perubahan perilaku)

Tidak ada API dihapus. Yang **berubah perilaku** dan sebaiknya dicek:

| Perubahan | Dampak | Tindakan |
|---|---|---|
| `JsonParser.isValidJson` kini ketat (RFC 8259) | JSON non-standar (`{a:1}`, `01`, `{"a":1} xyz`) sekarang `false` | perbaiki produsen JSON, bukan library |
| Anti-duplikat tidak lagi memblokir request berbody streaming | dua upload berbeda tidak lagi dianggap sama | tidak ada |
| Log meredaksi query & body sensitif | `?token=…` jadi `token=███` di log | tidak ada (lebih aman) |
| OkHttp 5: `Response.body` non-null | kode konsumen yang memeriksa `body == null` jadi tidak perlu | boleh disederhanakan |

```kotlin
// dependency: cukup naikkan versi
implementation("com.github.wnr-code:wnr-core:2.3.0")
```

### 2.1.0 → 2.1.1 (perbaikan; tidak ada API dihapus)

Cukup ganti nomor versi. Perubahan perilaku yang disengaja: query memakai `%20`, error 4xx tidak
membuka circuit breaker, `parse()` mengikuti `WnrCoreConfig.converter`, dan mock tanpa rule bisa
gagal cepat bila `mockFallbackToNetwork = false`.

### 2.0.0 → 2.1.0 (aditif, tidak ada breaking change)

| Item | Catatan |
|---|---|
| `WnrResponse.Error` | bertambah field `retryAfterMs: Long? = null` (default, aman) |
| `WnrCoreConfig` | bertambah `converter: WnrConverter` |
| `WnrResponse.Error(...)` di kode Anda | tetap kompatibel (parameter baru opsional) |
| Test yang memakai `com.wnr.tools.*` | pindahkan ke modul `wnr-tools` (sudah dilakukan di repo ini) |

### 1.x → 2.0 (ringkas)

`getThrowable()` → `throwableOrNull()` · `recover()` mengembalikan `WnrResponse<T>` ·
`enableMocking` kini benar-benar bekerja · jvmTarget 17 · versi pindah ke version catalog.

---

## ✅ Verifikasi & audit

Semua angka di bawah berasal dari eksekusi nyata. Rincian audit terbaru (2.3.1, fungsional):
[`docs/AUDIT-FUNGSIONAL.md`](docs/AUDIT-FUNGSIONAL.md); audit sebelumnya:
[`docs/AUDIT-2.3.0.md`](docs/AUDIT-2.3.0.md) (dependensi),
[`docs/AUDIT-2.1.1.md`](docs/AUDIT-2.1.1.md).

| Pemeriksaan | Hasil |
|---|---|
| Kompilasi `wnr-annotations` (tanpa dependensi) | ✅ 76 class, 0 error |
| Kompilasi `wnr-core` (OkHttp 5 / Gson 2.15 / coroutines 1.11) | ✅ 115 class, 0 error |
| Kompilasi `wnr-tools` (butuh core + reflect) | ✅ 24 class, 0 error |
| Kompilasi test core (friend-path, seperti Gradle) | ✅ 0 error |
| Kompilasi test tools | ✅ 0 error |
| Kompilasi `sample-app` | ✅ 7 class, 0 error |
| Unit test lokal (**16 kelas**, sandbox, stub dependensi) | ✅ **143 lulus, 0 gagal** |
| **CI GitHub Actions** `./gradlew build`, jar asli, JDK **17/21/25/27** | ✅ **hijau semua** |
| Unit test di CI (**17 kelas**, termasuk `WnrClientTest` + MockWebServer) | ✅ **151 lulus, 0 gagal** |
| Demo `sample-app` di CI (end-to-end) | ✅ sukses |
| **Integration test ke API sungguhan** (`v1.quran.cgs.my.id`) | ✅ **8 lulus, 0 gagal** (+ demo 5 bagian) |
| **Konsumen**: artefak terbit dipakai proyek Gradle terpisah di luar repo | ✅ sukses (job `konsumen`) |
| Demo `sample-app` end-to-end | ✅ exit 0, 11 bagian |
| Sisa URL domain lama | ✅ 0 |
| Kelas duplikat antar modul | ✅ 0 |
| Akses `internal` antar modul | ✅ 0 |

> Test dijalankan dengan **stub semi-fungsional** OkHttp/Okio/Gson (sandbox ini tidak bisa
> mengunduh Maven Central), dan stub itu memakai parser JSON + binding refleksi sungguhan.
> Konsekuensinya: `./gradlew build` (dependensi asli) dan `WnrClientTest` (MockWebServer asli)
> serta kompilasi di **JDK 27** tetap perlu Anda jalankan sekali — lihat
> [`docs/AUDIT-FUNGSIONAL.md` §7](docs/AUDIT-FUNGSIONAL.md#7-yang-tidak-dapat-diverifikasi-di-lingkungan-ini).

---

## ⚠️ Batasan yang jujur

1. **Bukan Retrofit pengganti penuh**: belum ada `CallAdapter`/`ConverterFactory` berlapis,
   belum KMP, belum `@Streaming` untuk respons yang di-*parse* otomatis (streaming mengembalikan
   `StreamedResponse` mentah).
2. **`@Streaming` & `executeStreaming`** baru diverifikasi kompilasi + jalur error-nya;
   belum ada test integrasi server nyata.
3. **`Retry-After`** diuji pada parser & `RetryManager`; belum diuji terhadap server sungguhan.
4. **`WnrClientTest` (MockWebServer)** belum pernah dijalankan di environment ini.
5. **Android** belum diuji di device/emulator pada ronde ini (library murni JVM, tanpa Android SDK).
6. **Belum ada JaCoCo coverage** dan belum dipublikasikan ke Maven Central (JitPack +
   `publishToMavenLocal` tersedia).
7. **Gradle tidak dieksekusi** di environment ini (tidak ada internet ke repo Maven);
   konfigurasi Gradle diverifikasi secara statis + kompilasi per modul via `kotlinc`.

---

## 📄 Lisensi

MIT — lihat [`LICENSE`](LICENSE). Dibuat oleh [wnr-code](https://github.com/wnr-code).
