# 🗂 Riwayat Versi: Fitur & Cara Penggunaan

Dokumen ini menjawab dua pertanyaan sekaligus:
1. **Setiap versi menambahkan/memperbaiki apa?**
2. **Bagaimana cara memakai fitur itu?** (contoh kode yang bisa langsung dicoba)

Versi terbaru: **2.3.0** · Koordinat: `com.github.wnr-code:wnr-core:2.3.0`
Panduan lengkap: [`PANDUAN.md`](PANDUAN.md) · Audit: [`AUDIT-2.1.1.md`](AUDIT-2.1.1.md) · Status: [`../FEATURES.md`](../FEATURES.md)

Legenda status: ✅ berfungsi & teruji · 🟡 berfungsi dengan catatan · ❌ belum ada

---

## Ringkasan linimasa

| Versi | Tema | Jumlah fitur baru | Test |
|---|---|---|---|
| 1.0.0 | Rilis awal (HTTP + anotasi + JSON) | 12 | — |
| 1.1.0 | Audit & pemulihan proyek (118 error → 0) | 1 (test suite) | 35 |
| 2.0.0 | Fitur profesional (mock, metrik, paginasi, OpenAPI) | 14 | 50 |
| 2.1.0 | SDK modular + wrapper + Retry-After + streaming | 7 | 66 |
| 2.1.1 | Audit bugfix (payload type suspend, breaker, encoding, konkurensi) | 0 (22 perbaikan) | 94 |
| 2.2.0 | Kompatibilitas toolchain: JDK 17–27, Gradle 9.9.4, Kotlin 2.5.0 | 0 (toolchain) | kompilasi ulang ✅ |
| 2.3.0 | Upgrade dependensi (OkHttp 5, Gson 2.15, coroutines 1.11) + 7 perbaikan audit | 5 API aditif | 118 |
| 2.3.1 | Audit fungsional (F-01…F-30) + CI GitHub Actions JDK 17–27 | 2 API aditif | 143 lokal / **151 CI** |
| 2.3.2 | Distribusi: satu koordinat, GitHub Packages, bukti konsumen, berkas komunitas | 0 API | 151 CI + 8 live |
| 2.3.3 | Publikasi otomatis saat tag di-push, tanpa javadoc jar kosong, cek tag↔versi | 0 API | 151 CI + 8 live |

---

## 1.0.0 — Rilis awal

Fondasi library: satu dependency untuk HTTP + JSON + model.

| Fitur | Kelas/API | Status |
|---|---|---|
| HTTP GET/POST/PUT/PATCH/DELETE | `WnrClient` | ✅ |
| Interface API beranotasi (gaya Retrofit) | `WnrClientBuilder`, `@GET/@POST/…` | ✅ |
| Wrapper hasil 3-state | `WnrResponse<T>` | ✅ |
| Parsing JSON | `JsonParser` | ✅ |
| Generator `data class` dari JSON | `AutoModelGenerator`, `ModelGeneratorTools` | ✅ |
| Validasi JSON ↔ model | `JsonValidator` | ✅ |
| Retry + circuit breaker | `RetryManager`, `CircuitBreaker` | ✅ |
| Anti double-submit + fingerprint | `AntiDuplicateInterceptor`, `RequestFingerprint` | ✅ |
| Auth token | `TokenAuthInterceptor` | ✅ |
| Upload/download + progress | `WnrClient.uploadFile`, `download`, `DownloadHelper` | ✅ |
| Logging (tanpa Android SDK) | `Logger` | ✅ |
| CLI generator model | `WnrModelGenCli`, `WnrLogReader` | ✅ |

**Cara pakai (masih berlaku sampai 2.1.1):**

```kotlin
val client = WnrClient.Builder().baseUrl("https://api.example.com").enableLogging(true).build()
val res: WnrResponse<String> = client.get("/users", mapOf("page" to "1"))

when (res) {
    is WnrResponse.Success -> println(res.data)
    is WnrResponse.Error   -> println("${res.code}: ${res.message}")
    WnrResponse.Loading    -> println("loading…")
}
```

```kotlin
interfaces:
interface UserApi {
    @GET("/users/{id}")
    suspend fun getUser(@Path("id") id: Long): WnrResponse<User>
}
val api = WnrClientBuilder.build<UserApi>("https://api.example.com")
TokenAuthInterceptor.setToken("token-dari-login")   // semua request otomatis Bearer
```

