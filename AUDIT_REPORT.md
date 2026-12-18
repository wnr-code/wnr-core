# 🔍 Laporan Audit & Perbaikan `wnr-core`

**Tanggal audit:** 18 Desember 2026
**Commit awal:** `28df3f7` ("Delete build.gradle.kts")
**Lingkup:** seluruh 37 file `.kt` (4.064 baris) + struktur build + dokumentasi
**Hasil akhir:** proyek **bisa dikompilasi** (0 error), **35 unit test lulus**, sample app berjalan.

---

## 1. Ringkasan untuk Anda

Singkatnya: **library ini sebelumnya tidak bisa dipakai sama sekali.** Bukan karena satu bug kecil,
tapi karena beberapa lapis masalah:

1. **Build system hilang.** Commit terakhir justru menghapus `build.gradle.kts`, tidak ada
   `gradle-wrapper`, `settings.gradle.kts` menyertakan modul `:app` yang tidak ada, dan tidak ada
   satu pun dependensi (OkHttp, Gson, Coroutines) yang dideklarasikan. Artinya `./gradlew build`
   gagal bahkan sebelum menyentuh kode Kotlin.
2. **118 error kompilasi** di dalam kode: typo nama kelas (`WnResponse` vs `WnrResponse`),
   dua deklarasi `DownloadListener` yang bertabrakan, dua `fun main` dalam satu package,
   pemanggilan fungsi yang tidak pernah ada (`client.requestRaw`), `android.util.Log`/`org.json`
   dipakai di library yang diklaim "JVM + Android", kurung kurawal tidak tertutup, dan seterusnya.
3. **Bug fungsional yang tidak terlihat sampai dicoba**, yang paling parah:
   - fitur `suspend fun` pada interface anotasi **tidak pernah bisa berhasil** (selalu melempar
     "Return type tidak didukung");
   - anti-duplicate menyimpan fingerprint **selamanya**, sehingga request yang sama tidak bisa
     dikirim dua kali dalam satu sesi — dan **semua retry diblokir** oleh interceptor itu sendiri;
   - retry mengulang **semua** error, termasuk 401/404 yang tidak akan berubah;
   - upload progress menulis ke buffer tanpa `emit()`, jadi progres tidak realistis;
   - `Logger` membocorkan header `Authorization` ke log.
4. **Klaim dokumentasi tidak sesuai kode**: badge "build passing", klaim "mendukung KMP",
   "unit test" yang sebenarnya diletakkan di `src/main` (sehingga JUnit jadi dependensi wajib
   library), dan contoh `WnrClientBuilder.create()` padahal fungsinya bernama `build()`.

Setelah perbaikan: **118 → 0 error kompilasi**, seluruh file `.kt` berada di package yang sesuai
folder, build & test terkonfigurasi, dan klaim di README/FEATURES sudah disesuaikan dengan kondisi
nyata (termasuk daftar fitur yang **belum** ada).

---

## 2. Metodologi & bukti

| Tahap | Cara | Hasil |
|---|---|---|
| Inventarisasi | baca seluruh 37 file `.kt`, `settings.gradle.kts`, dokumen | 4.064 baris, 37 file, 0 build file |
| Kompilasi baseline | `kotlinc` 2.x (JVM) terhadap stub dependensi | **118 error** di 18 file |
| Analisis statis | pencarian pola berisiko (state global, thread-safety, blocking call, dsb) | 21 temuan fungsional |
| Perbaikan | refactor + patch per file, paket diselaraskan dengan folder | 35 file main, 0 error |
| Verifikasi unit | 5 kelas test dijalankan (43 test) | **35 lulus, 0 gagal** |
| Verifikasi end-to-end | generate model dari JSON contoh ➜ kompilasi hasilnya dengan `kotlinc` | 4 class terbentuk, kompilasi bersih |

> **Catatan jujur soal batasan verifikasi:** sandbox audit ini tidak punya akses ke Maven Central,
> sehingga OkHttp, Gson, dan kotlinx.serialization digantikan *stub* bermuka sama (signature identik)
> untuk keperluan kompilasi. Kode library sendiri 100% terkompilasi, tetapi **pemanggilan HTTP
> sungguhan** baru bisa dibuktikan di mesin Anda dengan `./gradlew :wnr-core:test`
> (8 test integrasi sudah disiapkan dengan MockWebServer, tidak dijalankan di sini).

---

## 3. Temuan & perbaikan

### A. Blocker struktural (proyek tidak bisa di-build)

