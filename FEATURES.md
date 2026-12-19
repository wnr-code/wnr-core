# 📊 Status Fitur WNR Core 2.3.3

🔧 Versi: `2.3.3` · Diperbarui: 19 Desember 2026
Legenda: ✅ berfungsi & teruji · 🟡 berfungsi dengan catatan · ❌ belum ada

> **2.3.1**: audit **fungsional** — 26 perilaku salah diperbaiki (F-01…F-30) dan dikunci
> dengan 25 test baru. **CI GitHub Actions** membuktikan build nyata: **151 test lulus, 0 gagal**
> (17 kelas) di JDK **17/21/25/27** dengan dependensi asli. Tidak ada API publik yang dihapus.
> Rincian sebelum/sesudah + batasan: [`docs/AUDIT-FUNGSIONAL.md`](docs/AUDIT-FUNGSIONAL.md).
> Dependensi (OkHttp **5.5.1**, Gson **2.15.0**, coroutines **1.11.0**): [`docs/AUDIT-2.3.0.md`](docs/AUDIT-2.3.0.md).

---

## 1. Transport HTTP

| Fitur | Status | Kelas | Catatan |
|---|---|---|---|
| GET/POST/PUT/PATCH/DELETE | ✅ | `WnrClient` | timeout & logging bawaan |
| Query string (di-encode RFC 3986) | ✅ | `WnrClient.urlFor` | teruji (spasi → `%20`) |
| Header default + User-Agent | ✅ | `WnrCoreConfig`, `WnrClient` | userAgent `wnr-core/2.3.1`, tidak menimpa UA pemanggil |
| HTTP cache disk | ✅ | `Builder.cache()` | bergantung header server |
| Batas laju (token bucket) | ✅ | `TokenBucket`, `RateLimitInterceptor` | `tryAcquireWaiting` + `rejectedRequests()`; clock bisa di-inject; **ada test** sejak 2.3.0 |
| Gabung request identik | ✅ | `RequestCoalescer`, `getCoalesced()` | klaim slot atomik; 24 pemanggil paralel → 1 request (400 putaran, 0 dobel) |
| Timeout total per call | ✅ | `WnrCoreConfig.callTimeoutSeconds` | 0 = tanpa batas |
| `close()` / shutdown | ✅ | `WnrClient.close()` | dispatcher + pool + cache |
| Streaming body (`@Streaming`) | 🟡 | `executeStreaming`, `StreamedResponse` | kode + jalur error teruji; sukses belum diuji server nyata |
| Konverter JSON yang bisa diganti | ✅ | `WnrConverter`, `GsonConverter` | diuji: konverter kustom benar-benar dipakai |
| Payload model untuk `suspend` | ✅ | `WnrCallAdapter.payloadTypeOf` | **diperbaiki di 2.1.1** (dulu String mentah) |
| Circuit breaker hanya untuk error transien | ✅ | `CircuitBreaker`, `RetryManager.isTransientFailure` | **diperbaiki di 2.1.1** (4xx tidak membuka breaker) |

## 2. API beranotasi

| Fitur | Status | Catatan |
|---|---|---|
| `@GET @POST @PUT @DELETE @PATCH` | ✅ | path dengan `{placeholder}` |
| `@Path @Query @QueryMap @Header @HeaderMap @Headers @Body @Field @FieldMap` | ✅ | header/query/body dinamis |
| `@Multipart` + `@Part` | ✅ | File, ByteArray, RequestBody, String, objek→JSON |
| `@FormUrlEncoded` | ✅ | form-urlencoded |
| `@Url` | ✅ | override path dari parameter |
| `@RetryPolicy` | ✅ | override retry per fungsi |
| `@Mockable` | ✅ | dipakai `MockEngine` saat mocking aktif |
| `suspend`, `Flow`, blocking | ✅ | dipilih otomatis dari signature |
| Pesan error saat parameter tanpa anotasi | ✅ | menyebut anotasi yang harus dipakai |
| `@Streaming` respons besar | 🟡 | ada (`StreamedResponse`), belum ada test integrasi |
| Konverter/ConverterFactory pluggable | ✅ | `WnrConverter` (1 konverter global) |
| CallAdapter berlapis (Rx/Flow/custom) | ❌ | Flow & suspend sudah ada |

## 3. Hasil & komposisi (`WnrResponse`)

| Fitur | Status |
|---|---|
| `Success` / `Error` / `Loading` | ✅ |
| `map`, `flatMap`, `recover`, `mapError`, `peek`, `zip` | ✅ |
| `getOrNull`, `getOrElse`, `getOrThrow`, `toResult` | ✅ |
| `throwableOrNull()` (pengganti `getThrowable`) | ✅ |
| `fold`, `onSuccess`, `onError`, `asFlow` (extension) | ✅ |

## 4. Ketahanan

| Fitur | Status | Catatan |
|---|---|---|
| Retry backoff eksponensial + jitter | ✅ | 4xx tidak di-retry kecuali 408/429 |
| Circuit breaker | ✅ | `forceReset()` tersedia |
| Anti double-submit | ✅ | `AntiDuplicateInterceptor` (opsional) |
| Retry dari header `Retry-After` (detik & tanggal HTTP) | ✅ | diuji parser + perilaku retry |
| Retry budget global | ❌ | — |

## 5. File

| Fitur | Status | Catatan |
|---|---|---|
| Upload dengan progress | ✅ | `uploadFile` + `ProgressListener` |
| Upload multipart | ✅ | lewat anotasi `@Multipart`/`@Part` |
| Download callback + cancel | ✅ | `WnrClient.download` |
| Download resume (HTTP Range) | ✅ | `Downloader` + file `.part` |
| Verifikasi SHA-256 | ✅ | teruji dengan nilai hash nyata |
| Download paralel terkelola | 🟡 | bisa, tapi belum ada helper khusus |

