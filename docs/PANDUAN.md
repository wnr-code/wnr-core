# 📘 Panduan Lengkap WNR Core 2.3.1

> Dokumen ini menjelaskan **apa itu WNR Core, untuk apa, dan bagaimana memakainya** —
> ditulis untuk pengembang yang baru pertama kali melihat library ini.

> Riwayat fitur per versi + contoh pemakaian: [`VERSI-FITUR.md`](VERSI-FITUR.md)
> Audit rilis ini: [`AUDIT-FUNGSIONAL.md`](AUDIT-FUNGSIONAL.md) (23 defect fungsional),
> audit sebelumnya: [`AUDIT-2.3.0.md`](AUDIT-2.3.0.md), [`AUDIT-2.1.1.md`](AUDIT-2.1.1.md).

> **Catatan 2.3.1 (perilaku yang kini benar).** `enableMetrics = true` cukup satu saklar;
> `WnrResponse<Unit>` pada body kosong = `Success(Unit)` sedangkan tipe model = `Error(-2)`;
> `CancellationException` tidak lagi berubah menjadi `Error`; `getCoalesced` tidak berbagi
> respons antar kredensial; `@Path`/`@Url` yang kosong ditolak dengan
> `IllegalArgumentException`; `WnrRequest` meng-encode nilai path. Semua hanya memengaruhi
> pemakaian yang sebelumnya **salah** — kode normal tidak perlu diubah.

Daftar isi:

1. [Cara berpikir tentang library ini](#1-cara-berpikir-tentang-library-ini)
2. [Konsep inti: `WnrResponse`](#2-konsep-inti-wnrresponse)
3. [HTTP client (`WnrClient`)](#3-http-client-wnrclient)
4. [API beranotasi (gaya Retrofit)](#4-api-beranotasi-gaya-retrofit)
5. [Upload, download, dan file besar](#5-upload-download-dan-file-besar)
6. [Ketahanan: retry, circuit breaker, rate limit, coalescing, cache](#6-ketahanan-retry-circuit-breaker-rate-limit-coalescing-cache)
7. [Toolkit JSON](#7-toolkit-json)
8. [Generator model dari JSON](#8-generator-model-dari-json)
9. [Generator OpenAPI & dokumentasi](#9-generator-openapi--dokumentasi)
10. [Paginasi](#10-paginasi)
11. [Mock & pengujian](#11-mock--pengujian)
12. [Metrik & logging](#12-metrik--logging)
13. [Konfigurasi global](#13-konfigurasi-global)
14. [Resep siap pakai (cookbook)](#14-resep-siap-pakai-cookbook)
15. [Pola arsitektur yang disarankan](#15-pola-arsitektur-yang-disarankan)
16. [Batasan & roadmap](#16-batasan--roadmap)

---

## 1. Cara berpikir tentang library ini

Bayangkan anda membangun aplikasi yang bicara dengan REST API. Yang biasanya anda butuhkan:

```
UI  →  ViewModel  →  Repository  →  [ LAPISAN NETWORK ]  →  Server
                                          ↑
                              inilah yang diisi oleh WNR Core
```

WNR Core mengisi lapisan itu dengan:

- **Transport** — OkHttp dibungkus jadi `WnrClient` (timeout, log, cache, retry).
- **Kontrak** — interface Kotlin beranotasi (`@GET`, `@POST`, …) yang otomatis jadi implementasi.
- **Hasil** — `WnrResponse<T>` yang selalu punya tiga kemungkinan jelas: sukses, error, loading.
- **Alat bantu** — generator model, generator OpenAPI, validator JSON, mock, metrik.

### Struktur SDK (sejak 2.1.0)

```
wnr-annotations  ←  wnr-core  ←  wnr-tools  ←  sample-app
```

| Modul | Isi | Catatan |
|---|---|---|
| `wnr-annotations` | anotasi `@GET`, `@POST`, `@Query`, `@Part`, `@Streaming`, … | nol dependensi, cocok untuk modul kontrak |
| `wnr-core` | `WnrClient`, `WnrResponse`, JSON, paginasi, mock, metrik, `Downloader` | dipakai 99% kasus |
| `wnr-tools` | generator model, OpenAPI, Markdown, CLI | hanya untuk build/dev, jangan masuk APK |
| `sample-app` | demo | referensi |

Karena itu WNR Core **bukan framework**. Ia tidak mengatur lifecycle aplikasi, tidak memaksa
DI framework tertentu, dan tidak membawa Android SDK. Semua kelasnya bisa dipakai dari:
aplikasi Android, backend Ktor/Spring, aplikasi desktop Compose, atau skrip CLI.

---

## 2. Konsep inti: `WnrResponse`

Semua operasi mengembalikan satu tipe:

```kotlin
sealed class WnrResponse<out T> {
    data class Success<T>(val data: T) : WnrResponse<T>()
    data class Error<T>(val code: Int, val message: String, val throwable: Throwable? = null) : WnrResponse<T>()
    object Loading : WnrResponse<Nothing>()
}
```

### Kode error yang dipakai

| `code` | Arti |
|---|---|
| `200..299` | (tidak pernah muncul sebagai Error) sukses |
| `400..499`, `500..599` | status HTTP asli dari server |
| `-1` | koneksi gagal / exception jaringan |
| `-2` | gagal parsing JSON ke model |
| `-999` | ditolak circuit breaker (server sedang dianggap mati) |

### Operasi yang tersedia (2.0.0)

```kotlin
val res: WnrResponse<User> = repo.getUser(7)

res.isSuccess()                  // boolean
res.getOrNull()                  // User?
res.getOrElse(defaultUser)       // User
res.getOrThrow()                 // User atau exception
res.toResult()                   // Result<User> standar Kotlin
res.throwableOrNull()            // Throwable? (dulu getThrowable())

res.map { it.name }                          // WnrResponse<String>
res.flatMap { user -> repo.loadDetail(user.id) }  // rantai request
res.recover { code, msg -> cachedUser }      // nilai cadangan saat error
res.mapError { code, msg -> code to "Maaf, coba lagi" } // pesan ramah user
res.peek { analytics.log(it) }               // efek samping, state tetap
res.zip(otherResponse)                       // WnrResponse<Pair<T,R>>
```

### Memakai di UI (Compose / ViewModel)

```kotlin
class UserViewModel(private val repo: UserRepository) : ViewModel() {
    private val _state = MutableStateFlow<WnrResponse<User>>(WnrResponse.Loading)
    val state: StateFlow<WnrResponse<User>> = _state

    fun load(id: Long) = viewModelScope.launch {
        _state.value = WnrResponse.Loading
        _state.value = repo.getUser(id)
    }
}
```

```kotlin
val state by vm.state.collectAsState()
when (val s = state) {
    is WnrResponse.Success -> Text(s.data.name)
    is WnrResponse.Error   -> ErrorBox(message = s.message, retry = { vm.load(7) })
    WnrResponse.Loading    -> CircularProgressIndicator()
}
```

Karena `when` pada `sealed class` bersifat **exhaustive**, compiler akan menegur anda bila ada
kondisi yang belum ditangani — sumber bug UI yang paling umum bisa dihilangkan.

---

## 3. HTTP client (`WnrClient`)

### Membuat client

```kotlin
val client = WnrClient.Builder()
    .baseUrl("https://api.example.com/v1")   // wajib, harus http:// atau https://
    .enableLogging(BuildConfig.DEBUG)        // log request/response
    .cache(File(cacheDir, "http"), 20L * 1024 * 1024)  // HTTP cache 20 MB (opsional)
    .rateLimit(requestsPerSecond = 10)       // opsional: token bucket
    .addInterceptor(myInterceptor)           // interceptor OkHttp bebas
    .build()
```

### Operasi dasar

```kotlin
client.get("/users")
client.get("/users", mapOf("page" to "2", "q" to "ani budi"))  // query di-encode otomatis
client.post("/users", """{"name":"Ani"}""")
client.put("/users/7", """{"name":"Ani Baru"}""")
client.patch("/users/7", """{"aktif":true}""")
client.delete("/users/7")
client.getCoalesced("/profile")   // request identik bersamaan → satu panggilan
```

Semua fungsi mengembalikan `WnrResponse<String>` (body mentah) — parsing ke model dilakukan
`JsonParser` atau otomatis lewat interface beranotasi.

### Yang otomatis ditangani

| Hal | Perilaku |
|---|---|
| Base URL | garis miring ganda/berlebih dirapikan |
| Query | di-encode RFC 3986 (spasi → `%20`) |
| Header default | dari `WnrCoreConfig.defaultHeaders` |
| User-Agent | `wnr-core/2.0.0` (bisa diubah) |
| Timeout | connect / read / write / call sesuai config |
| Retry | otomatis untuk error sementara (lihat bagian 6) |
| Logging | header sensitif diredaksi (`Authorization`, `Cookie`, …) |
| Mock | bila `enableMocking = true`, `MockEngine` dijawab lebih dulu |
| Metrik | otomatis bila `enableMetrics = true` |

### Menutup client

```kotlin
client.close()   // matikan dispatcher + koneksi + cache
```

Untuk Android, buat client sekali (singleton/di DI) dan pakai ulang — membuat client baru
per request akan menghabiskan koneksi & memori.

---

## 4. API beranotasi (gaya Retrofit)

Anda cukup menulis **interface**. WNR Core membuat implementasinya lewat dynamic proxy.

```kotlin
interface GithubApi {

    @GET("/users/{user}/repos")
    suspend fun repos(
        @Path("user") user: String,
        @Query("page") page: Int = 1,
        @QueryMap filters: Map<String, String> = emptyMap()
    ): WnrResponse<List<Repo>>

    @POST("/login")
    @FormUrlEncoded
    suspend fun login(
        @Field("email") email: String,
        @FieldMap extra: Map<String, String>
    ): WnrResponse<Token>

    @Multipart
    @POST("/avatar")
    suspend fun uploadAvatar(@Part("file") file: File): WnrResponse<Avatar>

    @GET("/me")
    fun meFlow(): Flow<WnrResponse<Me>>          // versi Flow
}

val api = WnrClientBuilder.build<GithubApi>("https://api.github.com")
```

### Tiga gaya pemanggilan yang didukung

| Bentuk fungsi | Cara eksekusi |
|---|---|
| `suspend fun f(): WnrResponse<T>` | coroutine, non-blocking |
| `fun f(): Flow<WnrResponse<T>>` | `Flow` satu emisi (bisa dikombinasikan operator Flow) |
| `fun f(): WnrResponse<T>` (tanpa suspend) | blocking, aman dipanggil dari thread worker |

### Tabel anotasi lengkap

| Anotasi | Target | Fungsi |
|---|---|---|
| `@GET(path)` `@POST` `@PUT` `@DELETE` `@PATCH` | fungsi | metode HTTP + path (boleh `{placeholder}`) |
| `@Path("nama")` | parameter | isi `{nama}` pada path |
| `@Query("nama")` | parameter | query parameter |
| `@QueryMap` | parameter `Map<String, *>` | semua entri jadi query |
| `@Header("nama")`, `@Headers("A: b")` | parameter / fungsi | header |
| `@HeaderMap` | parameter `Map<String, *>` | semua entri jadi header |
| `@Body` | parameter | body JSON (String, objek, atau `JsonElement`) |
| `@Field("nama")`, `@FieldMap` | parameter | form-urlencoded |
| `@Part("nama")` | parameter | multipart (File, ByteArray, RequestBody, String, objek) |
| `@Url` | parameter | menimpa path dengan URL/path dari parameter |
| `@Multipart`, `@FormUrlEncoded` | fungsi | mode body |
| `@RetryPolicy(attempts, delayMs, backoff)` | fungsi | retry khusus fungsi itu |
| `@Mockable` | fungsi | boleh dijawab `MockEngine` saat mocking aktif |
| `@Streaming` | fungsi | body dibaca sebagai stream → `WnrResponse<StreamedResponse>` |
| `@Idempotent` | fungsi | penanda aman diulang (dokumentasi/retry manual) |

Kalau ada parameter tanpa anotasi, library **melempar error yang menjelaskan** anotasi apa yang
harus ditambahkan — bukan silent failure.

---

## 5. Upload, download, dan file besar

### Upload dengan progress

```kotlin
val res = client.uploadFile(
    endpoint = "/upload",
    file = File(context.cacheDir, "foto.jpg"),
    mimeType = "image/jpeg",
    listener = object : ProgressListener {
        // Catatan audit 2.1.1: nama method di dokumentasi lama salah
        // (dulu ditulis onStart/onProgress/onSuccess — itu milik DownloadListener).
        override fun onProgressChanged(percentage: Int) = runOnUiThread { showProgress(percentage) }
        override fun onCompleted(durationMs: Long) = runOnUiThread { showProgress(100) }
        override fun onError(exception: Exception) = runOnUiThread { toast(exception.message ?: "gagal") }
    }
)
```

### Upload multipart lewat interface

```kotlin
@Multipart
@POST("/documents")
suspend fun upload(
    @Part("file") file: File,
    @Part("meta") meta: DocumentMeta,      // objek Kotlin → JSON part
    @Part("catatan") catatan: String
): WnrResponse<DocumentResult>
```

Tipe file dikenali dari ekstensi (`png`, `jpg`, `pdf`, `json`, `mp4`, `zip`, …), sisanya
`application/octet-stream`.

### Streaming body (file besar / NDJSON)

```kotlin
interface ExportApi {
    @Streaming
    @GET("/export.ndjson")
    suspend fun export(): WnrResponse<StreamedResponse>
}

val res = api.export()
when (res) {
    is WnrResponse.Success -> res.data.use { stream ->           // WAJIB ditutup
        stream.inputStream.bufferedReader().forEachLine { line -> proses(line) }
    }
    is WnrResponse.Error -> println("Gagal ${res.code}: ${res.message}")
    WnrResponse.Loading -> Unit
}
```

`StreamedResponse` menyediakan `inputStream`, `contentType`, `contentLength`, `header(name)`,
`readText()`, dan `close()`. Body **tidak** dimuat ke memori, sehingga cocok untuk file
ratusan MB. Bila tipe kembalian bukan `WnrResponse<StreamedResponse>`, library mengembalikan
`Error(-2)` dengan penjelasan.

### Download cepat (callback)

```kotlin
val call = client.download(
    url = "https://example.com/laporan.pdf",
    outputFile = File(dir, "laporan.pdf"),
    listener = myDownloadListener
)
// call.cancel() untuk membatalkan
```

> **2.3.0:** `DownloadHelper` membangun ulang OkHttpClient bila
> `WnrCoreConfig.connectTimeoutSeconds` / `downloadTimeoutSeconds` berubah. Bila timeout
> diubah dari thread lain dan Anda ingin memastikan pemakaian segera, panggil
> `DownloadHelper.invalidateClient()`.

### Download serius: resume + checksum

```kotlin
val result = Downloader.download(
    client = okHttpClient,
    url = "https://example.com/app.apk",
    target = File(dir, "app.apk"),
    options = DownloadOptions(
        resume = true,
        expectedSha256 = "aecb0f32…",
        headers = mapOf("Authorization" to "Bearer $token")
    ),
    listener = myListener
)

when (result) {
    is DownloadResult.Success -> println("OK ${result.bytes} byte, resumed=${result.resumed}")
    is DownloadResult.Failure -> println("Gagal: ${result.message}")
}
```

Cara kerjanya:

1. Data ditulis ke `app.apk.part` (bukan langsung ke file tujuan).
2. Bila `.part` sudah ada, request memakai header `Range: bytes=N-`.
3. Bila server mengabaikan Range (balas `200`, bukan `206`), unduhan dimulai ulang otomatis.
4. Setelah selesai, SHA-256 dihitung; bila tidak cocok, file parsial dihapus dan hasil `Failure`.
5. Baru setelah verifikasi, `.part` di-`rename` menjadi nama final (atomik di filesystem yang sama).

`Downloader.sha256(file)` dan `Downloader.sha256(bytes)` juga tersedia untuk keperluan lain.

---

## 6. Ketahanan: retry, circuit breaker, rate limit, coalescing, cache

### Retry (`RetryManager`)

```kotlin
val manager = RetryManager(
    maxRetry = 3,
    initialDelay = 500,
    backoffMultiplier = 2.0,
    maxDelay = 8_000,
    jitter = true
)

val hasil = manager.executeWithRetry { client.get("/flaky") }
```

Aturan bawaan:

- `5xx`, `408`, `429`, `-1` (koneksi) → **di-retry**
- `4xx` lain → **tidak** di-retry (kesalahan client, bukan gangguan sesaat)
- delay = `initialDelay × multiplier^attempt` + jitter, dibatasi `maxDelay`

Variasi per fungsi cukup lewat anotasi:

```kotlin
@RetryPolicy(attempts = 5, delayMs = 300, backoff = true)
@GET("/sync")
suspend fun sync(): WnrResponse<SyncResult>
```

### Retry-After (menghormati saran server)

```kotlin
// Otomatis: bila server membalas 429/503 dengan header Retry-After,
// retry menunggu sesuai saran server (maksimum 60 detik).
val res = client.get("/rate-limited")

// Manual, bila ingin membaca sendiri:
val ms = RetryManager.parseRetryAfter("120")                                  // 120_000
val ms2 = RetryManager.parseRetryAfter("Wed, 21 Oct 2015 07:28:00 GMT")       // selisih ke sekarang
val ms3 = RetryManager.parseRetryAfter("bukan tanggal")                       // null
```

Nilai saran server juga tersedia di hasil error: `(res as WnrResponse.Error).retryAfterMs`.

### Circuit breaker

```kotlin
WnrCoreConfig.circuitBreakerEnabled = true
WnrCoreConfig.circuitBreakerThreshold = 5     // gagal 5x → buka sirkuit
WnrCoreConfig.circuitBreakerResetTimeMs = 30_000
```

Saat sirkuit terbuka, request langsung gagal dengan `code = -999` tanpa menyentuh jaringan —
melindungi baterai & kuota ketika server benar-benar down. `CircuitBreaker.forceReset()`
untuk memaksa menutup kembali (misal setelah user menekan "coba lagi").

### Batas laju (`TokenBucket`)

```kotlin
val limiter = TokenBucket(capacity = 5, refillPerSecond = 5.0)

val client = WnrClient.Builder()
    .baseUrl("https://api.example.com")
    .rateLimit(requestsPerSecond = 5, burst = 5)   // versi ringkas
    .build()
```

`RateLimitInterceptor` menunggu sampai token tersedia; bila penantian melebihi `maxWaitMs`
(default 5 detik) request digagalkan dengan `IOException` supaya UI tidak menggantung.

Karena `clock` bisa di-inject, `TokenBucket` mudah diuji deterministik:

```kotlin
val bucket = TokenBucket(capacity = 2, refillPerSecond = 1.0) { fakeNow }
```

**API tambahan (2.1.1):**

```kotlin
// Tunggu token maksimal 300ms; false bila tidak sempat (tidak ada token terpakai).
val dapat = bucket.tryAcquireWaiting(count = 1, maxWaitMs = 300)

// Berapa request yang ditolak karena batas tunggu habis.
val ditolak = (interceptor).rejectedRequests()
```

**Perilaku yang sudah diperbaiki (audit lanjutan 2.1.1):**

| Sebelum | Sesudah |
|---|---|
| `tryAcquire(-5)` justru **menambah** token melebihi kapasitas | `count` wajib `1..capacity`, selain itu `IllegalArgumentException` |
| `millisUntilAvailable` memotong desimal (333ms untuk 333,3ms) → tidur dua kali | dibulatkan **ke atas** (334ms) |
| interceptor tidur lalu `tryAcquire()` **tanpa memeriksa hasil** → batas bisa jebol | menunggu bersyarat + batas waktu; gagal → `IOException` + dihitung |

### Coalescing (gabung request identik)

Masalah nyata: 3 widget meminta `/profile` bersamaan → 3 request, 3× kuota terpakai.

```kotlin
val profil = client.getCoalesced("/profile")
```

Pemanggil ke-2 dan ke-3 **menumpang** hasil pemanggil pertama (bukan cache; setelah selesai,
request berikutnya tetap ke jaringan). Statistiknya bisa dilihat:

```kotlin
client.coalescedJoins()   // berapa pemanggil yang menumpang
```

Bisa dinyalakan/dimatikan **per panggilan** tanpa mengubah konfigurasi global:

```kotlin
client.getCoalesced("/profile", coalesce = true)    // paksa gabung
client.getCoalesced("/profile", coalesce = false)   // paksa request sendiri
```

Sejak **2.3.1** kunci penggabungan menyertakan kredensial (hash token `TokenAuthInterceptor`
+ header default), sehingga dua pengguna dengan token berbeda **tidak** berbagi satu respons
(F-27).

**Perilaku yang sudah diperbaiki (audit lanjutan 2.1.1):**

| Sebelum | Sesudah |
|---|---|
| Klaim slot tidak atomik (cek lalu sisip di dua kunci) → dua pemanggil bisa sama-sama menjadi pemilik, **request terkirim dua kali** | klaim atomik dalam satu `withLock` |
| Pemilik dibatalkan → penumpang ikut menerima `CancellationException` (bisa membatalkan scope-nya) | penumpang menerima `WnrResponse.Error(-1, "Request dibatalkan oleh pemanggil lain")` selama konteksnya masih aktif |
| `finally` menghapus slot tanpa memeriksa pemilik | hanya menghapus bila slot masih miliknya |

### HTTP cache

```kotlin
client = WnrClient.Builder()
    .baseUrl("https://api.example.com")
    .cache(File(context.cacheDir, "http"), 20L * 1024 * 1024)
    .build()
```

Mengandalkan header `Cache-Control`/`ETag` dari server. Untuk mode offline penuh, kombinasikan
dengan penyimpanan lokal anda sendiri.

---

## 7. Toolkit JSON

### 7.1 Parsing ke model (`JsonParser`)

```kotlin
val user = JsonParser.fromJson<User>(json)                       // User
val list = JsonParser.fromJson<List<User>>(json)                 // List<User>
val map  = JsonParser.fromJson<Map<String, Any>>(json)           // Map
val back = JsonParser.toJson(user)                               // String
```

Pilihan lain: `KotlinxJsonParser` (butuh plugin `kotlinx-serialization` di modul pemakai).
Gunakan **satu** parser secara konsisten supaya perilaku `null`/default value tidak berbeda.

### 7.1b Konverter yang bisa diganti (`WnrConverter`) — baru 2.1.0

Parsing respons oleh proxy anotasi memakai `WnrCoreConfig.converter`. Default Gson, bisa diganti:

```kotlin
object MoshiConverter : WnrConverter {
    private val moshi = Moshi.Builder().build()
    override fun <T> fromJson(json: String, type: Type): T = moshi.adapter<T>(type).fromJson(json)!!
    override fun toJson(value: Any): String = moshi.adapter(value::class.java).toJson(value)
}

WnrCoreConfig.converter = MoshiConverter
```

Untuk test, `RecordingConverter` mencatat tipe & JSON yang diproses.

### 7.2 Validasi respons (`JsonValidator`)

```kotlin
val ok = JsonValidator.isValidModel<User>(json)
val laporan = JsonValidator.validateWithReport<User>(json)
// ["root.id: harus angka", "root.name: field wajib tidak ada di JSON"]
```

Berguna untuk API yang dokumentasinya kurang, atau saat men-debug "kenapa field selalu null".

**Sejak 2.3.0** validasinya jauh lebih akurat:

```kotlin
JsonParser.isValidJson("""{"nama":"Ani"}""")    // true
JsonParser.isValidJson("""{nama:"Ani"}""")      // false  (dulu true — Gson lenient)
JsonParser.isValidJson("""{"a":1} sisa""")      // false  (dulu true)

data class Box(val items: List<Item>, val bebas: List<*>)
JsonValidator.validateWithReport<Box>("""{"items":["bukan objek"],"bebas":[1,"x"]}""")
// ["❌ root.items[0]: harus JSON object untuk Item"]  ← `List<*>` tidak lagi error palsu
```

Validator memakai `JsonSyntax` (RFC 8259) yang tidak bergantung pada Gson, sehingga JSON
yang diterima `isValidJson` **pasti** juga diterima parser mana pun.

### 7.3 Ambil nilai tanpa model (`JsonQuery`) — baru 2.0.0

```kotlin
val json = """{"data":{"items":[{"id":7,"name":"Ani"}],"total":1}}"""

JsonQuery.int(json, "data.items[0].id")        // 7
JsonQuery.string(json, "data.items[0].name")   // "Ani"
JsonQuery.arraySize(json, "data.items")        // 1
JsonQuery.exists(json, "data.items[5]")        // false
JsonQuery.keys(json, "data")                   // ["items", "total"]
```

Sintaks: `a.b[0].c`, `["kunci dengan spasi"]`. Tidak ditemukan → `null` (tidak melempar).

### 7.4 Skema JSON dari data class (`JsonSchemaExporter`) — baru 2.0.0

```kotlin
data class Address(val city: String, val zip: String?)
data class User(val id: Long, val name: String, val address: Address)

val schema: JsonObject = JsonSchemaExporter.export<User>()
val teks: String = JsonSchemaExporter.exportJson<User>()
```

Menghasilkan **JSON Schema draft-07**: `type`, `properties`, `required` (field non-nullable),
tipe nullable ditulis `["string","null"]`, `List<T>` → `array` + `items`, `Map<K,V>` →
`additionalProperties`, enum → `string`.

---

## 8. Generator model dari JSON

### Pemakaian dasar

```kotlin
val files: Map<String, String> = ModelGeneratorTools.generate(
    json = sampleJson,
    options = ModelGeneratorTools.Options(
        rootName = "User",
        packageName = "com.example.model",
        serialization = ModelGeneratorTools.SerializationMode.GSON,  // NONE | GSON | KOTLINX
        nullableProperties = true,
        maxDepth = 40,
        mergeArrayElements = true
    )
)
files.forEach { (nama, isi) -> File("build/models/$nama.kt").writeText(isi) }
```

### Yang ditangani

| Kasus | Hasil |
|---|---|
| nested object | class terpisah (`Address`, `Geo`, …) |
| array objek | `List<Item>` + class `Item` (nama singular) |
| array primitif | `List<String>`, `List<Int>` |
| `null` | tipe `Any?` + default `null` |
| angka besar | `Long` |
| angka desimal | `Double` |
| `snake_case` | properti `camelCase` + `@SerializedName`/`@SerialName` |
| nama properti = keyword Kotlin | di-escape dengan backtick |
| dua field beda tipe dengan nama class sama | diberi suffix (`Address2`) |
| **array dengan bentuk berbeda** (baru) | satu class union, field yang tidak selalu ada → nullable |
| JSON tidak valid | mengembalikan pesan error, bukan exception |

Contoh union:

```json
[{"id":1},{"id":2,"nama":"Ani"},{"id":3,"email":"a@b.c"}]
```

```kotlin
data class User(
    val id: Int,
    val nama: String? = null,     // tidak selalu ada → nullable
    val email: String? = null
)
```

### Lewat CLI

```bash
# dari file JSON
java -cp wnr-core.jar com.wnr.tools.WnrModelGenCli -i sample.json -r User -o out/ -p com.example.model

# dari stdin
cat sample.json | java -cp wnr-core.jar com.wnr.tools.WnrModelGenCli -i - -r User
```

---

## 9. Generator OpenAPI & dokumentasi

Fitur 2.0.0: kode adalah **sumber kebenaran** dokumentasi.

```kotlin
val json = OpenApiGenerator.generate(
    services = listOf(UserApi::class.java, AuthApi::class.java),
    options = OpenApiGenerator.Options(
        title = "WNR API",
        version = WnrCoreConfig.VERSION,
        description = "Dokumentasi otomatis dari interface Kotlin.",
        serverUrl = "https://api.example.com"
    )
)
File("openapi.json").writeText(json)

val markdown = OpenApiGenerator.markdown(listOf(UserApi::class.java))
File("docs/API.md").writeText(markdown)
```

Hasil JSON mengikuti **OpenAPI 3.0.3** dan bisa dibuka langsung di:

- Swagger Editor — <https://editor.swagger.io>
- Postman (Import → OpenAPI 3.0)
- Redoc / Swagger UI

Markdown-nya berupa tabel:

| Method | Path | Fungsi | Parameter | Response |
|---|---|---|---|---|
| `GET` | `/users/{id}` | `UserApi.getUser()` | `id` (path, wajib): Long | DemoUser |
| `POST` | `/users` | `UserApi.createUser()` | `body` (body, wajib): DemoUser | DemoUser |

Untuk dokumentasi model AI/agent (`@AiEnhanced`), tersedia `AutoMarkdownDocGenerator`.

---

## 10. Paginasi

```kotlin
val pager = Pager<Repo>(pageSize = 20) { page, size ->
    when (val res = api.repos("wnr-code", page, mapOf("per_page" to size.toString()))) {
        is WnrResponse.Success -> Page(
            items = res.data,
            page = page,
            size = size,
            hasMore = res.data.size == size
        )
        is WnrResponse.Error -> throw IllegalStateException(res.message)
        WnrResponse.Loading -> error("tidak mungkin")
    }
}
```

Tiga cara pakai:

```kotlin
// 1) Satu halaman tertentu
val halaman2 = pager.page(2)

// 2) Aliran halaman (Flow) — ideal untuk UI "load more"
pager.pages(startPage = 1, maxPages = 10).collect { page -> daftar += page.items }

// 3) Ambil semuanya (hati-hati untuk dataset besar)
val semua: List<Repo> = pager.all(maxPages = 50)
```

`pages()` berhenti otomatis bila `hasMore == false`, halaman kosong, atau `maxPages` tercapai,
dan ikut berhenti bila coroutine dibatalkan (misal user keluar layar).

---

## 11. Mock & pengujian

### MockEngine (baru 2.0.0)

```kotlin
WnrCoreConfig.enableMocking = true

MockEngine.json("/users", """[{"id":1,"name":"Ani"}]""")
MockEngine.json("/users/1", """{"id":1,"name":"Ani"}""")
MockEngine.error("/login", status = 401, body = """{"message":"salah"}""", method = "POST")
MockEngine.rule(path = "/sekali", body = """{"x":1}""", times = 1)
MockEngine.rule(path = "/lambat", body = "{}", delayMs = 1_500)  // simulasi jaringan lambat

val res = api.getUser(1)          // dijawab mock, tanpa jaringan

MockEngine.takeRequests()          // List<RecordedCall> untuk assertion
MockEngine.reset()                 // bersihkan sebelum test berikutnya
```

Bisa juga dipakai sebagai interceptor OkHttp pada client milik anda:

```kotlin
val client = OkHttpClient.Builder().addInterceptor(MockEngine.interceptor()).build()
```

Cocok untuk: demo tanpa backend, screenshot test, QA manual, menguji state error/loading.

### Unit test biasa

Tulis test terhadap lapisan repository dengan `runBlocking`; karena `WnrResponse` adalah
data yang bisa dibandingkan, assertion-nya sederhana:

```kotlin
@Test
fun `sukses mengembalikan user`() = runBlocking {
    MockEngine.json("/users/7", """{"id":7,"name":"Ani"}""")
    val res = api.getUser(7)
    assertEquals(7, (res as WnrResponse.Success).data.id)
}
```

Untuk integrasi jaringan nyata (server lokal), gunakan MockWebServer seperti pada
`WnrClientTest` di repo ini.

---

## 12. Metrik & logging

### Metrik

```kotlin
WnrCoreConfig.enableMetrics = true      // cukup ini sejak 2.3.1 (WnrMetrics.enabled juga masih sah)

// ... aplikasi berjalan ...

val s = WnrMetrics.snapshot()
println("total=${s.totalRequests} sukses=${s.success} gagal=${s.failure} retry=${s.retries}")
println("rata-rata=${s.averageDurationMs}ms p95=${s.p95DurationMs}ms")
println(s.endpoints["GET /users/{id}"])     // EndpointStats(count, success, failure, averageMs, maxMs)
println(s.statusCodes)                      // {200=120, 404=3, 500=1}
println(WnrMetrics.summary())               // satu baris siap log
```

Path dinamis dinormalisasi otomatis: `/users/123` dan `/users/456` dihitung sebagai
`/users/{id}`, sehingga statistik tidak pecah menjadi ribuan kategori.

### Logging

```kotlin
WnrCoreConfig.enableLogging = true
WnrCoreConfig.redactSensitiveHeaders = true    // header + query + body sensitif disamarkan
Logger.setSink { line -> Log.d("API", line) }  // arahkan ke logcat/logger anda

// Sejak 2.3.0: redaksi juga berlaku untuk parameter query dan field JSON
Logger.redactUrl("https://api.example.com/x?token=abc&page=2")
// https://api.example.com/x?token=███&page=2
Logger.redactJson("""{"user":"ani","password":"rahasia"}""")
// {"user":"ani","password":"███"}
```

Default sink menulis ke stdout. Contoh output:

```
→ GET https://api.example.com/users?page=1
← 200 OK (142 ms) {"id":1,...}
```

---

## 13. Konfigurasi global

`WnrCoreConfig` (semuanya `var`, atur sekali saat aplikasi start):

| Properti | Default | Arti |
|---|---|---|
| `VERSION` | `"2.3.1"` | versi library (read-only) |
| `enableLogging` | `false` | log semua request/response |
| `debugMode` | `false` | log tambahan (rate limit, dsb.) |
| `maxRetryCount` | `3` | retry default |
| `connectTimeoutSeconds` | `20` | timeout koneksi |
| `uploadTimeoutSeconds` | `60` | timeout upload |
| `downloadTimeoutSeconds` | `60` | timeout baca body; perubahan langsung dipakai (client dibangun ulang otomatis sejak 2.3.0) |
| `callTimeoutSeconds` | `0` | timeout total satu call (0 = tanpa batas) |
| `defaultHeaders` | `{}` | header untuk semua request |
| `userAgent` | `wnr-core/2.3.1` | User-Agent default |
| `converter` | `GsonConverter` | SPI parsing JSON ⇄ objek |
| `rejectDuplicateRequest` | `false` | tolak request identik dalam jendela waktu (aktifkan bila perlu) |
| `duplicateWindowMs` | `1500` | panjang jendela anti-duplikat |
| `retryOnlyTransientErrors` | `true` | hanya retry error sementara |
| `circuitBreakerEnabled` | `true` | aktifkan circuit breaker |
| `circuitBreakerThreshold` | `5` | jumlah gagal sebelum sirkuit terbuka |
| `retryInitialDelay` | `1000` | delay awal retry (ms) |
| `retryBackoffMultiplier` | `2.0` | pengali backoff |
| `circuitBreakerResetTimeMs` | `60000` | lama sirkuit terbuka sebelum dicoba lagi |
| `enableMocking` | `false` | aktifkan `MockEngine` |
| `mockFallbackToNetwork` | `true` | bila tidak ada rule mock: teruskan ke jaringan (`false` = gagal cepat) |
| `enableMetrics` | `false` | aktifkan `WnrMetrics` |
| `coalesceIdenticalRequests` | `true` | aktifkan penggabungan request |
| `redactSensitiveHeaders` | `true` | samarkan header/query/body sensitif saat log (**query & body sejak 2.3.0**) |

---

## 14. Resep siap pakai (cookbook)

### 14.1 Login + simpan token, lalu pakai untuk semua request

```kotlin
WnrCoreConfig.defaultHeaders["Accept"] = "application/json"

val token = api.login(email, pass).getOrThrow().token
TokenAuthInterceptor.setToken(token)    // → Authorization: Bearer <token>
```

### 14.2 Daftar + "load more" dengan Pager

```kotlin
private val pager = Pager<Repo>(20) { page, size -> api.repos("wnr-code", page) }

fun loadMore() = viewModelScope.launch {
    pager.pages(startPage = halamanSekarang + 1, maxPages = 1).collect { p ->
        daftar += p.items
        adaLagi = p.hasMore
        halamanSekarang = p.page
    }
}
```

### 14.3 Pencarian dengan penggabungan request

```kotlin
suspend fun cari(q: String) = client.getCoalesced("/search", mapOf("q" to q))
// debounce di UI (mis. 300ms) + coalescing di sini → server tidak dibanjiri
```

### 14.4 Pesan error yang ramah pengguna

```kotlin
fun WnrResponse<*>.pesanRamah(): String = when (this) {
    is WnrResponse.Success -> ""
    is WnrResponse.Error -> when (code) {
        401 -> "Sesi berakhir, silakan login lagi."
        404 -> "Data tidak ditemukan."
        -1  -> "Tidak ada koneksi internet."
        -999 -> "Server sedang sibuk, coba beberapa saat lagi."
        in 500..599 -> "Server sedang bermasalah."
        else -> message
    }
    WnrResponse.Loading -> "Memuat…"
}
```

### 14.5 Unduh file besar di background (WorkManager)

```kotlin
class DownloadWorker(...) : CoroutineWorker(...) {
    override suspend fun doWork(): Result {
        val r = Downloader.download(client, url, target, DownloadOptions(expectedSha256 = sha))
        return if (r is DownloadResult.Success) Result.success() else Result.retry()
    }
}
```

### 14.6 Buat SDK dari REST API

```kotlin
interface WnrApi {
    @GET("/repos/{owner}/{repo}") suspend fun repo(@Path("owner") o: String, @Path("repo") r: String): WnrResponse<Repo>
}

class Sdk(private val api: WnrApi) {
    suspend fun repo(o: String, r: String) = api.repo(o, r).map { it.toPublicModel() }
}
```

### 14.7 Generate dokumentasi di CI

```bash
# jalankan unit test yang menulis openapi.json + API.md, lalu commit artifact-nya
```

### 14.8 Pipeline data

```kotlin
val pager = Pager<Order>(100) { page, size -> api.orders(page, size) }
pager.pages().collect { page ->
    page.items.forEach { order ->
        val id = JsonQuery.long(JsonParser.toJson(order), "id")
        println("order $id")
    }
}
```

---

## 15. Pola arsitektur yang disarankan

```
UI (Compose/XML)
   ↓ StateFlow<WnrResponse<T>>
ViewModel
   ↓ suspend
Repository
   ├── Api (interface beranotasi)      ← kontrak HTTP
   ├── LocalCache (Room/DataStore)     ← opsional
   └── WnrClient/MockEngine            ← transport
```

Aturan praktis:

1. **Jangan** panggil `WnrClient` langsung dari UI.
2. **Jangan** lempar `WnrResponse` ke domain jika anda butuh error handling berbeda — petakan
   ke tipe domain di repository.
3. **Satu** `WnrClient` per aplikasi; satu `WnrMetrics` global.
4. Aktifkan `enableMocking` hanya di build debug/QA, jangan di release.
5. Aktifkan `enableMetrics` saat QA/perf test; matikan di produksi bila tidak dipakai
   (biayanya kecil, tapi tetap nol lebih baik).

---

## 16. Batasan & roadmap

**Sudah tersedia sejak 2.1.0:** Gradle Wrapper, SDK modular 3 lapis, `@Streaming`
(`StreamedResponse`), retry berbasis `Retry-After`, dan konverter JSON yang bisa diganti.

**Diperbaiki di 2.1.1:** payload type fungsi `suspend` (dulu selalu String mentah),
circuit breaker yang terbuka karena 4xx, `@Path` tanpa encoding, `@Field` tanpa form yang
diabaikan diam-diam, `parse()` yang mengabaikan konverter, dan opsi panjang CLI.

**Belum ada (jujur):**

- Dukungan Kotlin Multiplatform (saat ini JVM/Android saja).
- CallAdapter berlapis (RxJava/custom) — `suspend`, `Flow`, dan blocking sudah ada.
- Publikasi ke Maven Central (saat ini JitPack + `publishToMavenLocal`).
- JaCoCo coverage report.
- Test integrasi untuk `@Streaming` sukses & `Retry-After` terhadap server nyata.

**Kandidat berikutnya (2.2+):**

- Structured log sink (JSON) untuk dikirim ke server log.
- `@CacheControl` per fungsi.
- Dukungan KMP (expect/actual untuk engine).
- Plugin Gradle untuk generate model/OpenAPI saat build.

---

Kalau ada bagian yang belum jelas atau ingin fitur tertentu, buka issue di
<https://github.com/wnr-code/wnr-core/issues>.