> ⚠️ Di 1.0.0 proyek **tidak bisa di-build** (118 error kompilasi, build file hilang).
> Lihat [`../AUDIT_REPORT.md`](../AUDIT_REPORT.md).

---

## 1.1.0 — Audit & pemulihan

Tidak menambah fitur bisnis; fokus membuat proyek bisa dipakai.

| Perubahan | Detail |
|---|---|
| Build dipulihkan | root `build.gradle.kts` dibuat, `settings.gradle.kts` benar (`:app` → `:sample-app`) |
| 118 error kompilasi | → 0 |
| `MainActivity.kt` kosong | diganti `SampleApp.kt` yang jalan |
| RetryManager | 4xx tidak lagi di-retry (kecuali 408/429) |
| CircuitBreaker | thread-safe + `forceReset()` |
| Test suite pertama | 5 kelas, 35 test lulus |
| Dokumentasi | `README.md`, `FEATURES.md`, `AUDIT_REPORT.md` |

**Cara pakai (test):**

```bash
./gradlew :wnr-core:test        # 35 test
./gradlew :sample-app:run       # demo tanpa jaringan
```

---

## 2.0.0 — Fitur tingkat produksi

| # | Fitur | Kelas/API | Status |
|---|---|---|---|
| 1 | Upload multipart | `@Multipart`, `@Part` | ✅ |
| 2 | Parameter massal | `@QueryMap`, `@FieldMap`, `@HeaderMap`, `@Url` | ✅ |
| 3 | Ambil JSON tanpa model | `JsonQuery` | ✅ |
| 4 | Paginasi otomatis | `Pager`, `Page` | ✅ |
| 5 | Gabung request identik | `RequestCoalescer`, `getCoalesced()` | ✅ |
| 6 | Batas laju request | `TokenBucket`, `RateLimitInterceptor` | ✅ |
| 7 | Mesin mock | `MockEngine`, `@Mockable` | ✅ |
| 8 | Metrik runtime | `WnrMetrics` | ✅ |
| 9 | Download resume + SHA-256 | `Downloader`, `DownloadOptions` | ✅ |
| 10 | HTTP cache disk | `WnrClient.Builder.cache()` | ✅ |
| 11 | Generator OpenAPI + Markdown | `OpenApiGenerator` | ✅ |
| 12 | Generator model union array | `ModelGeneratorTools` (`mergeArrayElements`) | ✅ |
| 13 | JSON Schema draft-07 | `JsonSchemaExporter` | ✅ |
| 14 | Helper komposisi respons | `map/flatMap/recover/zip/getOrElse/toResult` | ✅ |

**Cara pakai — multipart & parameter massal:**

```kotlin
interface UploadApi {
    @Multipart
    @POST("/documents")
    suspend fun upload(
        @Part("file") file: File,
        @Part("meta") meta: DocumentMeta,          // objek → JSON part
        @QueryMap filters: Map<String, String>,
        @HeaderMap extra: Map<String, String>
    ): WnrResponse<String>
}
```

**Cara pakai — JSON tanpa model:**

```kotlin
val json = """{"data":{"items":[{"id":7}]}}"""
JsonQuery.int(json, "data.items[0].id")     // 7
JsonQuery.exists(json, "data.items[5]")     // false
```

**Cara pakai — paginasi:**

```kotlin
val pager = Pager<Repo>(pageSize = 20) { page, size ->
    when (val r = api.repos(page, size)) {
        is WnrResponse.Success -> Page(r.data, page, size, hasMore = r.data.size == size)
        is WnrResponse.Error   -> throw IllegalStateException(r.message)
        WnrResponse.Loading    -> error("unreachable")
    }
}
pager.pages().collect { page -> tampilkan(page.items) }   // streaming per halaman
val semua = pager.all(maxPages = 10)                      // atau kumpulkan semua
```

**Cara pakai — mock tanpa backend:**

```kotlin
WnrCoreConfig.enableMocking = true
MockEngine.json("/users/1", """{"id":1,"name":"Ani"}""")
MockEngine.error("/login", status = 401, method = "POST")

val user = api.getUser(1)                  // tidak menyentuh jaringan
MockEngine.takeRequests()                  // untuk assertion
```

**Cara pakai — metrik:**

