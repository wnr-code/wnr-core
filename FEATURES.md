# 📦 Status Fitur `wnr-core`

🔧 Versi: `1.1.0` · Diperbarui: 18 Desember 2026
🧾 Dokumen ini menggantikan daftar fitur lama yang tidak sesuai kondisi kode.
Rincian bug & perbaikannya ada di [`AUDIT_REPORT.md`](AUDIT_REPORT.md).

Legenda: ✅ berfungsi & teruji · 🟡 berfungsi dengan catatan · ❌ belum diimplementasikan

---

## HTTP Client

| Fitur | Kelas | Status | Catatan |
|---|---|---|---|
| GET / POST / PUT / PATCH / DELETE | `WnrClient` | ✅ | timeout dipisah connect/read/write |
| Request builder + query encoding | `WnrRequest` | ✅ | path parameter, URL absolut |
| Interface API beranotasi | `WnrClientBuilder`, `WnrInvocationHandler` | ✅ | `suspend`, blocking, `Flow` |
| Suspend function | `WnrInvocationHandler` | ✅ | resume `Continuation`, tidak memblokir thread |
| Upload + progress | `WnrClient.uploadFile`, `ProgressRequestBody` | ✅ | `ProgressListener` |
| Download + progress | `WnrClient.download`, `DownloadHelper` | ✅ | bisa dibatalkan (`Call.cancel`) |
| Retry + backoff + jitter | `RetryManager` | ✅ | 4xx tidak di-retry |
| Circuit breaker | `CircuitBreaker` | ✅ | thread-safe, cooldown otomatis |
| Anti duplicate request | `AntiDuplicateInterceptor` | ✅ | berbasis jendela waktu |
| Token auth | `TokenAuthInterceptor` | ✅ | tidak menduplikasi header |
| Logging + redaksi header sensitif | `Logger` | ✅ | sink bisa diarahkan ke Logcat |
| Multipart form upload | – | ❌ | gunakan `WnrClient.uploadFile()` |
| Mock engine (`@Mockable`) | – | ❌ | flag config ada, engine belum |

## JSON

| Fitur | Kelas | Status | Catatan |
|---|---|---|---|
| Parse/serialize model (Gson) | `JsonParser` | ✅ | `Map`, `List`, round-trip |
| Parse/serialize model (kotlinx) | `KotlinxJsonParser` | 🟡 | butuh plugin serialization di modul pemakai |
| Validasi struktur model | `JsonValidator` | ✅ | field wajib, nullable, tipe primitif |
| Output JSON Schema / OpenAPI 3 | `JsonSchemaExporter` | ✅ | `openapi: 3.0.3` |
| Log hasil validasi ke file | `ValidationLogger` | ✅ | thread-safe |

## Generator & CLI

| Fitur | Kelas | Status | Catatan |
|---|---|---|---|
| JSON ➜ data class (satu file) | `AutoModelGenerator` | ✅ | output langsung bisa dikompilasi |
| JSON ➜ banyak file | `ModelGeneratorTools`, `RecursiveModelGenerator` | ✅ | nested, list, nama bentrok |
| Escape keyword Kotlin | `ModelGeneratorTools` | ✅ | `val \`class\`: String` |
| CLI model generator | `WnrModelGenCli` | ✅ | `-i -o -r -p`, tanpa dependensi tambahan |
| CLI log reader | `WnrLogReader` | ✅ | filter kata kunci |
| Scanner `@AiEnhanced` | `AiEnhancedProcessor` | ✅ | BASIC / DETAILED / ADVANCED (JSON) |
| Generator dokumentasi Markdown | `AutoMarkdownDocGenerator` | ✅ | dari anotasi `@AiEnhanced` |

## Lain-lain

| Fitur | Kelas | Status |
|---|---|---|
| Banner ASCII | `WnrBanner` | ✅ |
| Fingerprint request (SHA-256 / HMAC) | `RequestFingerprint` | ✅ |
| Tracker in-memory | `RequestHistoryTracker` | ✅ |
| Database fingerprint persisten | `FingerprintDatabase` | ✅ |
| Konfigurasi global | `WnrCoreConfig` | ✅ |
