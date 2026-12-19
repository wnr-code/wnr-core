# Changelog

Semua perubahan penting pada proyek ini didokumentasikan di file ini.
Format mengikuti [Keep a Changelog](https://keepachangelog.com/id/1.1.0/) dan
[Semantic Versioning](https://semver.org/lang/id/).

---

## [2.3.3] — 2026-12-19

Rilis distribusi lanjutan: artefak **terbit otomatis begitu tag di-push**, dan
tidak ada lagi artefak kosong. Tidak ada perubahan API.

### Ditambahkan

- `publish.yml` kini juga dipicu **`push` tag `v*`** — artefak GitHub Packages tersedia
  beberapa menit setelah tag, tidak menunggu GitHub Release (dulu bergantung pada
  event `release: published` yang tidak pernah terpicu oleh `GITHUB_TOKEN`).
- Langkah **cek tag ↔ `wnrVersion`**: build merah bila tag tidak sama dengan versi,
  sehingga tidak mungkin terbit artefak berlabel salah.

### Diubah

- Pemicu publikasi disederhanakan menjadi **satu jalur** (`push` tag `v*` + manual).
  `release: published` dan `workflow_run` dihapus karena keduanya memicu publikasi
  kedua untuk versi yang sama dan Maven menolak menimpa versi (409 Conflict).
- `wnr-core` tidak lagi memproduksi `javadoc.jar` kosong (~261 B). Dokumentasi tersedia
  di README/`docs/` dan `-sources.jar`; JitPack menyediakan javadoc sendiri.

### Migrasi

Tidak ada perubahan kode maupun API. Bila memakai JitPack, versi = nama tag:

```kotlin
implementation("com.github.wnr-code:wnr-core:v2.3.3")
```

---

## [2.3.2] — 2026-12-19

Rilis **distribusi**: artefak kini benar-benar bisa diambil dan dipakai proyek lain,
dengan **satu koordinat** di semua kanal. Tidak ada perubahan API; hanya `group` artefak
yang diseragamkan (lihat *Migrasi* di README).

### Diubah

- **`group` proyek → `com.github.wnr-code`** (dulu `com.wnr`). Akibatnya POM yang terbit
  tidak lagi berbeda dari koordinat di README, dan dependency antar modul
  (`wnr-core` → `wnr-annotations`) dapat di-resolve oleh konsumen. Sebelumnya POM
  menulis `com.wnr:wnr-annotations` yang **tidak pernah terbit** dengan group itu.
- Versi diambil dari satu properti Gradle (`wnrVersion` di `gradle.properties`);
  CI memeriksa kesesuaiannya dengan `WnrCoreConfig.VERSION`.
- `LICENSE` dirapikan (tautan lama dihapus, tahun 2025–2026).

### Ditambahkan

- **GitHub Packages**: `publishing.repositories` + workflow
  [`.github/workflows/publish.yml`](../.github/workflows/publish.yml) — terbit otomatis saat
  GitHub Release dipublikasikan (atau manual dengan dry-run).
- **Job CI `konsumen`**: menerbitkan ke `mavenLocal`, lalu membangun proyek Gradle
  **terpisah di luar repo** yang hanya memakai artefak terbit (`WnrClient`, `JsonQuery`,
  anotasi, `ModelGeneratorTools`). Ini bukti nyata "bisa dipakai orang lain".
- **`jitpack.yml`** — menetapkan `openjdk17` untuk build JitPack.
- **`docs/PUBLIKASI.md`** — empat kanal instalasi (JitPack, GitHub Packages, mavenLocal,
  jar), contoh Maven XML, troubleshooting, dan checklist rilis maintainer.
- **Berkas komunitas**: `CONTRIBUTING.md`, `SECURITY.md`, `CODE_OF_CONDUCT.md`,
  `.github/ISSUE_TEMPLATE/{bug_report,feature_request,config}.yml`,
  `.github/pull_request_template.md`.
- Metadata POM dilengkapi (`developers.name` untuk semua modul).

### Catatan

- Maven Central tetap **belum** (butuh signing GPG + verifikasi namespace Sonatype).
- JitPack mem-build tag otomatis; verifikasinya di luar jangkauan sandbox CI proyek ini.

---

## [2.3.1] — 2026-12-18

Rilis **audit fungsional**: setiap fitur diuji apakah benar-benar bekerja, bukan hanya
kompilasi. **23 defect diperbaiki**, **143 test lulus / 0 gagal** (baseline 118 tidak
regresi). Semua perubahan **backward-compatible** — tidak ada API publik yang dihapus
atau diubah signaturnya; yang berubah hanya perilaku pada kasus yang sebelumnya salah.

Rincian lengkap + bukti + batasan: **[docs/AUDIT-FUNGSIONAL.md](docs/AUDIT-FUNGSIONAL.md)**.

### Diperbaiki (audit fungsional 2.3.1)

- **F-01** `RequestCoalescer` membocorkan slot saat pemilik request dibatalkan → pemanggil
  berikutnya untuk URL sama langsung menerima error. Pembersihan kini `NonCancellable`.
- **F-02** `MockEngine` mencocokkan path dengan `endsWith` mentah: rule `/user` ikut cocok
  dengan `/superuser`. Kini pencocokan memperhatikan batas segmen.
- **F-03** `JsonQuery` mengembalikan **elemen induk** untuk path rusak (`items[0`).
  Sekarang `null` (tidak ditemukan).
- **F-04** `FingerprintDatabase` tumbuh tanpa batas dan melaporkan entri kedaluwarsa
  sebagai ada. Kini `MAX_ENTRIES = 2000`, pemangkasan di `exists/save/size`, dan file
  dipadatkan (`compactFileLocked`).
- **F-05** `AntiDuplicateInterceptor` tidak mencatat respons 5xx — aksi yang sudah diproses
  server bisa terkirim dua kali. Kini dicatat bila `code !in 400..499`.
- **F-06** Metrik mencatat **200 untuk semua** status. `executeRaw` kini memakai
  `Attempt(response, status)` sehingga 201/204/3xx tercatat apa adanya.
- **F-07** `circuitBreakerDebugLog` default `false` dan `log()` menghormati `silentMode`.
- **F-08** `CancellationException` ditelan menjadi `Error(-1)` (di `WnrClient`,
  `WnrCallAdapter`, `Downloader`) sehingga `cancel()` tidak berefek. Kini selalu dilempar ulang.
- **F-09** `WnrResponse<Unit>` pada body kosong = Error; body kosong + model = `Success(null)`.
  Kini `Unit`/`Void` → `Success(Unit)`, dan body kosong + model → `Error(-2)`.
- **F-13** `JsonValidator` salah menilai tipe koleksi: `List<Int>`/array primitif dilaporkan
  invalid; `List<Objek>` yang menerima objek tunggal malah valid.
- **F-15** `@Path`/`@Url` bernilai `null` tidak pernah divalidasi (argumen null dilewati
  lebih awal) sehingga `{id}` ikut terkirim. Kini `requireNotNull` + cek placeholder.
- **F-16** Angka di luar rentang `Long` dipetakan `Int`/`int32` di generator & schema.
  Kini `Double` / `number/double`.
- **F-17** `OpenApiGenerator` selalu menulis `responseType` kosong. Kini `payloadTypeOf()`
  membuka `WnrResponse<T>` / `Flow<…>`.
- **F-18** Nama tipe bocor ke dokumentasi (`kotlin.collections.List`) dan schema array tanpa
  `items`. Kini `typeName()` rekursif + `schemaForTypeName()` (`items`, `nullable`).
- **F-19** `Retry-After` raksasa membuat `now + delay` overflow → retry instan. Kini
  di-clamp ke `Long.MAX_VALUE`.
- **F-20** Array campuran (`[1,"a"]`) menjadi `List<Long>`. Kini tipe per elemen; campuran
  primitif → `List<Any?>`.
- **F-21** Pluralisasi nama kelas menghasilkan `Categoris`/`Addresss`. Kini aturan
  `ies→y`, `…ses→-es`, dan `…us`/`…ss` dipertahankan.
- **F-22** Parameter `MultipartBody.Part` diserialisasi menjadi JSON. Kini menjadi bagian
  multipart asli (`explicitParts` → `addPart`).
- **F-23** `WnrCoreConfig.enableMetrics = true` tidak mengaktifkan metrik karena ada saklar
  kedua (`WnrMetrics.enabled`). Kini salah satu menyala = aktif.
- **F-24** `parse<Unit>()` gagal pada body kosong; `safeParseOr` mengabaikan converter
  kustom. Kini `Unit` → `Success(Unit)`, body kosong + model → `Error(-2)` dengan pesan
  jelas, dan `safeParseOr` memakai `WnrCoreConfig.converter`.
- **F-25** `WnrResponse.zip` menghilangkan `retryAfterMs`. Kini dipertahankan.
- **F-26** `WnrRequest` menempel nilai path mentah (spasi/`/` merusak URL) dan tidak
  melaporkan placeholder kosong. Kini di-encode per komponen + `IllegalArgumentException`.
- **F-27** `getCoalesced` memakai kunci `"GET $url"` saja → dua kredensial berbeda bisa
  berbagi satu respons. Kunci kini memuat hash token + header default.
- **F-28** `MockEngine.interceptor()` membangun `Response` tanpa `protocol` → OkHttp asli
  melempar `IllegalStateException`. Kini memakai `Protocol.HTTP_1_1`.
- **F-29** Metode `@Test` berbentuk `fun x() = runBlocking { … }` mengembalikan non-`Unit`
  → JUnit 4 gagal dengan `initializationError`. Semua test kini `: Unit`.
- **F-30** `HttpUrl.encodedPath()` sudah dihapus di OkHttp 5 (deprecation level ERROR) →
  build gagal. Diganti properti `.encodedPath` (signature JVM sama).

### CI (GitHub Actions)

- `.github/workflows/ci.yml` — `./gradlew build` + seluruh test pada **JDK 17/21/25/27**
  dengan dependensi **asli**, ringkasan jumlah test, unggah laporan, dan job demo
  `sample-app` end-to-end. `max-parallel: 1` untuk menghindari HTTP 429 Maven Central.
- `.github/workflows/release.yml` — dipicu tag `v*`: build ulang dari tag lalu lampirkan
  jar tiap modul ke GitHub Release.
- Hasil run nyata: **151 test, 151 lulus, 0 gagal (17 kelas)** di keempat JDK.

### Integration test ke API sungguhan

- **`LiveApiTest`** (8 test) memanggil `https://v1.quran.cgs.my.id/api` — GET + parsing model,
  `JsonQuery` tanpa model, proxy `@GET/@Path`, 404 sebagai `WnrResponse.Error`, `executeStreaming`,
  `WnrMetrics`, dan `RequestCoalescer` (`coalescedJoins=2`). Otomatis **skip** bila env
  `WNR_LIVE_API` kosong, sehingga `./gradlew build` tetap deterministik.
- **`sample-app` task `liveDemo`** (`QuranLiveDemo.kt`) — demo 5 bagian dengan exit code 1 bila ada
  yang gagal.
- **`.github/workflows/live-api.yml`** — manual / push bersyarat / mingguan, probe `curl`,
  jalankan test + demo, laporkan hasil ke commit comment.
- Hasil run `fffa296`: **8 test, 8 lulus, 0 gagal**; demo sukses (114 surah dalam 445 ms).

### Ditambahkan (aditif, untuk kebutuhan audit)

- `WnrMetrics` menghormati `WnrCoreConfig.enableMetrics` (lihat F-23).
- `FingerprintDatabase.size(now: Long = System.currentTimeMillis())` — parameter opsional
  agar perilaku pemangkasan dapat diuji.
- `AuditFuncTest` (19 test) + `AuditFuncToolsTest` (6 test) sebagai jaring pengaman tetap.
- `WnrInvocationHandler.requestFor(function, args)` — **internal**, seam untuk test bentuk
  request (bukan API publik).

---

## [2.3.0] — 2026-12-18

Rilis **upgrade dependensi + audit perbaikan**. Semua perubahan **backward-compatible**:
tidak ada API publik yang dihapus atau diubah signaturnya; yang ditambah hanya
fungsi/kapabilitas baru (lihat bagian *Ditambahkan*).

### Diubah (dependensi & plugin)

| Komponen | Sebelum | Sesudah | Catatan |
|---|---|---|---|
| OkHttp (+ mockwebserver) | 4.12.0 | **5.5.1** | `Response.body` kini **non-null**; MockWebServer koordinat baru (`mockwebserver3`) tersedia, artefak lama tetap dipakai agar test kompatibel |
| Gson | 2.10.1 | **2.15.0** | parsing lebih ketat (BOM, digit non-ASCII, surrogate), `Map` default `LinkedHashMap` |
| kotlinx-coroutines | 1.7.3 | **1.11.0** | stabil terbaru; 1.12.0 masih RC dan **breaking** (`NonCancellable` → `nonCancellable`, `await` → `consume`) sehingga sengaja tidak dipakai |
| kotlinx-serialization-json | 1.6.3 | **1.13.0** | 1.13.0 mengembalikan perilaku exception 1.11.x (1.12.0 sempat breaking) |
| Kotlin plugin | 2.5.0 | 2.5.0 | sudah terbaru |
| JUnit 4 | 4.13.2 | 4.13.2 | rilis final; tidak ada jalur upgrade di JUnit 4 |

### Diperbaiki (audit 2.3.0)

Rincian lengkap + bukti: **[docs/AUDIT-2.3.0.md](docs/AUDIT-2.3.0.md)**.

- **D-01** `AntiDuplicateInterceptor` bisa **memblokir upload berbeda**. Body
  streaming/one-shot tidak dapat dibaca tanpa merusak request, dan semua body seperti
  itu dulu memakai penanda fingerprint yang sama. Sekarang fingerprint body yang tidak
  terbaca menghasilkan `null` (`RequestFingerprint.fromOrNull`) dan pengecekan duplikat
  **dilewati**, bukan salah blokir. `RequestFingerprint.from` tetap ada (dengan penanda
  unik berbasis `contentLength`) untuk kompatibilitas.
- **D-02** `RequestHistoryTracker` hanya membersihkan entri kedaluwarsa di `add()`,
  sehingga `size()`/`getAll()`/`exists()` bisa melaporkan data basi bila aplikasi hanya
  membaca. Pembersihan kini juga terjadi di `exists()`, `size()`, dan `getAll()`.
- **D-03** `JsonParser.isValidJson` memakai parser Gson yang **lenient**: `{nama:"Ani"}`,
  `{'a':1}`, `01`, dan `{"a":1} xyz` dianggap valid. Diganti validator ketat RFC 8259
  baru (`JsonSyntax`, tanpa dependensi) yang juga membatasi kedalaman 512.
- **D-04** `JsonValidator` memberi **false positive/false negative** pada list bertipe
  generik (`List<*>`, `List<Any>`, `Map<String, …>`) dan tidak memeriksa elemen list
  primitif; elemen list yang bukan object juga dilewati diam-diam. Ketiga jalur diperbaiki
  + pesan error menunjuk indeks (`items[0]`).
- **D-05** Log hanya meredaksi **header**; `?access_token=…` dan `"password":"…"` pada
  body tercetak apa adanya. Ditambahkan `Logger.redactUrl` dan `Logger.redactJson`
  (mengikuti switch `redactSensitiveHeaders` yang sudah ada).
- **D-06** `DownloadHelper` memakai `by lazy` untuk OkHttpClient sehingga perubahan
  `connectTimeoutSeconds`/`downloadTimeoutSeconds` **diabaikan selamanya** setelah
  pemakaian pertama. Sekarang client dibangun ulang saat config berubah, plus
  `DownloadHelper.invalidateClient()`.
- **D-07** `ProgressRequestBody` memanggil `sink.flush()` setiap 8 KB (syscall per 8 KB,
  upload lambat). Flush kini sekali di akhir penulisan. Logika persentase
  (`lastPercent`) tidak diubah.

### Ditambahkan

- `JsonSyntax` — validator sintaks JSON ketat, tanpa dependensi eksternal.
- `RequestFingerprint.fromOrNull(request, includeHeaders, hmacKey)` — fingerprint `null`
  bila body tidak dapat dibaca dengan aman.
- `DownloadHelper.invalidateClient()` — buang cache OkHttpClient.
- `Logger.redactUrl(url)` dan `Logger.redactJson(json)` — dapat dipakai ulang di log aplikasi.
- `RequestHistoryTracker.size(now)` / `getAll(now)` — parameter waktu opsional (default tetap).
- Test regresi baru `Audit3Test` (15 test) untuk seluruh temuan di atas, termasuk test
  `RateLimitInterceptor` yang sebelumnya tidak ada.

### Catatan migrasi OkHttp 4 → 5

- `Response.body` **non-null**. Pemakaian `response.body?.…` di kode ini tetap
  dipertahankan (aman di kedua versi; hanya memicu peringatan "unnecessary safe call"
  di OkHttp 5) sehingga library masih bisa dipakai dengan OkHttp 4 oleh konsumen.
- `ResponseBody.create(...)`/`MediaType.parse(...)` tetap tersedia di OkHttp 5.
- Untuk `MockWebServer` baru, gunakan koordinat `com.squareup.okhttp3:mockwebserver3`
  (paket `mockwebserver3`); koordinat lama masih dipublikasikan untuk kompatibilitas.

## [2.2.0] — 2026-12-18

Rilis **kompatibilitas toolchain**: proyek kini bisa di-build di **JDK 17 s/d 27**
(termasuk JDK 27 yang Anda pakai). Tidak ada perubahan API library.

### Diubah (toolchain)

- **Gradle Wrapper 8.11.1 → 9.9.4.** Gradle 8.11.1 hanya bisa berjalan sampai JDK 23;
  JDK 27 baru didukung sejak Gradle 9.8.0. Tanpa kenaikan ini, `./gradlew` gagal start
  di JDK 24+ sebelum satu baris kode dikompilasi. Jar wrapper diambil dari tag resmi
  `gradle/gradle v9.9.4` (manifest + `Main-Class` diverifikasi).
- **Kotlin 2.1.0 → 2.5.0.** KGP 2.5.0 mensyaratkan Gradle ≥ 8.14 (`GradleCompatibilityCheck.kt`)
  dan Kotlin 2.5.0 adalah versi yang diuji bersama Gradle 9.x.
- **`networkTimeout` wrapper 10s → 60s.**

### Diubah (konfigurasi JDK)

- **Satu sumber kebenaran:** `gradle.properties` → `wnr.jvmTarget` (default 17). Keempat modul
  menerjemahkannya ke Kotlin `jvmTarget`, Java `sourceCompatibility/targetCompatibility`,
  dan `javac --release`.
- **Toolchain tidak lagi dipaku 17** di setiap modul. Sebelumnya, mesin yang hanya punya JDK 27
  gagal dengan `No matching toolchains found`. Sekarang build memakai JDK yang menjalankan
  Gradle dan tetap menghasilkan bytecode `wnr.jvmTarget`.
- **Toolchain opsional** lewat `-Pwnr.toolchainJvm=…`, divalidasi harus sama dengan
  `wnr.jvmTarget` (kalau tidak → pesan error jelas, bukan "Inconsistent JVM-target").
- **`sample-app` tidak lagi hardcode 17** — mengikuti properti yang sama dengan modul lain.
- Nama lama `-PwnrTargetJvm` tetap didukung (dialias ke `wnr.jvmTarget`).
- Repositori dipindah sepenuhnya ke `settings.gradle.kts` (blok `allprojects { repositories }`
  dihapus; Gradle 9 mengabaikannya bila `PREFER_SETTINGS`).

### Dokumentasi

- `docs/KOMPATIBILITAS-JDK.md` (baru): dari mana versi JDK berasal, tabel JDK→Gradle
  (sumber resmi), kenapa 9.9.4 + Kotlin 2.5.0, cara mengubah target, troubleshooting.

### Verifikasi

| Pemeriksaan | Hasil |
|---|---|
| Kompilasi source + test dengan **Kotlin 2.5.0 / JDK 25**, `-jvm-target 17` | ✅ 0 error (annotations 76, core 112, tools 24, sample 7, test 96 + 8) |
| Target bytecode 17/21/25/27 via kotlinc 2.5.0 | ✅ major 61/65/69/71 |
| Wrapper jar 9.9.4 (tag resmi) | ✅ 49.154 byte, `Main-Class: org.gradle.wrapper.GradleWrapperMain` |
| `./gradlew build` di JDK 27 | ❌ belum bisa dijalankan di sandbox (tanpa Gradle/Maven, tanpa JDK 27) |

---

## [2.1.1] — 2026-12-18

Rilis "audit kedua". **Tidak ada API yang dihapus** — 22 bug diperbaiki (16 dari audit utama,
6 dari audit lanjutan konkurensi), masing-masing dengan regression test. Bukti lengkap:
[`docs/AUDIT-2.1.1.md`](docs/AUDIT-2.1.1.md).

### Diperbaiki (kritis & tinggi)

- **Payload fungsi `suspend` selalu `null`** — JVM mengompilasi
  `Continuation<? super WnrResponse<T>>`; `WnrCallAdapter` hanya membaca `upperBounds`.
  Akibatnya `suspend fun getUser(): WnrResponse<User>` mengembalikan **String mentah** dan
  melempar `ClassCastException`. `unwrap()` kini membaca lower-bound wildcard dan dipakai juga
  oleh `rawClassOf`/`readableName`.
- **Circuit breaker terbuka karena 4xx** — hanya kegagalan transien (`RetryManager.isTransientFailure`)
  yang dihitung; 400/401/404 tidak lagi memblokir semua request.
- **Fungsi bertipe `String`** — hasil dikembalikan sebagai body mentah, bukan `WnrResponse`.
- **`@Path` tanpa encoding** — nilai di-encode (`%20`, `%2F`) sebelum menggantikan placeholder.
- **`@QueryMap/@HeaderMap/@FieldMap` bernilai `null`** — entri dilewati, tidak dikirim `"null"`.
- **`@Field` tanpa `@FormUrlEncoded` dan `@Body` pada GET/HEAD/DELETE** — sekarang gagal dengan
  pesan yang menjelaskan kesalahan.
- **`WnrRequest` menulis spasi sebagai `+`** — diganti `%20` (RFC 3986).
- **CLI `WnrModelGenCli`** — opsi panjang `--input/--output/--root/--package` benar-benar bekerja,
  `-i -` membaca stdin, import `@SerializedName` hanya ditulis bila dipakai.

### Diperbaiki (sedang & rendah)

- `Logger.isEnabled()` menghormati `debugMode` (sebelumnya log debug tidak pernah muncul).
- `User-Agent` tidak lagi menimpa header yang sudah di-set pemanggil.
- `parse()`/`parseList()` memakai `WnrCoreConfig.converter` + `TypeToken` (bukan Gson langsung).
- Extension `map` meneruskan `retryAfterMs`; extension `isSuccess()/isError()` duplikat dihapus.
- `executeStreaming` mencatat metrik (sukses & gagal).
- `Downloader` sungguh menghitung SHA-256 saat `overwrite = false` dan mengembalikan `Failure`
  bila tidak cocok (sebelumnya hanya menggemakan nilai yang diminta).
- `WnrCoreConfig.mockFallbackToNetwork` (default `true`): mock tanpa rule bisa gagal cepat.
- `RequestCoalescer.clear()` yang tidak aman dihapus; `TokenBucket` menolak `count > capacity`
  (sebelumnya bisa menggantung selamanya).

### Dokumentasi

- `docs/VERSI-FITUR.md` (baru): fitur tiap versi 1.0.0 → 2.1.1 + cara pakainya.
- `docs/AUDIT-2.1.1.md` (baru): metode, temuan B-01…B-28, bukti, risiko tersisa, checklist rilis.
- `docs/PANDUAN.md`: contoh `ProgressListener` diperbaiki, flag CLI diperbaiki (`-i/-o/-r/-p`),
  versi diseragamkan.
- `README.md`, `FEATURES.md`, `CHANGELOG.md`: angka & versi 2.1.1.

### Diubah (perilaku)

- Query memakai `%20` (bukan `+`).
- Error 4xx tidak menaikkan counter circuit breaker.
- `parse()` mengikuti konverter global.

### Diperbaiki (audit lanjutan: RequestCoalescer & RateLimiter)

Enam temuan konkurensi yang tidak terlihat pada test satu-thread, dibuktikan dengan beban paralel:

- **`RequestCoalescer` klaim slot tidak atomik** — cek dan sisip memakai dua `withLock` terpisah,
  sehingga dua pemanggil paralel bisa sama-sama menjadi pemilik dan **request terkirim dua kali**.
  Reproduksi: 24 pemanggil paralel + gerbang, **3 dari 400 putaran** menghasilkan eksekusi ganda;
  setelah perbaikan **0/400**. Klaim kini atomik dalam satu `withLock`, penghapusan hanya bila
  slot masih miliknya.
- **Pembatalan pemilik menulari penumpang** — penumpang menerima `CancellationException`
  (bisa membatalkan scope-nya sendiri). Sekarang menjadi
  `WnrResponse.Error(-1, "Request dibatalkan oleh pemanggil lain")` selama konteksnya masih aktif.
- **`TokenBucket` menerima `count` negatif** — `tokens -= (-5)` justru **menambah** token melebihi
  kapasitas. Validasi kini `count in 1..capacity`.
- **Waktu tunggu dipotong bukan dibulatkan** — 333,3 ms menjadi 333 ms sehingga terjadi tidur
  ganda; kini `ceil` (334 ms).
- **`RateLimitInterceptor` bisa melampaui batas laju** — setelah tidur ia memanggil
  `tryAcquire()` **tanpa** memeriksa hasilnya, jadi request tetap dikirim walau token gagal
  diambil. Kini memakai `TokenBucket.tryAcquireWaiting()` (loop + batas waktu) dan
  menggagalkan request dengan `IOException`, sambil menambah `rejectedRequests()`.
- **Coalescing hanya bisa diatur global** — ditambah parameter `coalesce` pada
  `WnrClient.getCoalesced()`.

API aditif: `TokenBucket.tryAcquireWaiting()`, `RateLimitInterceptor.rejectedRequests()`,
`RequestCoalescer.isInFlight()`.

### Test

- **94 lulus, 0 gagal** (12 kelas; sebelumnya 66 di 2.1.0).
- `BugfixTest` (15 test), `CliTest` (3 test), `ConcurrencyFixTest` (10 test) baru.
- Kompilasi 6 langkah: 0 error, 320 class.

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