```kotlin
WnrCoreConfig.enableMetrics = true
// … aplikasi berjalan …
println(WnrMetrics.summary())              // WNR-METRICS total=… ok=… p95=…ms
WnrMetrics.snapshot().endpoints["GET /users/{id}"]
```

**Cara pakai — download resume:**

```kotlin
val hasil = Downloader.download(
    client = okHttpClient,
    url = "https://example.com/app.apk",
    target = File(dir, "app.apk"),
    options = DownloadOptions(resume = true, expectedSha256 = "ab12…")
)
```

**Cara pakai — OpenAPI dari interface:**

```kotlin
File("openapi.json").writeText(OpenApiGenerator.generate(listOf(UserApi::class.java)))
File("API.md").writeText(OpenApiGenerator.markdown(listOf(UserApi::class.java)))
```

---

## 2.1.0 — SDK modular siap IDE

| # | Fitur | API | Status |
|---|---|---|---|
| 1 | 3 modul Gradle | `wnr-annotations`, `wnr-core`, `wnr-tools` | ✅ |
| 2 | Gradle Wrapper 8.11.1 | `./gradlew` | ✅ |
| 3 | Retry-After (RFC 7231) | `RetryManager.parseRetryAfter`, `Error.retryAfterMs` | ✅ |
| 4 | Konverter JSON (SPI) | `WnrConverter`, `GsonConverter`, `RecordingConverter` | ✅ |
| 5 | Streaming body | `@Streaming`, `StreamedResponse`, `executeStreaming` | 🟡 |
| 6 | Publikasi Maven lokal | `publishToMavenLocal` | ✅ |
| 7 | Dokumentasi integrasi IDE | `INTEGRASI-IDE.md` | ✅ |

**Cara pakai — modular:**

```kotlin
// hanya butuh kontrak anotasi (mis. modul api-contract)
implementation("com.github.wnr-code:wnr-annotations:2.1.1")

// runtime (paling umum)
implementation("com.github.wnr-code:wnr-core:2.1.1")

// generator saat build (jangan masuk APK)
implementation("com.github.wnr-code:wnr-tools:2.1.1")
```

**Cara pakai — Retry-After:**

```kotlin
// otomatis: server kirim "Retry-After: 120" → retry menunggu 120 detik (maks 60 dtk)
client.get("/rate-limited")

// manual
RetryManager.parseRetryAfter("120")                                  // 120_000 ms
RetryManager.parseRetryAfter("Wed, 21 Oct 2015 07:28:00 GMT")        // selisih ke sekarang
val saran = (res as? WnrResponse.Error)?.retryAfterMs
```

**Cara pakai — konverter kustom:**

```kotlin
object MoshiConverter : WnrConverter {
    private val moshi = Moshi.Builder().build()
    override fun <T> fromJson(json: String, type: Type): T = moshi.adapter<T>(type).fromJson(json)!!
    override fun toJson(value: Any): String = moshi.adapter(value::class.java).toJson(value)
}
WnrCoreConfig.converter = MoshiConverter     // berlaku untuk proxy & parse()
```

**Cara pakai — streaming:**

```kotlin
interface ExportApi {
    @Streaming @GET("/export.ndjson")
    suspend fun export(): WnrResponse<StreamedResponse>
}

when (val r = api.export()) {
    is WnrResponse.Success -> r.data.use { s ->
        s.inputStream.bufferedReader().forEachLine { proses(it) }
    }
    is WnrResponse.Error -> println(r.message)
    WnrResponse.Loading -> Unit
}
```

---

## 2.1.1 — Audit bugfix (tanpa API baru)

Rilis ini **tidak menambah fitur**; semua perubahan adalah perbaikan bug temuan audit.
Rincian bukti & analisis: [`AUDIT-2.1.1.md`](AUDIT-2.1.1.md).