| ID | Masalah | Dampak | Perbaikan |
|---|---|---|---|
| A1 | `build.gradle.kts` root & modul tidak ada (dihapus di commit terakhir) | Gradle gagal total | Ditambahkan `build.gradle.kts` root + `wnr-core/build.gradle.kts` (Kotlin JVM, `java-library`, publishing) |
| A2 | Tidak ada dependensi OkHttp/Gson/Coroutines/Serialization/Reflect | semua `import` gagal | Dideklarasikan sebagai `api`/`implementation`, plus `junit` + `mockwebserver` untuk test |
| A3 | `settings.gradle.kts` menyertakan `:app` yang tidak ada (folder sebenarnya `sample-app`) | konfigurasi Gradle gagal | Diperbaiki menjadi `:wnr-core` + `:sample-app` |
| A4 | `sample-app/.../MainActivity.kt` kosong (0 byte) | modul contoh tidak pernah bisa dikompilasi | Diganti `SampleApp.kt` yang benar-benar berjalan (demo 5 bagian) |
| A5 | Unit test (`JsonMapperTest`) diletakkan di `src/main` dan mengimpor JUnit | library menjadikan JUnit dependensi wajib; 27 error | Dipindah ke `src/test/kotlin`, JUnit jadi `testImplementation` |
| A6 | Tidak ada Gradle wrapper | `./gradlew` tidak tersedia | Didokumentasikan (`gradle wrapper --gradle-version 8.7`), karena jar wrapper tidak bisa dibuat tanpa jaringan |

### B. Error kompilasi (118 → 0)

| ID | File | Masalah | Perbaikan |
|---|---|---|---|
| B1 | `builder/WnrInvocationHandler.kt` | `WnResponse.Success/Error` (kelas tidak ada) + `client.requestRaw()` tidak pernah ada | Ditulis ulang; memakai `WnrClient.execute(Request)` yang baru |
| B2 | `core/CircuitBreaker.kt`, `core/RetryManager.kt`, `core/WnrCallAdapter.kt` | typo `WnResponse` (5 + 7 + 4 tempat) | diganti `WnrResponse` |
| B3 | `core/DownloadHelper.kt` + `core/DownloadListener.kt` | **dua** deklarasi `interface DownloadListener` berbeda | dipertahankan satu (versi lengkap dengan `onStart`/`onFinished`) |
| B4 | `core/WnrCoreConfig.kt` | `WnrClient` memakai `uploadTimeoutSeconds` / `downloadTimeoutSeconds` yang tidak ada | properti timeout ditambahkan (`connect`/`upload`/`download`) |
| B5 | `core/Logger.kt` | `android.util.Log` + `org.json` di library "JVM+Android" | diganti sink log sendiri + Gson pretty print; `Logger.setSink{}` untuk Logcat |
| B6 | `tools/WnrLogReader.kt` + `tools/WnrModelGenCli.kt` | dua `fun main` top-level di package `com.wnr.tools` → conflicting overloads | keduanya jadi `object` dengan `@JvmStatic fun main` |
| B7 | `tools/WnrModelGenCli.kt` | mengimpor `kotlinx.cli` yang tidak pernah dideklarasikan | parsing argumen manual, tanpa dependensi baru |
| B8 | `tools/AiEnhancedProcessor.kt` | `org.json` (Android-only) | diganti Gson (14 error hilang) |
| B9 | `tools/AutoModelGenerator.kt` | kurung kurawal `main()` tidak tertutup; `WnrBanner` tanpa import; package `tools` tapi file di `core/` | ditulis ulang + file dipindah ke `tools/` |
| B10 | `core/JsonParser.kt`, `JsonValidator.kt`, `KotlinxJsonParser.kt` | `private val` diakses dari `public inline fun` (dilarang Kotlin) | `@PublishedApi internal` |
| B11 | `core/WnrResponse.kt` | `fun getThrowable()` bentrok JVM dengan getter `Error.throwable` | diganti `throwableOrNull()` |
| B12 | `builder/WnrClientBuilder.kt` | `public inline fun` memanggil `private fun` | validasi jadi fungsi publik non-inline |
| B13 | `core/WnrResponseExt.kt` | `WnrResponse.Error` invariant → tipe `WnrResponse<Any?>` tidak cocok dengan `<T>` | cast eksplisit terpusat (`asError()`) |
| B14 | `core/RecursiveModelGenerator.kt` | `JsonPrimitive` tidak di-import (package salah) | file dipindah ke `tools/`, mesin generate disatukan |
| B15 | `WnrServiceGenerator.kt` | package `com.wnr.builder` tapi file di folder `core/` | dipindah ke `builder/`, isinya mendelegasikan ke `WnrClientBuilder` |

### C. Bug fungsional (yang paling berdampak)

