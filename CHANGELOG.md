# Changelog

Semua perubahan penting pada proyek ini didokumentasikan di file ini.
Format mengikuti [Keep a Changelog](https://keepachangelog.com/id/1.1.0/) dan
[Semantic Versioning](https://semver.org/lang/id/).

---

## [2.1.0] — 2026-12-18

Rilis "SDK modular yang siap dipakai dari IDE".

### Ditambahkan

**Modularisasi**
- Modul baru `:wnr-annotations` (76 class anotasi, tanpa dependensi) dan `:wnr-tools`
  (23 class generator/CLI). Urutan dependensi: `annotations → core → tools → sample`.
- Setiap modul punya `build.gradle.kts` sendiri dengan `maven-publish`.

**Gradle & IDE**
- Gradle Wrapper resmi (`gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar`,
  properties 8.11.1) — repo bisa langsung dibuka & di-build dari Android Studio / IntelliJ IDEA.
- `gradle.properties` (jvmargs, parallel, caching, code style) ikut di-commit.
- `docs/INTEGRASI-IDE.md`: langkah Android Studio, IntelliJ, backend Kotlin, Maven,
  termasuk `minSdk 21` + core library desugaring dan tabel troubleshooting.

**Ketahanan**
- `Retry-After` (RFC 7231): `RetryManager.parseRetryAfter()` mendukung format detik dan
  tanggal HTTP; `WnrResponse.Error.retryAfterMs` diisi dari header dan diprioritaskan
  `RetryManager` (dibatasi 60 detik).

**Ekstensibilitas**
- SPI `WnrConverter` + `GsonConverter` (default) + `RecordingConverter` (test) melalui
  `WnrCoreConfig.converter` — bisa diganti Moshi/Jackson.

**Streaming**
- `@Streaming` akhirnya berfungsi: `WnrClient.executeStreaming()` → `WnrResponse<StreamedResponse>`
  (`inputStream`, `contentType`, `contentLength`, `header()`, `readText()`, `close()`).
  Tipe kembalian yang salah → `Error(-2)` dengan pesan jelas, bukan `ClassCastException`.

### Diubah
- `JsonSchemaExporter` dipisah jelas: `exportToSwaggerSchema()` (JSON contoh → OpenAPI) dan
  `schemaForClass()/exportClassJson()` (data class → JSON Schema draft-07). Duplikat di
  `com.wnr.core` dihapus.
- Versi naik ke `2.1.0` (build, `WnrCoreConfig.VERSION`, dokumentasi).
- `.gitignore`: `gradle.properties` tidak lagi diabaikan.

### Diperbaiki (temuan audit)
- Test `wnr-core` mengimpor `wnr-tools` (pelanggaran batas modul) → dipindah ke `wnr-tools`.
- `.gitattributes` sempat tertimpa → dikembalikan + ditambah aturan wrapper.
- Klaim dokumentasi yang tidak akurat (versi, koordinat, "belum diimplementasikan") dibersihkan.

### Test
- **66 unit test lulus, 0 gagal** (9 kelas; sebelumnya 50).
- Audit modular: 6 langkah kompilasi terpisah (annotations, core, tools, test core, test tools,
  sample) → 0 error, 272 class. Rincian: [`docs/AUDIT-2.1.0.md`](docs/AUDIT-2.1.0.md).

---

## [2.0.0] — 2026-12-18

Rilis besar: fitur profesional untuk kebutuhan produksi + toolchain modern.

### Ditambahkan

**Transport & API**
- `@Multipart` + `@Part` benar-benar berfungsi (File, `ByteArray`, `RequestBody`, `String`, objek → JSON part).
- Anotasi baru: `@QueryMap`, `@FieldMap`, `@HeaderMap`, `@Url`, `@Idempotent`.
- `WnrClient.Builder.cache(dir, maxBytes)` — HTTP cache OkHttp.
- `WnrClient.Builder.rateLimit(rps, burst)` — pembatas laju ringkas.
- `WnrCoreConfig.callTimeoutSeconds` dan `WnrCoreConfig.userAgent`.
- `WnrClient.getCoalesced()` + `RequestCoalescer`: request identik bersamaan → satu panggilan.
- `WnrClient.close()` dan `client.coalescedJoins()`.
- Query value di-encode sesuai RFC 3986 (spasi → `%20`, bukan `+`).

**Ketahanan**
- `TokenBucket` (clock bisa di-inject) dan `RateLimitInterceptor` (dengan `maxWaitMs`).

**File**
- `Downloader` + `DownloadOptions` + `DownloadResult`: resume via HTTP Range, verifikasi SHA-256,
  file `.part`, cleanup otomatis.
- `Downloader.sha256(file)` / `sha256(bytes)`.

**JSON**
- `JsonQuery`: akses nilai via path (`data.items[0].id`) tanpa membuat model.
- `JsonSchemaExporter`: JSON Schema draft-07 dari `data class` (nullable, list, map, enum).
- `ModelGeneratorTools.Options.mergeArrayElements` + `JsonSampleMerger`: array dengan bentuk
  berbeda digabung menjadi satu class union; field yang tidak selalu ada menjadi nullable.

**Paginasi**
- `Page<T>` dan `Pager<T>` (`page()`, `pages()` sebagai `Flow`, `all()`).

**Testing**
- `MockEngine` (+ `MockRule`, `RecordedCall`): `@Mockable` dan `WnrCoreConfig.enableMocking`
  kini benar-benar bekerja. Termasuk `MockEngine.interceptor()` dan `takeRequests()`.

**Observability**
- `WnrMetrics`: total/sukses/gagal/retry, rata-rata, p95, status code, statistik per endpoint,
  normalisasi path dinamis, `summary()` siap log.

**Dokumentasi**
- `OpenApiGenerator`: OpenAPI 3.0.3 (JSON) + Markdown langsung dari interface beranotasi.
- `docs/PANDUAN.md`: panduan lengkap Bahasa Indonesia (16 bab + cookbook).
- `CHANGELOG.md` ini.

**API `WnrResponse`**
- Member baru: `getOrElse`, `getOrThrow`, `toResult`, `map`, `flatMap`, `recover`, `mapError`,
  `peek`, `zip`.

**Build**
- Version catalog `gradle/libs.versions.toml` (satu tempat untuk semua versi).
- Kotlin 2.1.0, jvmTarget 17 (bisa diturunkan ke 11 via `-PwnrTargetJvm=11`).
- Kotlin 2.x compiler options block, `withJavadocJar()`, metadata POM (developer + SCM).
- `settings.gradle.kts`: `pluginManagement` + `dependencyResolutionManagement`.

### Diubah

- `WnrResponse.recover()` mengembalikan `WnrResponse<T>` (sebelumnya `T`).
- `WnrCoreConfig.VERSION` ditambahkan (`"2.0.0"`).
- `WnrBanner` memakai versi runtime dan URL GitHub baru.
- Semua URL domain lama (domain situs sebelumnya) diganti menjadi `https://github.com/wnr-code`.
- Nomor versi proyek: `1.1.0` → `2.0.0`.

### Diperbaiki

- Parameter tanpa anotasi pada interface API kini memberi pesan error yang menjelaskan.
- `@Part` tanpa `@Multipart` ditolak dengan pesan jelas (bukan error refleksi yang misterius).
- p95 metrik memakai pembulatan ke atas (sampel kecil tidak lagi melaporkan nilai minimum).
- Encoding query tidak lagi memakai `+` untuk spasi.

### Test

- 50 unit test lulus (sebelumnya 35), termasuk 15 test baru untuk fitur 2.0.0.
- 0 error kompilasi pada 256 kelas.

---

## [1.1.0] — 2026-12-18

### Diperbaiki
- **Proyek tidak bisa di-build**: 118 error kompilasi di 18 file → 0.
- Root `build.gradle.kts` yang hilang dibuat ulang.
- `settings.gradle.kts` menunjuk modul yang tidak ada (`:app` → `:sample-app`).
- `MainActivity.kt` kosong diganti `SampleApp.kt` yang benar-benar berjalan.
- `WnrResponseExt.parse()` tidak lagi menelan exception tanpa jejak.
- Duplikasi `isSuccess()`/`isError()` yang membingungkan dihapus.
- `RetryManager` tidak lagi me-retry error 4xx non-transient.
- `CircuitBreaker` diberi `forceReset()` dan penanganan thread yang benar.

### Ditambahkan
- `AUDIT_REPORT.md`, `README.md` baru, `FEATURES.md`.
- Test suite: `WnrResponseTest`, `RetryManagerTest`, `RequestTrackingTest`, `WnrRequestTest`,
  `ModelGeneratorToolsTest`, `WnrClientTest` (MockWebServer).
- `.gitignore` untuk output tool.

---

## [1.0.0] — 2025-04-10

Rilis awal: HTTP client, anotasi gaya Retrofit, parser JSON, generator model, retry,
circuit breaker, upload/download.