| # | Bug | Dampak sebelum | Perbaikan | Cara memverifikasi |
|---|---|---|---|---|
| B-23 | Payload `suspend` tidak terbaca (`Continuation<? super T>` wildcard) | `suspend fun f(): WnrResponse<User>` selalu berisi **String mentah** → `ClassCastException` saat `.data` dipakai | `WnrCallAdapter.unwrap()` membaca lower-bound wildcard | `proxy_suspendDiparseKeModel…` test |
| B-02 | Circuit breaker menghitung 4xx sebagai kegagalan | Breaker terbuka karena 400/401/404 → semua request diblokir | hanya kegagalan transien (5xx/408/429/-1) dihitung | `circuitBreaker_tidakTerbukaKarenaErrorKlien` |
| B-15 | Fungsi bertipe `String` diubah jadi `WnrResponse` | `ClassCastException` di pemanggil | `String` di-unwrap; error → exception jelas | `proxy_fungsiMengembalikanStringMentah` |
| B-16 | `@Path` tidak di-encode | URL rusak bila nilai berisi spasi/slash | encode RFC 3986 | `proxy_pathParameterDiEncode` |
| B-17 | `@QueryMap/@HeaderMap/@FieldMap` bernilai `null` | terkirim sebagai string `"null"` | nilai `null` dilewati | `proxy_queryMapMengabaikanNilaiNull` |
| B-18 | `@Field` tanpa `@FormUrlEncoded`, `@Body` pada GET | diabaikan / error teknis OkHttp | pesan error yang menjelaskan | dua test `proxy_field…`, `proxy_bodyPadaGet…` |
| B-01 | `debugMode` tidak mengaktifkan log | log debug hilang | `Logger.isEnabled` = `enableLogging \|\| debugMode` | `logger_aktifSaatDebugMode` |
| B-03 | `User-Agent` selalu ditimpa | UA khusus pemanggil hilang | hanya dipasang bila belum ada | (tinjauan kode) |
| B-04 | Query `WnrRequest` memakai `+` untuk spasi | server menerima `ani+budi` | `%20` | `wnrRequest_spasiDiQueryMenjadiPersen20` |
| B-08 | `parse()`/`parseList()` mengabaikan konverter | konverter kustom tidak konsisten | memakai `WnrCoreConfig.converter` + `TypeToken` | `parse_memakaiKonverterKustom` |
| B-13 | CLI: opsi panjang `--input` dkk diabaikan; stdin tidak ada | output salah/tidak jalan | alias opsi + dukungan `-i -` | `CliTest` (3 test) |
| B-14 | Extension `map` membuang `retryAfterMs`; duplikat `isSuccess/isError` | informasi retry hilang | diperbaiki + duplikat dihapus | tinjauan + test |
| B-19 | `Downloader` mengklaim checksum tanpa verifikasi | laporan palsu "verified" | hash dihitung & diverifikasi | `downloader_overwriteFalse…` |
| B-20 | `executeStreaming` tidak tercatat di metrik | statistik bolong | metrik dicatat | `executeStreaming_…` |
| B-21 | Mock tanpa rule selalu diteruskan ke jaringan | demo tidak deterministik | `WnrCoreConfig.mockFallbackToNetwork` | `mock_tanpaRuleBisaGagalCepat` |
| B-24/25 | `RequestCoalescer.clear()` tidak aman; `TokenBucket` menggantung bila `count > capacity` | race / hang | `clear()` dihapus; `require(count <= capacity)` | tinjauan + test rate limiter |
| C-01 | **Klaim slot coalescer tidak atomik** | dua pemanggil sama-sama "pemilik" → request terkirim **2×** (terbukti 3/400 putaran) | klaim atomik dalam satu `withLock` | `coalescer_paralelSungguhanHanyaSatuEksekusi` |
| C-02 | Pembatalan pemilik menulari penumpang | penumpang menerima `CancellationException` | `Error(-1, "dibatalkan")` bila konteksnya aktif | `coalescer_pembatalanPemilikMenjadiErrorBagiPenumpang` |
| C-03 | Coalescing hanya bisa global | tak bisa per-request | parameter `coalesce` di `getCoalesced()` | 2 test `getCoalesced_*` |
| C-04 | `TokenBucket` menerima `count` negatif | token justru **bertambah** | `require(count in 1..capacity)` | `tokenBucket_menolakCountTidakValid` |
| C-05 | Waktu tunggu dipotong (333 dari 333,3 ms) | tidur dua kali | `ceil()` | `tokenBucket_membulatkanWaktuKeAtas` |
| C-06 | **Interceptor tidak memeriksa hasil `tryAcquire()`** | batas laju bisa jebol | `tryAcquireWaiting` + batas waktu + `rejectedRequests()` | `tokenBucket_tryAcquireWaiting…`, `rateLimiterInterceptor_…` |