| ID | Masalah | Bukti / dampak | Perbaikan |
|---|---|---|---|
| **C1** | `suspend fun` pada interface anotasi selalu gagal | tipe return JVM `Object` → adapter melempar "Return type tidak didukung"; juga tidak ada resume `Continuation` | `WnrInvocationHandler` mendeteksi `suspend`, menjalankan di `Dispatchers.IO`, me-*resume* continuation, mengembalikan `COROUTINE_SUSPENDED` |
| **C2** | Response tidak diparse ke tipe generik | `WnrResponse<List<User>>` selalu berisi `String` → `ClassCastException` di pemakai | `WnrCallAdapter` membaca tipe generik via refleksi lalu mem-parse dengan Gson |
| **C3** | Anti-duplicate permanen | fingerprint disimpan sebelum request & tak pernah kedaluwarsa: request yang sama tidak bisa dikirim dua kali; **retry selalu diblokir** | jendela waktu `duplicateWindowMs`, disimpan setelah sukses, retry memakai tag `RetryMarker` agar dilewatkan |
| **C4** | Retry mengulang semua error | 401/404 diulang 3x (lambat + boros kuota) | `isTransientFailure`: hanya `-1`, 408, 429, 5xx (bisa dimatikan lewat `retryOnlyTransientErrors`) + jitter |
| **C5** | Circuit breaker tidak thread-safe | `isOpen`/`lastFailureTime` plain field; status bisa "nyangkut" | `AtomicBoolean`/`AtomicLong`/`AtomicInteger` |
| **C6** | Upload progress tidak mengirim byte | menulis ke `sink.buffer` tanpa `emit()`, progress melompat | pola resmi: `source.read(buffer)` → `sink.write` → `flush()`, callback hanya saat % berubah |
| **C7** | Download: persen negatif & file rusak tertinggal | `contentLength()` bisa `-1` → pembagian negatif; file parsial tetap ada; `onStart`/`onFinished` tak pernah dipanggil | `percentOf()` aman, file parsial dihapus, lifecycle lengkap, `Call` bisa dibatalkan |
| **C8** | `@Path` dan `@Headers` diabaikan; `@Body` memakai `toString()` | body terkirim bukan JSON | path parameter, static header, dan serialisasi JSON benar (`@Field` + `@FormUrlEncoded` juga didukung) |
| **C9** | Klien dibuat ulang tiap request di proxy | satu `OkHttpClient` + connection pool baru per request | klien dibuat sekali per service (lazy) |
| **C10** | `JsonValidator.isValidModel` terlalu longgar | `{}` dianggap valid untuk data class wajib apa pun; `isValidJson("")` = `true` | validasi refleksi: field wajib, nullable, tipe primitif, nested & list |
| **C11** | Generator model menulis file dari dalam `inferType()` | file ganda, nama class tidak konsisten, keyword Kotlin tidak di-escape, class bentrok | satu mesin generate (`ModelGeneratorTools`) dengan dedupe nama, escape keyword, mode Gson/Kotlinx, output bisa dikompilasi |
| **C12** | `wrn-client` tidak menutup `Response` | kebocoran koneksi pada setiap request | `response.use { }` di semua jalur |

### D. Keamanan & kualitas

| ID | Masalah | Perbaikan |
|---|---|---|
| D1 | `Logger` mencetak header `Authorization`/`Cookie` apa adanya | redaksi otomatis (`redactSensitiveHeaders`, default aktif) |
| D2 | `enableLogging = true` secara default | default `false` (produksi aman), log bisa diaktifkan per client |
| D3 | `TokenAuthInterceptor` memakai `addHeader` | `header()` + tidak menimpa header manual + normalisasi `Bearer` |
| D4 | `WnrRequest` menyisipkan header default dua kali (client + builder) | header default hanya di client; builder bersih |
| D5 | `WnrClient.Builder` menerima base URL tanpa skema | validasi `http(s)://` + normalisasi `/` ganda |
| D6 | `ValidationLogger` memakai `SimpleDateFormat` (tidak thread-safe) | `java.time` + sinkronisasi tulis |
| D7 | State global tak terlindungi (`RequestHistoryTracker.size()`, `FingerprintDatabase`) | semua akses disinkronkan, cache dipangkas otomatis |

---

## 4. Contoh before / after (yang paling penting)

### C1 — `suspend fun` pada interface anotasi

**Sebelum** (selalu gagal saat dipanggil):

```kotlin
val returnType: KClass<*> = method.returnType.kotlin       // suspend → java.lang.Object
return WnrCallAdapter.adaptCall(returnType) { ... }        // → IllegalArgumentException
```

**Sesudah:**

