# 🔌 Integrasi: Android Studio, IntelliJ IDEA, dan Backend Kotlin

Panduan ini memastikan **wnr-core bisa langsung dipakai** di tiga lingkungan paling umum,
tanpa langkah tersembunyi. Semua perintah memakai Gradle Wrapper yang sudah disertakan
(`./gradlew`, Gradle 8.11.1).

---

## 0. Struktur SDK (modular)

```
wnr-core/                     ← root project (settings.gradle.kts)
├── wnr-annotations/          ← hanya anotasi @GET, @POST, @Query, @Part, … (tanpa dependensi)
├── wnr-core/                 ← runtime: HTTP client, JSON, response, paginasi, mock, metrik
├── wnr-tools/                ← generator model, OpenAPI, Markdown, CLI  (bergantung pada wnr-core)
└── sample-app/               ← contoh JVM yang bisa langsung dijalankan
```

Hubungan dependensi (satu arah, tidak ada siklus):

```
wnr-annotations  ←  wnr-core  ←  wnr-tools  ←  sample-app
```

| Modul | Kapan dipakai |
|---|---|
| `wnr-annotations` | hanya butuh kontrak anotasi (mis. modul `api-contract` di proyek multi-modul) |
| `wnr-core` | pemakaian normal (99% kasus): request, parsing, state, mock |
| `wnr-tools` | hanya saat build waktu butuh generator (model/OpenAPI/CLI) — jangan ikut ke APK |

---

## 1. Persyaratan

| Kebutuhan | Versi |
|---|---|
| JDK (menjalankan Gradle) | **17 s/d 27** — lihat [`KOMPATIBILITAS-JDK.md`](KOMPATIBILITAS-JDK.md) |
| Bytecode library | 17 (diatur di `gradle.properties` → `wnr.jvmTarget`, boleh 11/21/25) |
| Gradle | 8.14+ (wrapper menyediakan 9.9.4 — wajib untuk JDK 24+) |
| Kotlin | 2.5.0 (plugin dikelola version catalog) |
| OkHttp / Gson | 5.5.1 / 2.15.0 |
| Android (bila memakai) | `minSdk` 21, `compileSdk` 34+, core library desugaring |

> **Java 17 dipakai sebagai target bytecode.** Untuk Android lama atau proyek yang masih
> Java 11, ubah `gradle.properties` → `wnr.jvmTarget=11` (berlaku untuk semua modul).

---

## 2. Android Studio

### 2.1 Memakai library ini sebagai dependency (cara paling umum)

**a. Jalankan `publishToMavenLocal` sekali** (offline, tanpa JitPack):

```bash
./gradlew publishToMavenLocal
```

**b. Di proyek Android Anda**, tambahkan `mavenLocal()` lalu dependency-nya:

```kotlin
// settings.gradle.kts (proyek aplikasi)
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        mavenLocal()                 // hasil publishToMavenLocal
        maven("https://jitpack.io")  // alternatif: tanpa publish lokal
    }
}
```

```kotlin
// app/build.gradle.kts
android {
    compileSdk = 34
    defaultConfig { minSdk = 21 }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true   // wajib untuk API Java 8+ di perangkat lama
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("com.github.wnr-code:wnr-annotations:2.3.1")
    implementation("com.github.wnr-code:wnr-core:2.3.1")

    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.0.4")

    // hanya bila butuh generator saat build:
    // implementation("com.github.wnr-code:wnr-tools:2.1.0")
}
```

**c. Sinkronkan** (Sync Project with Gradle Files). Selesai — class `WnrClient`,
`WnrResponse`, `@GET`, dll. langsung bisa dipakai.

### 2.2 Membuka repo ini langsung di Android Studio

1. **File → Open** → pilih folder `wnr-core` (yang berisi `settings.gradle.kts`).
2. Tunggu Gradle sync. Bila diminta JDK: pilih **Embedded JDK 17/21** (atau JDK 17 lokal).
3. Jalankan demo tanpa perangkat/backend:

```bash
./gradlew :sample-app:run
```

4. Menjalankan test:

```bash
./gradlew :wnr-core:test :wnr-tools:test
```

> Android Studio akan menandai `sample-app` sebagai modul JVM biasa (bukan modul Android).
> Itu normal: library ini **tidak** bergantung pada Android SDK, sehingga bisa dibuka
> tanpa memasang Android SDK sama sekali.

### 2.3 Catatan khusus Android

- **Jangan** membuat `WnrClient` baru di setiap composable/activity — simpan di ViewModel
  atau DI (Hilt/Koin) dan panggil `close()` saat proses berakhir.
- Izin jaringan tetap wajib: `<uses-permission android:name="android.permission.INTERNET" />`.
- Untuk HTTPS lama (API < 24) sediakan network security config bila server Anda memakai
  sertifikat khusus.
- `Downloader` menulis ke `context.filesDir`/`cacheDir`; jangan ke path yang butuh izin storage.
- Mock hanya untuk build debug:
  ```kotlin
  if (BuildConfig.DEBUG) {
      WnrCoreConfig.enableMocking = true
      MockEngine.json("/users/1", """{"id":1,"name":"Ani"}""")
  }
  ```

