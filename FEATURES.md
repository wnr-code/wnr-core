# 📊 Status Fitur WNR Core 2.0.0

🔧 Versi: `2.0.0` · Diperbarui: 18 Desember 2026
Legenda: ✅ berfungsi & teruji · 🟡 berfungsi dengan catatan · ❌ belum ada

---

## 1. Transport HTTP

| Fitur | Status | Kelas | Catatan |
|---|---|---|---|
| GET/POST/PUT/PATCH/DELETE | ✅ | `WnrClient` | timeout & logging bawaan |
| Query string (di-encode RFC 3986) | ✅ | `WnrClient.urlFor` | teruji (spasi → `%20`) |
| Header default + User-Agent | ✅ | `WnrCoreConfig`, `WnrClient` | userAgent `wnr-core/2.0.0` |
| HTTP cache disk | ✅ | `Builder.cache()` | bergantung header server |
| Batas laju (token bucket) | ✅ | `TokenBucket`, `RateLimitInterceptor` | clock bisa di-inject untuk test |
| Gabung request identik | ✅ | `RequestCoalescer`, `getCoalesced()` | 5 pemanggil → 1 request (teruji) |
| Timeout total per call | ✅ | `WnrCoreConfig.callTimeoutSeconds` | 0 = tanpa batas |
| `close()` / shutdown | ✅ | `WnrClient.close()` | dispatcher + pool + cache |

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
| `@Streaming` respons besar | ❌ | gunakan `Downloader` |
| CallAdapter/ConverterFactory pluggable | ❌ | — |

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
| Retry dari header `Retry-After` | ❌ | kandidat 2.1 |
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
| Kotlin 2.1.x, JVM target 17 | ✅ |
| Version catalog (`gradle/libs.versions.toml`) | ✅ |
| Maven publish + sources/javadoc jar | ✅ |
| Android (API 21+, desugaring) | 🟡 | belum diuji di device pada ronde ini |
| Kotlin Multiplatform | ❌ |
| Gradle Wrapper di repo | ❌ |

---

## Ringkasan angka

- Kelas terkompilasi: **257** (library + test + sample)
- Unit test: **50 lulus, 0 gagal** (6 kelas)
- Test integrasi MockWebServer: **8 ditulis & terkompilasi, belum dijalankan** di environment ini
- Error kompilasi: **0** (baseline sebelum audit: 118)

Cara memverifikasi sendiri: lihat bagian **Verifikasi** di [`README.md`](README.md) dan
[`AUDIT_REPORT.md`](AUDIT_REPORT.md).