```kotlin
val isSuspend = function.isSuspend || method.parameterTypes.lastOrNull() == Continuation::class.java
val continuation = if (isSuspend) allArgs.last() as Continuation<Any?> else null
...
continuation != null -> {
    scope.launch {
        val typed = executeTyped(request, payloadType, retryManager)
        runCatching { continuation.resume(typed) }
    }
    COROUTINE_SUSPENDED
}
```

### C3 — anti-duplicate request

**Sebelum:** fingerprint diperiksa & disimpan tanpa waktu kedaluwarsa, dan retry akan
memakai fingerprint yang sama → `IOException("duplikat")` walaupun itu retry resmi.

**Sesudah:** jendela waktu + simpan setelah sukses + bypass untuk retry:

```kotlin
if (request.tag(WnrClient.RetryMarker::class.java) != null) return chain.proceed(request)

val fingerprint = RequestFingerprint.from(request)
if (isDuplicate(fingerprint)) throw IOException("duplikat")

val response = chain.proceed(request)
if (response.isSuccessful) save(fingerprint)   // hanya bila benar-benar terkirim
return response
```

### C10 — validator

**Sebelum:** `JsonValidator.isValidModel<User>("{}")` → `true` (Gson tidak mewajibkan apa pun).

**Sesudah:**

```
❌ root.id: field wajib tidak ada di JSON
❌ root.name: field wajib tidak ada di JSON
❌ root.email: harus String
```

(audiens bisa melihat *field mana* yang salah, bukan hanya `false`)


---

## 5. Bukti verifikasi

### Kompilasi

```
$ kotlinc <seluruh src/main + src/test + sample-app>
BASELINE : 118 error
SEKARANG : 0 error  (163 class library, 204 class termasuk test & sample)
```

### Unit test (dijalankan)

```
▶ WnrResponseTest      (5 test)
▶ RetryManagerTest     (6 test)
▶ RequestTrackingTest  (7 test)
▶ WnrRequestTest       (6 test)
▶ ModelGeneratorToolsTest (11 test)
HASIL: 35 lulus, 0 gagal
```

### Integrasi (ditulis, perlu dependensi nyata)

`WnrClientTest` (8 test, MockWebServer): GET sukses, 404 → `WnrResponse.Error`,
POST body JSON, header default, kegagalan koneksi → kode `-1`, **suspend proxy**, blocking proxy, `Flow`.

### End-to-end generator

JSON contoh → `AutoModelGenerator` → hasil dikompilasi dengan `kotlinc` → **4 class** terbentuk,
termasuk nested (`Address`, `Geo`), `List<Friend>`, `@SerializedName("user_name")`, dan
`val \`class\`: String` (keyword di-escape).

---

## 6. Yang **belum** dikerjakan (sengaja, agar tidak menipu)

1. **Multipart / `@Part`** — belum ada engine multipart. `@Multipart` melempar pesan jelas;
   gunakan `WnrClient.uploadFile()`.
2. **Mock engine** (`@Mockable`, `WnrCoreConfig.enableMocking`) — flag tersedia, implementasi belum.
3. **KMP / iOS** — tidak realistis: OkHttp, `javax.crypto`, dan `java.io` semuanya JVM.
   Klaim KMP di README lama sudah dihapus.
4. **Gradle wrapper** — jar wrapper tidak bisa dibuat tanpa unduhan; dokumentasi sudah menyebutkan.
5. **Test integrasi HTTP** belum dijalankan di sandbox ini (tidak ada Maven Central). Jalankan
   `./gradlew :wnr-core:test` di mesin Anda.
6. **Coverage** belum diukur (belum ada JaCoCo).

## 7. Rekomendasi lanjutan (urut prioritas)

1. Jalankan `./gradlew build` & `:wnr-core:test` di CI (GitHub Actions) — badge build baru jujur.
2. Implementasi multipart upload + `@Multipart` agar sesuai anotasi yang sudah ada.
3. Tambah `MockEngine` (interface `Call.Factory` palsu) supaya `@Mockable` berfungsi.
4. Pertimbangkan memisah `Logger` ke SPI (`WnrLogSink`) agar Logcat otomatis saat ada `android.util.Log`.
5. Tambah JaCoCo + detekt/ktlint supaya kualitas tidak regresi.

---

## 8. Daftar file yang berubah

**Ditambah:** `build.gradle.kts`, `wnr-core/build.gradle.kts`, `sample-app/build.gradle.kts`,
`sample-app/src/main/kotlin/com/sample/app/SampleApp.kt`, 7 file test, `AUDIT_REPORT.md`.