---

## 3. IntelliJ IDEA (proyek JVM/desktop/CLI)

1. **File → Open** → folder `wnr-core` → **Trust Project**.
2. Pilih Gradle JVM 17+ (Settings → Build Tools → Gradle → Gradle JVM).
3. Semua modul otomatis terdeteksi dari `settings.gradle.kts`:
   `wnr-annotations`, `wnr-core`, `wnr-tools`, `sample-app`.
4. Jalankan:
   ```bash
   ./gradlew :sample-app:run
   ./gradlew build            # compile + test semua modul
   ```

Sebagai dependency di proyek IDEA lain:

```kotlin
dependencies {
    implementation("com.github.wnr-code:wnr-core:2.3.1")   // via JitPack
}
```

---

## 4. Backend Kotlin (Ktor / Spring Boot / CLI)

### 4.1 Ktor / Spring (Gradle)

```kotlin
dependencies {
    implementation("com.github.wnr-code:wnr-core:2.3.1")   // atau project(":wnr-core")
}
```

Contoh pemakaian di service backend:

```kotlin
val client = WnrClient.Builder()
    .baseUrl("https://api.partner.com")
    .rateLimit(requestsPerSecond = 20)
    .cache(File("/var/cache/api"), 50L * 1024 * 1024)
    .build()

WnrCoreConfig.enableMetrics = true

suspend fun ambilPesanan(id: Long): WnrResponse<Order> =
    client.get("/orders/$id").let { res ->
        when (res) {
            is WnrResponse.Success -> WnrResponse.Success(JsonParser.fromJson(res.data, Order::class.java))
            is WnrResponse.Error -> res
            WnrResponse.Loading -> WnrResponse.Loading
        }
    }
```

Matikan client saat aplikasi berhenti (`ApplicationStopping` / `@PreDestroy`):

```kotlin
client.close()
```

### 4.2 Gradle Wrapper untuk pemakai library

Library ini tidak memaksa Anda memakai wrapper-nya. Cukup:

```bash
gradle wrapper --gradle-version 8.11.1   # sekali di proyek Anda
./gradlew build
```

---

## 5. Maven (non-Gradle) — opsional

```bash
./gradlew publishToMavenLocal
```

```xml
<dependency>
  <groupId>com.wnr</groupId>
  <artifactId>wnr-core</artifactId>
  <version>2.3.1</version>
</dependency>
```

---

## 6. Pemecahan masalah (yang paling sering terjadi)

| Gejala | Penyebab | Solusi |
|---|---|---|
| `Unsupported class file major version 65` | Gradle berjalan di JDK lebih tua daripada target | pakai JDK 17+, atau set `wnr.jvmTarget=11` |
| `No matching toolchains found` | `wnr.toolchainJvm` diisi tapi JDK-nya tidak terpasang | kosongkan properti itu (build pakai JDK aktif) |
| Gradle menolak start di JDK 24+ | wrapper lama (8.11.1) | pakai wrapper 9.9.4 di repo ini |
| `Could not find com.github.wnr-code:wnr-core:2.3.1` | JitPack belum build tag tersebut | `publishToMavenLocal()` lalu `mavenLocal()`, atau tunggu JitPack selesai build |
| `NoClassDefFoundError: kotlinx/coroutines/...` | dependency di-set `compileOnly` | pakai `implementation`/`api` seperti contoh |
| `Duplicate class kotlin-stdlib` | stdlib dibundel manual | hapus `implementation(files("libs/kotlin-stdlib.jar"))` |
| `minSdk 21` error `java.time` | desugaring belum aktif | `isCoreLibraryDesugaringEnabled = true` + `desugar_jdk_libs` |
| Gradle sync minta Android SDK | tersisa modul Android | repo ini murni JVM; pastikan membuka root `wnr-core`, bukan folder lain |
| `@Streaming` mengembalikan Error -2 | tipe kembalian salah | gunakan `WnrResponse<StreamedResponse>` |
| Retry terasa terlalu lama | server mengirim `Retry-After` besar | atur `RetryManager()` sendiri atau batasi `maxRetry` |

---

## 7. Checklist kesiapan (untuk maintainer)

Sebelum merilis:

```bash
./gradlew clean
./gradlew build                                 # compile + unit test semua modul
./gradlew :wnr-core:test :wnr-tools:test        # test per modul
./gradlew publishToMavenLocal                   # pastikan artefak publish berhasil
./gradlew :sample-app:run                       # demo end-to-end tanpa jaringan
```

Semua langkah di atas sudah diverifikasi secara statis di repo ini (lihat
[`AUDIT-2.1.1.md`](AUDIT-2.1.1.md) (audit terbaru) dan [`AUDIT-2.1.0.md`](AUDIT-2.1.0.md)
untuk rincian apa yang bisa & belum bisa dijalankan
di lingkungan tanpa internet Maven).