**API baru yang aditif (aman):** `TokenBucket.tryAcquireWaiting(count, maxWaitMs)`,
`RateLimitInterceptor.rejectedRequests()`, `RequestCoalescer.isInFlight(key)`, dan parameter
`coalesce` pada `WnrClient.getCoalesced()`.

**Cara upgrade 2.1.0 → 2.1.1:** cukup ganti nomor versi. Tidak ada API yang dihapus;
hanya perilaku yang diperbaiki. Bila Anda **sengaja** mengandalkan perilaku lama
(mis. query dengan `+`, atau breaker yang terbuka karena 404), sesuaikan kode Anda.

```kotlin
// build.gradle.kts
implementation("com.github.wnr-code:wnr-core:2.1.1")
```

**Verifikasi setelah upgrade (yang paling terlihat):**

```kotlin
// Sekarang benar-benar mengembalikan model, bukan String
val user: WnrResponse<User> = api.getUser(7)
println(user.getOrNull()?.name)

// Batas laju benar-benar ditegakkan (tidak lagi "lolos tanpa token")
val limiter = TokenBucket(capacity = 5, refillPerSecond = 5.0)
limiter.tryAcquireWaiting(count = 1, maxWaitMs = 300)

// Coalescing bisa dipaksa per panggilan
client.getCoalesced("/profile", coalesce = true)

// Error 4xx tidak lagi mematikan seluruh aplikasi
repeat(10) { api.cari("tidak-ada") }   // 404 berulang tidak membuka circuit breaker
```

---

## 2.2.0 — Kompatibel JDK 17 s/d 27

Bukan fitur baru: rilis ini memperbaiki **toolchain** agar proyek bisa di-build di JDK modern
(termasuk JDK 27). Rincian teknis: [`KOMPATIBILITAS-JDK.md`](KOMPATIBILITAS-JDK.md).

| Perubahan | Sebelum | Sesudah | Cara memakai |
|---|---|---|---|
| Gradle Wrapper | 8.11.1 (maks. JDK 23) | **9.9.4** (JDK 27 butuh ≥ 9.8.0) | `./gradlew build` di JDK 17–27 |
| Kotlin | 2.1.0 | **2.5.0** (min. Gradle 8.14) | otomatis dari `libs.versions.toml` |
| Sumber versi target | 4 tempat terpisah + `-PwnrTargetJvm` | satu properti | `wnr.jvmTarget` di `gradle.properties` |
| Toolchain | dipaku 17 di setiap modul | mengikuti JDK aktif (opsional dipaku) | `-Pwnr.toolchainJvm=17` |
| `sample-app` | hardcode 17 | mengikuti properti | — |

```bash
# JDK 27 (atau 17/21/23/24/25/26) — cukup wrapper di repo
./gradlew :wnr-core:test

# ganti target bytecode tanpa menyentuh build file
./gradlew build -Pwnr.jvmTarget=21
```

```kotlin
println(WnrCoreConfig.VERSION)   // "2.2.0"
```

## 2.3.0 — Upgrade dependensi & perbaikan audit

Rilis ini menaikkan dependensi ke versi stabil terbaru **dan** menutup tujuh defect hasil
audit. API tetap kompatibel (hanya penambahan). Bukti: [`AUDIT-2.3.0.md`](AUDIT-2.3.0.md).

### Dependensi

| Komponen | Lama | Baru | Cara memakai |
|---|---|---|---|
| OkHttp + mockwebserver | 4.12.0 | **5.5.1** | otomatis; `Response.body` kini non-null |
| Gson | 2.10.1 | **2.15.0** | otomatis (parsing lebih ketat) |
| kotlinx-coroutines | 1.7.3 | **1.11.0** | otomatis |
| kotlinx-serialization-json | 1.6.3 | **1.13.0** | otomatis (opsional dipakai) |
| JUnit 4 | 4.13.2 | 4.13.2 | test saja |

### Perbaikan + API baru