## 6. JSON

| Fitur | Status | Kelas |
|---|---|---|
| Parse model / List / Map | ✅ | `JsonParser` (Gson) |
| Parse via kotlinx.serialization | 🟡 | `KotlinxJsonParser` (butuh plugin di modul pemakai) |
| Validasi JSON ↔ model + laporan | ✅ | `JsonValidator` |
| Ambil nilai via path (`a.b[0].c`) | ✅ | `JsonQuery` |
| JSON Schema draft-07 dari class | ✅ | `JsonSchemaExporter` |
| Pretty-print | ❌ | pakai `GsonBuilder` milik pemakai |

## 7. Generator kode & dokumentasi

| Fitur | Status | Catatan |
|---|---|---|
| JSON → `data class` (nested, list) | ✅ | `ModelGeneratorTools`, `AutoModelGenerator` |
| Union array (bentuk berbeda) | ✅ | field yang hilang jadi nullable (teruji) |
| `@SerializedName` / `@SerialName` | ✅ | mode GSON / KOTLINX |
| Escape keyword Kotlin | ✅ | backtick |
| CLI generator | ✅ | `WnrModelGenCli` |
| OpenAPI 3.0.3 dari interface | ✅ | `OpenApiGenerator.generate()` (teruji) |
| Markdown dari interface | ✅ | `OpenApiGenerator.markdown()` |
| Markdown dari anotasi AI | ✅ | `AutoMarkdownDocGenerator` |
| Plugin Gradle generate-on-build | ❌ | kandidat 2.1 |

## 8. Testing & observability

| Fitur | Status | Catatan |
|---|---|---|
| Mock engine + rekaman request | ✅ | `MockEngine` (teruji) |
| Interceptor mock untuk client sendiri | ✅ | `MockEngine.interceptor()` |
| Metrik (count, avg, p95, per-endpoint) | ✅ | `WnrMetrics` (teruji) |
| Normalisasi path (`/users/123` → `/users/{id}`) | ✅ | teruji |
| Logging + redaksi header sensitif | ✅ | `Logger` |
| Log ke file | 🟡 | `enableLogToFile` (config) |
| Trace/OpenTelemetry ekspor | ❌ | — |
| CI GitHub Actions (build + test JDK 17–27) | ✅ | `.github/workflows/ci.yml` |
| Integration test ke API sungguhan | ✅ | `LiveApiTest` 8 test + `:sample-app:liveDemo` (`docs/LIVE-API.md`) |
| Rilis otomatis dari tag | ✅ | `.github/workflows/release.yml` |
| Coverage (JaCoCo) | ❌ | — |

## 9. Paginasi

| Fitur | Status |
|---|---|
| Ambil satu halaman | ✅ |
| Aliran halaman (`Flow`) dengan batas | ✅ |
| Kumpulkan semua item | ✅ |
| Berhenti otomatis saat kosong/`hasMore=false` | ✅ |

## 10. Platform & build

| Hal | Status |
|---|---|
| Kotlin **2.5.0**, JVM target dari `wnr.jvmTarget` | ✅ |
| Version catalog (`gradle/libs.versions.toml`) | ✅ |
| **SDK modular**: `wnr-annotations` / `wnr-core` / `wnr-tools` | ✅ | kompilasi terpisah 0 error |
| Gradle Wrapper 9.9.4 (`./gradlew`) | ✅ | jar resmi dari tag `gradle/gradle v9.9.4`; JDK 27 butuh ≥ 9.8.0 |
| Maven publish + sources/javadoc jar | ✅ | `publishToMavenLocal` |
| Android Studio / IntelliJ IDEA | ✅ | panduan: `docs/INTEGRASI-IDE.md` |
| Android (API 21+, desugaring) | 🟡 | belum diuji di device pada ronde ini |
| Kotlin Multiplatform | ❌ |
| GitHub Packages (publish otomatis saat Release) | ✅ | `publish.yml` + `publishing.repositories` |
| Bukti artefak dipakai proyek lain | ✅ | job CI `konsumen` (proyek Gradle terpisah) |
| Maven Central (signing + Sonatype) | ❌ | baru JitPack + GitHub Packages + mavenLocal |
| JaCoCo coverage | ❌ |

---

## Ringkasan angka

- Kelas terkompilasi: **355** (annotations 76 · core 119 · tools 24 · test 129 · sample 7)
- Unit test lokal (sandbox, stub dependensi): **143 lulus, 0 gagal** (16 kelas)
- Unit test di **CI** (jar asli + MockWebServer): **151 lulus, 0 gagal** (17 kelas)
- Integration test ke **API publik nyata**: **8 lulus, 0 gagal** (+ demo 5 bagian)
- Build CI: `./gradlew build` **hijau** di JDK 17, 21, 25, dan 27
- Test integrasi MockWebServer: **8 lulus** di CI (sebelumnya belum pernah dijalankan)
- Error kompilasi: **0** (baseline sebelum audit: 118)
- Akses `internal` lintas modul: **0** · kelas duplikat: **0**

Cara memverifikasi sendiri: lihat **Verifikasi** di [`README.md`](README.md),
audit rilis ini di [`docs/AUDIT-FUNGSIONAL.md`](docs/AUDIT-FUNGSIONAL.md), audit dependensi di
[`docs/AUDIT-2.3.0.md`](docs/AUDIT-2.3.0.md), riwayat fitur tiap versi di
[`docs/VERSI-FITUR.md`](docs/VERSI-FITUR.md), dan audit besar 1.1.0 di [`AUDIT_REPORT.md`](AUDIT_REPORT.md).