**Dihapus/ dipindah:** `JsonMapperTest.kt` (main → test), `AutoModelGenerator.kt`,
`JsonSchemaExporter.kt`, `RecursiveModelGenerator.kt`, `ValidationLogger.kt` (core → tools),
`WnrServiceGenerator.kt` (core → builder), `MainActivity.kt` (kosong).

**Ditulis ulang / diperbaiki:** `WnrClient`, `WnrRequest`, `WnrResponse`, `WnrCoreConfig`, `Logger`,
`RetryManager`, `CircuitBreaker`, `AntiDuplicateInterceptor`, `TokenAuthInterceptor`,
`RequestFingerprint`, `RequestHistoryTracker`, `FingerprintDatabase`, `UploadProgressInterceptor`,
`DownloadHelper`, `DownloadListener`, `JsonParser`, `JsonValidator`, `KotlinxJsonParser`,
`WnrCallAdapter`, `WnrResponseExt`, `WnrClientBuilder`, `WnrInvocationHandler`,
`ModelGeneratorTools`, `AutoModelGenerator`, `RecursiveModelGenerator`, `JsonSchemaExporter`,
`ValidationLogger`, `AiEnhancedProcessor`, `WnrLogReader`, `WnrModelGenCli`, `README.md`, `FEATURES.md`.

---

## Lampiran — tindak lanjut 2.0.0 (18 Desember 2026)

Audit di atas adalah kondisi **1.1.0**. Setelah itu dikerjakan rilis **2.0.0**:

| Area | Perubahan |
|---|---|
| URL | seluruh URL domain lama (44 kemunculan, 31 file) diganti `https://github.com/wnr-code` |
| Toolchain | Kotlin 1.9.24 → 2.1.0, jvmTarget 11 → 17, version catalog baru |
| Fitur baru | multipart, `@QueryMap/@FieldMap/@HeaderMap/@Url`, `JsonQuery`, `Pager`, `RequestCoalescer`, `TokenBucket`, `MockEngine`, `WnrMetrics`, `Downloader`, `JsonSchemaExporter`, `OpenApiGenerator` |
| Bug yang ditemukan saat mengerjakan 2.0.0 | query memakai `+` untuk spasi (sekarang `%20`); p95 metrik salah pada sampel kecil; `@Part` diam-diam mengabaikan nilai; `MockEngine` belum pernah ada |
| Test | 35 → **50 lulus, 0 gagal**; kode terkompilasi 256 kelas, 0 error |

Catatan jujur yang tetap berlaku: `WnrClientTest` (MockWebServer) belum pernah **dijalankan**
(ditulis & ikut dikompilasi), belum ada Gradle Wrapper, belum ada coverage report, dan
library belum mendukung Kotlin Multiplatform.

---

## 🆕 Pembaruan audit — 2.3.0 (18 Desember 2026)

Audit lanjutan setelah upgrade dependensi. Tujuh defect yang sebelumnya masih terbuka
kini **diperbaiki di kode**, masing-masing dengan test regresi:

| # | Defect (dampak nyata) | Perbaikan |
|---|---|---|
| D-01 | Upload berbeda diblokir sebagai duplikat (fingerprint body streaming disamakan) | `RequestFingerprint.fromOrNull` → dedupe dilewati bila body tak terbaca |
| D-02 | Entri history duplikat menumpuk bila aplikasi hanya membaca | `prune()` juga di `exists()`/`size()`/`getAll()` |
| D-03 | `isValidJson` lenient: `{nama:"Ani"}`, `01`, `{"a":1} xyz` dianggap valid | validator ketat RFC 8259 `JsonSyntax` |
| D-04 | Validator list/map: error palsu `List<*>`, elemen salah tipe lolos | validasi per-elemen + pesan `items[0]` |
| D-05 | `?token=…` / `"password":"…"` tercetak di log | `Logger.redactUrl` / `Logger.redactJson` |
| D-06 | Timeout `DownloadHelper` beku setelah pemakaian pertama | cache client berbasis config + `invalidateClient()` |
| D-07 | Upload `flush()` tiap 8 KB | flush sekali di akhir |

Bukti lengkap (matriks dependensi, tabel test, dan batasan verifikasi):
**[`docs/AUDIT-2.3.0.md`](docs/AUDIT-2.3.0.md)**.

Status eksekusi: **118 test lulus, 0 gagal** (14 kelas, termasuk 15 test regresi baru),
dijalankan dengan kotlinc 2.5.0 / JDK 25. `./gradlew build` dengan dependensi asli serta
JDK 27 **belum** dapat dijalankan di lingkungan audit (tanpa akses Maven Central) dan
perlu dikonfirmasi di mesin Anda.