| # | Perbaikan | API baru | Contoh |
|---|---|---|---|
| D-01 | Upload berbeda tidak lagi diblokir sebagai duplikat | `RequestFingerprint.fromOrNull()` | `interceptor` memakai ini; hasil `null` → dedupe dilewati |
| D-02 | History duplikat dibersihkan saat dibaca | `size(now)`, `getAll(now)` | `RequestHistoryTracker.size()` selalu akurat |
| D-03 | JSON non-standar ditolak | `JsonSyntax.isValid()` | `JsonParser.isValidJson("""{a:1}""")` → `false` |
| D-04 | List/map generik divalidasi benar | — | error menunjuk `items[0]` |
| D-05 | Token di query/body disamarkan | `Logger.redactUrl()`, `Logger.redactJson()` | `Logger.redactUrl(url)` |
| D-06 | Timeout download mengikuti config terbaru | `DownloadHelper.invalidateClient()` | ubah `WnrCoreConfig.downloadTimeoutSeconds` lalu unduh |
| D-07 | Upload tidak lagi `flush()` per 8 KB | — | progres tetap dilaporkan |

```kotlin
// 1) Validasi JSON ketat
require(JsonParser.isValidJson(body)) { "JSON tidak standar" }

// 2) Ubah timeout download lalu paksa client baru
WnrCoreConfig.downloadTimeoutSeconds = 120
DownloadHelper.invalidateClient()

// 3) Samarkan data sensitif di log aplikasi
println(Logger.redactUrl("https://api.example.com/x?token=abc&page=2"))
// https://api.example.com/x?token=███&page=2
```

```kotlin
println(WnrCoreConfig.VERSION)   // "2.3.0"
```

## 2.3.1 — Audit fungsional ("apakah benar-benar bekerja?")

Rilis ini **tidak menambah fitur besar**; tujuannya membuktikan setiap fitur bekerja, lalu
memperbaiki 23 perilaku yang ternyata salah. Detail sebelum/sesudah + bukti:
[`AUDIT-FUNGSIONAL.md`](AUDIT-FUNGSIONAL.md). API publik tidak dihapus/diubah signature-nya.

### Cara memakai perbaikannya (tidak ada kode baru yang wajib ditulis)

| Area | Yang kini benar | Contoh pemakaian |
|---|---|---|
| Metrik | `enableMetrics` cukup satu saklar | `WnrCoreConfig.enableMetrics = true; println(WnrMetrics.snapshot())` |
| Respons kosong | `WnrResponse<Unit>` sukses; model menerima `Error(-2)` | `val r = client.getUnit("/ping")` |
| Pembatalan | `cancel()` benar-benar membatalkan | `val job = scope.launch { client.get("/x") }; job.cancel()` |
| Coalescing | tidak berbagi respons antar token | `client.getCoalesced("/profil")` — aman multi-user |
| Mock | rule `/user` ≠ `/superuser` | `MockEngine.mock("/user", …)` |
| Validasi anotasi | `@Path` wajib terisi | `api.cari(null)` → `IllegalArgumentException` jelas |
| WnrRequest | path di-encode | `WnrRequest.get("/u/{id}", base).addPathParam("id", "a/b")` → `a%2Fb` |
| Multipart | `MultipartBody.Part` jadi part asli | `@Multipart @POST fun up(@Part("file") p: MultipartBody.Part)` |
| Generator | angka besar, array campuran, plural | `ModelGeneratorTools.generate(...)` tanpa nama kelas aneh |
| OpenAPI | `responseType` + `items`/`nullable` | `OpenApiGenerator.build(...)` dokumen lebih akurat |

### API aditif (opsional dipakai)

| API | Kegunaan |
|---|---|
| `FingerprintDatabase.size(now: Long)` | memeriksa cache pada waktu tertentu (dipakai di test) |
| `WnrInvocationHandler.requestFor(fungsi, args)` | **internal** — membangun `Request` tanpa mengirim (seam test) |

```kotlin
println(WnrCoreConfig.VERSION)   // "2.3.1"
```

## 2.3.3 — Terbit otomatis, tanpa artefak kosong

Rilis distribusi lanjutan; tidak ada perubahan API.

| Perbaikan | Efek untuk pemakai |
|---|---|
| `publish.yml` dipicu **push tag `v*`** | artefak GitHub Packages ada beberapa menit setelah tag, tanpa menunggu Release |
| cek **tag ↔ `wnrVersion`** sebelum upload | tidak akan pernah ada artefak berlabel versi salah |
| `javadoc.jar` kosong dihapus | tidak ada lagi jar 261 B yang membingungkan (dokumentasi: README + `docs/` + sources jar) |

```kotlin
implementation("com.github.wnr-code:wnr-core:v2.3.3")  // JitPack
implementation("com.github.wnr-code:wnr-core:2.3.3")   // GitHub Packages / mavenLocal
```

## 2.3.2 — Siap dipakai orang lain

Rilis **distribusi**. Tidak ada fitur/API baru; tujuannya agar artefak bisa diambil dan
dipakai proyek lain tanpa membaca source repo.

| Kebutuhan pemakai | Cara |
|---|---|
| Ambil lewat JitPack (tanpa token) | `implementation("com.github.wnr-code:wnr-core:v2.3.2")` + `maven("https://jitpack.io")` |
| Status build JitPack | ✅ `status: ok`, `isTag: true`, JDK 17, 3 modul (`wnr-annotations`, `wnr-core`, `wnr-tools`) |
| Ambil lewat GitHub Packages | repo `maven.pkg.github.com/wnr-code/wnr-core` + token `read:packages` |
| Offline / fork | `./gradlew publishToMavenLocal` lalu `mavenLocal()` |
| Tanpa Gradle | unduh `wnr-core-<versi>.jar` dari Releases |

```kotlin
// settings.gradle.kts
repositories { mavenCentral(); maven("https://jitpack.io") }

// build.gradle.kts
dependencies { implementation("com.github.wnr-code:wnr-core:v2.3.2") }
```

```kotlin
println(WnrCoreConfig.VERSION)   // "2.3.2"
```

Bukti bahwa ini bukan klaim: job CI **`konsumen`** membuat proyek Gradle baru di luar repo,
mendeklarasikan koordinat di atas, lalu menjalankan program yang memakai
`WnrClient`, `JsonQuery`, anotasi, dan `ModelGeneratorTools` dari **jar** — bukan dari source.

## Matriks fitur per versi

| Fitur | 1.0 | 1.1 | 2.0 | 2.1.0 | 2.1.1 | 2.2.0 | 2.3.0 | 2.3.1 |
|---|---|---|---|---|---|---|---|---|
| HTTP client + timeout + logging | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| Interface beranotasi (suspend/Flow) | ✅ | ✅ | ✅ | ✅ | ✅ (payload type **fixed**) | ✅ | ✅ | ✅ |
| `WnrResponse` + helper | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| Parsing & validasi JSON | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| Generator model dari JSON | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| Retry + backoff | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| Circuit breaker | ✅ | ✅ | ✅ | ✅ | ✅ (hanya error transien) | ✅ | ✅ | ✅ |
| Upload/download progress | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| Multipart `@Part` | ❌ | ❌ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| `JsonQuery` | ❌ | ❌ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| `Pager` | ❌ | ❌ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| Coalescing request | ❌ | ❌ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| Rate limit (token bucket) | ❌ | ❌ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| `MockEngine` | ❌ | ❌ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| `WnrMetrics` | ❌ | ❌ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| `Downloader` (resume + SHA-256) | ❌ | ❌ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| OpenAPI + Markdown | ❌ | ❌ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| JSON Schema draft-07 | ❌ | ❌ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| Modul `wnr-annotations` / `wnr-tools` | ❌ | ❌ | ❌ | ✅ | ✅ | ✅ | ✅ | ✅ |
| Gradle Wrapper | ❌ | ❌ | ❌ | ✅ | ✅ | ✅ | ✅ | ✅ |
| Retry-After | ❌ | ❌ | ❌ | ✅ | ✅ | ✅ | ✅ | ✅ |
| `WnrConverter` (SPI) | ❌ | ❌ | ❌ | ✅ | ✅ | ✅ | ✅ | ✅ |
| `@Streaming` | ❌ | ❌ | ❌ | 🟡 | 🟡 | ✅ | ✅ | ✅ |
| Kotlin Multiplatform | ❌ | ❌ | ❌ | ❌ | ❌ | ✅ | ✅ | ✅ |
| Maven Central | ❌ | ❌ | ❌ | ❌ | ❌ | ✅ | ✅ | ✅ |

---
## Aturan versi (SemVer)

| Perubahan | Naikkan |
|---|---|
| Bugfix, tanpa perubahan API | **patch** (2.1.0 → 2.1.1) |
| Fitur baru kompatibel | **minor** (2.0.0 → 2.1.0) |
| Breaking change API | **major** (1.x → 2.0.0) |

Cara memeriksa versi yang dipakai saat runtime:

```kotlin
println(WnrCoreConfig.VERSION)   // "2.1.1"
```
