# Audit Fungsional 2.3.1 — "apakah fiturnya benar-benar bekerja?"

> Audit ini **bukan** audit kompilasi (itu sudah selesai di 1.1.0 / 2.1.1 / 2.3.0).
> Fokusnya satu pertanyaan: *setiap fitur yang didokumentasikan, kalau dipakai
> dengan input wajar, apakah menghasilkan perilaku yang benar?* Setiap defect yang
> ditemukan diperbaiki di source **dan** dikunci dengan test yang dijalankan nyata.

- Versi yang diaudit: `2.3.0` → hasil perbaikan dirilis sebagai **`2.3.1`**
- Tanggal: 2026-12-18
- Cakupan: `wnr-core` (runtime + proxy anotasi) dan `wnr-tools` (generator model/OpenAPI/schema)
- Hasil: **26 temuan diperbaiki**, **151 test lulus / 0 gagal** di JDK 17/21/25/27
  dengan **dependensi asli** (dijalankan GitHub Actions — lihat §4b)

---

## 1. Metode

1. **Baca jalur eksekusi**, bukan hanya signature: untuk setiap kelas publik ditelusuri
   "input apa yang masuk → cabang mana yang diambil → apa yang keluar".
2. **Tulis test yang menegakkan perilaku benar** (`AuditFuncTest`, `AuditFuncToolsTest`),
   lalu jalankan. Test yang gagal = gejala nyata; test yang lulus = fitur terbukti.
3. **Perbaiki di source**, jalankan ulang **seluruh** suite (termasuk 118 test lama)
   untuk memastikan tidak ada regresi.
4. **Catat batasan** (bagian 7) — apa yang *tidak* bisa dibuktikan di lingkungan ini.

Kejujuran soal bukti "sebelum":

- Untuk **F-02, F-04, F-23** test baru benar-benar **gagal** saat dijalankan pada
  implementasi yang belum/tahap pertama diperbaiki (mis. `Expected <2>, actual <0>`,
  `Expected value to be true`) — gejala terbukti secara eksekusi.
- Untuk temuan lain, bukti "sebelum" adalah pembacaan kode (potongan lama dikutip di
  kolom *Sebelum*) + test yang sekarang menegakkan perilaku benar. Kami tidak
  mengklaim pernah menjalankan versi lama untuk setiap temuan.

---

## 2. Ringkasan temuan

| ID | Komponen | Gejala (dampak pengguna) |
|---|---|---|
| F-01 | `RequestCoalescer` | Request yang dibatalkan meninggalkan entri gagal permanen → pemanggil berikutnya untuk URL sama langsung menerima error |
| F-02 | `MockEngine` | Rule `/user` ikut cocok dengan `/superuser` → test/mock memberi respons yang salah |
| F-03 | `JsonQuery` | Path rusak (`items[0`) mengembalikan **elemen induk**, bukan "tidak ada" |
| F-04 | `FingerprintDatabase` | Cache fingerprint tumbuh tanpa batas & entri kedaluwarsa tetap dilaporkan ada |
| F-05 | `AntiDuplicateInterceptor` | Respons 5xx **tidak** dicatat → request yang sebenarnya sudah diproses server bisa terkirim dua kali |
| F-06 | `WnrClient` (metrik) | `WnrMetrics` mencatat 200 untuk 201/204/3xx — angka metrik bohong |
| F-07 | `CircuitBreaker` | Debug log circuit breaker menyala walau `silentMode = true` |
| F-08 | `WnrClient`, `WnrCallAdapter`, `Downloader` | `CancellationException` ditelan menjadi `Error(-1)` → `job.cancel()` tidak membatalkan apa pun |
| F-09 | `WnrCallAdapter` | `WnrResponse<Unit>` pada body kosong = Error; body kosong untuk model = `Success(null)` |
| F-13 | `JsonValidator` | `List<Int>`/array primitif dilaporkan tidak valid; `List<Objek>` yang menerima objek tunggal malah valid |
| F-15 | `WnrInvocationHandler` | `@Path`/`@Url` bernilai `null` lolos validasi → URL berisi `{id}` literal |
| F-16 | `ModelGeneratorTools`, `JsonSchemaExporter` | Angka > 2^31 dipetakan `Int`/`int32` → nilai rusak |
| F-17 | `OpenApiGenerator` | `responseType` selalu kosong pada dokumentasi |
| F-18 | `OpenApiGenerator` | Nama tipe bocor (`kotlin.collections.List`) & schema tanpa `items`/`nullable` |
| F-19 | `RetryManager` | `Retry-After` raksasa → `now + delay*1000` overflow jadi negatif → retry instan |
| F-20 | `ModelGeneratorTools` | Array campuran (`[1,"a"]`) menjadi `List<Long>` → elemen string hilang saat parse |
| F-21 | `ModelGeneratorTools` | Pluralisasi menghasilkan nama kelas aneh (`Categoris`, `Addresss`) |
| F-22 | `WnrInvocationHandler` | Parameter `MultipartBody.Part` diserialisasi jadi JSON, bukan multipart |
| F-23 | `WnrMetrics` | `WnrCoreConfig.enableMetrics = true` tidak mengaktifkan metrik (ada saklar kedua) |
| F-24 | `WnrResponseExt` | `parse()` gagal pada body kosong; `safeParseOr` mengabaikan converter kustom |
| F-25 | `WnrResponse.zip` | `retryAfterMs` hilang saat dua error digabung |
| F-26 | `WnrRequest` | Nilai path ditempel mentah (spasi/`/` merusak URL), placeholder kosong tidak dilaporkan |
| F-27 | `WnrClient.getCoalesced` | Kunci penggabungan hanya URL → dua pengguna dengan token berbeda bisa berbagi satu respons |
| F-28 | `MockEngine` | `Response` dibangun tanpa `protocol` → OkHttp asli melempar `IllegalStateException` |
| F-29 | test suite | Metode `@Test` yang mengembalikan non-`Unit` → JUnit 4 `initializationError` |
| F-30 | `WnrClient` | `HttpUrl.encodedPath()` sudah dihapus di OkHttp 5 (level ERROR) → build gagal |

Nomor F-10…F-12 dan F-14 tidak dipakai (sisa penomoran saat audit berjalan); tidak ada
temuan yang hilang — daftar di atas adalah seluruh temuan.

---

## 3. Detail per temuan (sebelum → sesudah)

### F-01 — `RequestCoalescer`: slot bocor saat pemilik request dibatalkan

**Sebelum**

```kotlin
val deferred = scope.async { block() }
inFlight[key] = entry
deferred.invokeOnCompletion { inFlight.remove(key) }   // dibatalkan → entri dihapus,
                                                       // TAPI Deferred yang gagal masih dibagikan
```

Pemanggil yang menumpang menerima `CancellationException` dari pemiliknya, dan bila entri
tidak sempat dihapus, semua pemanggil berikutnya langsung gagal.

**Sesudah** — pembersihan dijalankan di `finally` + `withContext(NonCancellable)` sehingga
selalu tereksekusi walau coroutine pemilik dibatalkan; entri gagal tidak diwariskan.
Bukti: `AuditFuncTest.coalescer_slotDibebaskanSaatPemilikDibatalkan`.

### F-02 — `MockEngine`: pencocokan path memakai `endsWith` mentah

**Sebelum** — `pathOnly.endsWith(rulePath)`: rule `/user` cocok untuk `/superuser`.

**Sesudah** — `internal fun matchesPath()`: rule yang diawali `/` sudah membawa pemisah
segmen (`/api/user` cocok dengan rule `/user`), sedangkan rule tanpa `/` (`users`) hanya
cocok bila didahului `/`. Bukti: `mock_tidakCocokPadaPotonganKata` (test ini **gagal**
pada implementasi antara — bukti gejala nyata).

### F-03 — `JsonQuery`: path rusak mengembalikan induk

**Sebelum** — tokenizer mengembalikan `null` untuk path tak valid, dan `query()` menganggap
`null` sebagai "tidak ada token" lalu mengembalikan root/parent.

**Sesudah** — `tokenize` → `List<Segment>?` + `tokenizeOrNull()`; path rusak menghasilkan
`null` (tidak ditemukan). Bukti: `jsonQuery_pathRusakTidakMengembalikanElemenInduk`.

### F-04 — `FingerprintDatabase`: tumbuh tanpa batas & data basi

**Sebelum** — entri hanya dipangkas saat `save()` menulis; `exists()`/`size()` bisa
melaporkan entri kedaluwarsa, dan file terus bertambah.

**Sesudah** — `MAX_ENTRIES = 2000`, `pruneLocked(now)` dipanggil di `exists/save/size`
(plus parameter `now` opsional untuk test), dan `compactFileLocked()` menulis ulang file
saat jumlah baris jauh melebihi entri aktif. Bukti:
`fingerprintDatabase_membuangEntriKedaluwarsa` (gagal → lulus setelah perbaikan).

### F-05 — `AntiDuplicateInterceptor`: 5xx tidak dicatat

**Sebelum** — fingerprint hanya dicatat untuk respons 2xx/3xx. Server 500 bisa berarti
"request sudah diproses" → retry pengguna mengirim ulang aksi.

**Sesudah** — dicatat bila `code !in 400..499` (5xx dicatat, 4xx tidak).
Bukti: `antiDuplicate_mencatat5xxTapiTidakMencatat4xx`.

### F-06 — `WnrClient`: metrik melaporkan 200 untuk semua status

**Sebelum** — jalur metrik memakai `WnrResponse.Success` tanpa kode → semua tercatat 200.

**Sesudah** — `private data class Attempt(response, status)`; `executeRaw` mengembalikan
status asli, metrik mencatat 201/204/3xx apa adanya. Bukti:
`metrics_mencatatKodeStatusAsli`.

### F-07 — `CircuitBreaker`: debug log menembus `silentMode`

**Sebelum** — `circuitBreakerDebugLog` default `true` dan `log()` tidak memeriksa
`silentMode` → aplikasi rilis tetap mencetak log.

**Sesudah** — default `false`, `log()` menghormati `WnrCoreConfig.silentMode`.
Bukti: `circuitBreaker_silentModeBenarBenarDiam` (menangkap `PrintStream` keluaran).

### F-08 — Pembatalan ditelan

**Sebelum** — `runCatching`/`try { } catch (e: Exception)` menangkap
`CancellationException` menjadi `Error(-1, "Dibatalkan")` → `cancel()` tidak berefek,
pekerjaan tetap jalan.

**Sesudah** — `CancellationException` selalu di-`throw` ulang di `executeRaw`,
`executeStreaming`, `runCatchingSuspend`, `downloadStreamTo`. Bukti:
`adaptCall_pembatalanTetapPembatalan`.

### F-09 — `WnrResponse<Unit>` dan body kosong

**Sebelum** — `Unit` dipetakan ke `null` → `Success(null)` (melanggar non-null);
body kosong untuk model juga `Success(null)`.

**Sesudah** — `Unit`/`Void` → `Success(Unit)`; body kosong + model → `Error(-2)` dengan
pesan jelas. Bukti: `toTypedResponse_unitSuksesWalauBodyKosong`,
`toTypedResponse_bodyKosongUntukModelMenjadiError`.

### F-13 — `JsonValidator`: tipe koleksi

**Sebelum** — `List<Int>`/`IntArray` divalidasi seolah objek → error palsu;
`List<Objek>` yang menerima objek tunggal (`{...}`) tidak dilaporkan.

**Sesudah** — `isCollectionLike` (List/Set/Collection/Iterable/`isArray`); elemen
primitif tidak lagi dinilai sebagai objek; koleksi yang menerima objek dilaporkan.
Bukti: `jsonValidator_arrayPrimitifTidakLagiErrorPalsu`,
`jsonValidator_koleksiYangMenerimaObjectDilaporkan`.

### F-15 — `@Path`/`@Url`: nilai `null` tidak pernah divalidasi

**Sebelum** — loop parameter melakukan `args.getOrNull(index) ?: return@forEachIndexed`,
jadi argumen `null` **dilewati sebelum** pengecekan anotasi: `{id}` tetap di URL, error
baru muncul jauh kemudian (atau tidak sama sekali).

**Sesudah** — null hanya dilewati untuk anotasi yang boleh kosong (Query/Body/Field/Part,
semantik Retrofit); `@Path`/`@Url` memakai `requireNotNull`, dan `@Path` juga memeriksa
bahwa placeholder benar-benar ada di path. Bukti:
`path_nullDanPlaceholderHilangDitolakJelas` (test ini **gagal** sebelum perbaikan lanjutan).

### F-16 — angka besar menjadi `Int`

**Sebelum** — `JsonPrimitive.asInt()` untuk semua bilangan bulat → `9007199254740993`
menjadi nilai rusak; schema menulis `int32`.

**Sesudah** — bilangan di luar rentang `Long` → `Double`, schema `number/double`.
Bukti: `generator_angkaRaksasaMenjadiDouble`, `schema_angkaRaksasaTidakDilaporkanInt32`.

### F-17 — `responseType` OpenAPI selalu kosong

**Sebelum** — tipe dikirim apa adanya (`WnrResponse<T>`), sehingga deteksi "bukan tipe
payload" gagal dan `responseType` tidak pernah terisi.

**Sesudah** — `internal fun payloadTypeOf(KType)` membuka `WnrResponse<T>` / `Flow<…>`.
Bukti: `openApi_tipeResponsTerisi`.

### F-18 — nama tipe bocor & schema tanpa `items`

**Sebelum** — `KType.toString()` menghasilkan `kotlin.collections.List<…>`; schema array
tidak punya `items`, tipe nullable tidak ditandai.

**Sesudah** — `typeName()` rekursif + `schemaForTypeName()` menambahkan `items` dan
`nullable`. Bukti: `openApi_namaTipeTidakMembocorkanPackageKotlin`.

### F-19 — `Retry-After` raksasa → overflow

**Sebelum** — `now + seconds * 1000` overflow menjadi negatif → `retryAfterMs` negatif,
retry berjalan instan (membombardir server).

**Sesudah** — nilai di-clamp ke `Long.MAX_VALUE`. Bukti:
`parseRetryAfter_tidakOverflowUntukNilaiRaksasa`.

### F-20 — array campuran

**Sebelum** — elemen pertama menentukan tipe seluruh array → `[1,"a"]` menjadi
`List<Long>`, elemen string hilang saat parsing.

**Sesudah** — tipe per elemen; campuran primitif → `List<Any?>`. Bukti:
`generator_arrayCampuranMenjadiAny`.

### F-21 — pluralisasi nama kelas

**Sebelum** — `removeSuffix("s")` menghasilkan `Categoris`/`Addresss`.

**Sesudah** — aturan `ies → y`, `sses/shes/ches/xes/zes → -es`, `…us`/`…ss` tetap.
Bukti: `generator_pluralTidakMenghasilkanNamaAneh`.

### F-22 — `MultipartBody.Part` menjadi JSON

**Sebelum** — parameter `@Part` bertipe `MultipartBody.Part` jatuh ke cabang serialisasi
JSON → request tidak berisi file.

**Sesudah** — part eksplisit dikumpulkan (`explicitParts`) lalu `addPart()` ke
`MultipartBody`. Bukti: `multipart_partTidakDiserialisasiJadiJson`
(memeriksa `Request.body` yang benar-benar akan dikirim).

### F-23 — dua saklar metrik

**Sebelum** — `WnrMetrics.record()` hanya melihat `WnrMetrics.enabled`, padahal dokumentasi
menyuruh `WnrCoreConfig.enableMetrics = true`. Metrik tetap kosong.

**Sesudah** — `record()` aktif bila salah satu menyala. Bukti:
`metrics_mencatatKodeStatusAsli` (awalnya gagal: `Expected <2>, actual <0>`).

### F-24 — ekstensi `parse()`

**Sebelum** — `parse<Unit>()` pada body kosong selalu Error; `safeParseOr` memakai Gson
langsung sehingga konverter kustom (Moshi/Jackson) diabaikan.

**Sesudah** — `Unit` → `Success(Unit)`, body kosong + model → `Error(-2)` dengan pesan
jelas, `safeParseOr` memakai `WnrCoreConfig.converter`. Bukti:
`parse_unitSuksesDanModelKosongMenjadiError`.

### F-25 — `zip` menghilangkan `retryAfterMs`

**Sesudah** — error gabungan mempertahankan `retryAfterMs` (dari `this`, atau `other`).
Bukti: `zip_mempertahankanSaranRetryAfter`.

### F-26 — `WnrRequest`: path tidak di-encode

**Sebelum** — `path.replace("{id}", value)` mentah: `id = "a/b"` mengubah struktur URL;
placeholder yang tidak diisi lolos tanpa pesan.

**Sesudah** — nilai path di-encode per komponen (`%2F`, `%20`, …) dan placeholder yang
tersisa menghasilkan `IllegalArgumentException` yang jelas. Bukti:
`wnrRequest_pathParamDiEncodeDanPlaceholderWajib`.

### F-27 — kunci coalescing tidak memuat kredensial

**Sebelum** — kunci = `"GET $url"`. Bila token diganti di tengah jalan (login/logout) atau
header default berisi identitas pengguna, dua pemanggil berbeda bisa berbagi satu respons
— berpotensi menampilkan data pengguna lain.

**Sesudah** — kunci menyertakan hash SHA-256 (16 hex) dari token + header default
(tidak pernah menyimpan nilai mentah). Bukti: `coalescing_keyBerbedaUntukTokenBerbeda`.

### F-28 — `MockEngine` membangun `Response` tanpa `protocol`

**Sebelum** — `Response.Builder().request(…).code(…).body(…)` tanpa `.protocol(…)`.
Stub sandbox tidak memeriksanya, tetapi OkHttp asli mewajibkan `protocol` dan melempar
`IllegalStateException` saat `build()` dipanggil → interceptor mock tidak bisa dipakai.

**Sesudah** — `.protocol(Protocol.HTTP_1_1)` ditambahkan.
Bukti: build+test CI JDK 17/21/25/27 lulus dengan jar OkHttp 5.5.1 asli.

### F-29 — test `@Test` non-`Unit` (hanya terdeteksi JUnit 4)

**Sebelum** — `fun x() = runBlocking { … }` mengambil tipe hasil ekspresi terakhir
(`WnrResponse`, `Int`, …). Runner buatan sendiri mengabaikan return type, tetapi JUnit 4
menolak method non-`void` dan menggagalkan seluruh kelas dengan `initializationError`.

**Sesudah** — semua test berbentuk `fun x(): Unit = runBlocking { … }` (15 deklarasi
diperbaiki). Terbukti: `AuditFuncTest` 19 test kini berjalan di CI (sebelumnya
`initializationError`).

### F-30 — `HttpUrl.encodedPath()` dihapus di OkHttp 5

**Sebelum** — `request.url.encodedPath()` dikompilasi terhadap stub (yang mendeklarasikan
fungsi tersebut). Dengan jar OkHttp 5.5.1 asli, `encodedPath()` berstatus
`@Deprecated(level = ERROR)` → **build gagal** (`CompilationErrorException`).

**Sesudah** — `.encodedPath` (properti). Signature JVM tetap `encodedPath()`, jadi kode
konsumen yang masih memakai OkHttp 4 saat runtime tetap aman.

---

## 4. Bukti eksekusi lokal (sandbox, 2026-12-18)

Kompilasi: `kotlinc 2.5.0` (`-jvm-target 17`), stub dependensi untuk OkHttp/Gson/Okio/
coroutines (lihat batasan §7).

| Suite | Hasil |
|---|---|
| `WnrResponseTest` | 5 lulus |
| `RetryManagerTest` | 6 lulus |
| `RequestTrackingTest` | 7 lulus |
| `WnrRequestTest` | 6 lulus |
| `V2FeaturesTest` | 12 lulus |
| `V21FeaturesTest` | 11 lulus |
| `BugfixTest` | 15 lulus |
| `ConcurrencyFixTest` | 10 lulus |
| `JsonMapperTest` | 9 lulus |
| `Audit3Test` | 15 lulus |
| **`AuditFuncTest`** (baru) | **19 lulus** |
| `ModelGeneratorToolsTest` | 11 lulus |
| `JsonSchemaExporterTest` | 3 lulus |
| `GeneratorTest` | 5 lulus |
| `CliTest` | 3 lulus |
| **`AuditFuncToolsTest`** (baru) | **6 lulus** |
| **TOTAL** | **143 lulus, 0 gagal** |

Baseline sebelum audit fungsional: 118 lulus. Kenaikan 25 = 19 + 6 test baru, tanpa satu
pun test lama berubah status.

## 4b. Bukti eksekusi sungguhan — GitHub Actions (dependensi ASLI)

Celah terbesar audit sebelumnya ("`./gradlew build` belum pernah jalan") **sudah ditutup**.
Workflow [`.github/workflows/ci.yml`](../.github/workflows/ci.yml) menjalankan
`./gradlew build` di runner GitHub dengan JDK dan dependensi asli.

Hasil run `340a151` (semua hijau):

| Job | Hasil |
|---|---|
| Build & test — **JDK 17** | ✅ sukses |
| Build & test — **JDK 21** | ✅ sukses |
| Build & test — **JDK 25** | ✅ sukses |
| Build & test — **JDK 27** | ✅ sukses |
| Demo `sample-app` end-to-end | ✅ sukses |

Angka dari XML JUnit di runner: **`TEST TOTAL: 151 test, 151 lulus, 0 gagal, 0 dilewati
(17 kelas hasil)`** — 143 test yang dijalankan di sandbox **plus** 8 test
`WnrClientTest` berbasis **MockWebServer asli** yang sebelumnya tidak pernah dieksekusi.

Tiga defect lagi (F-28, F-29, F-30) ditemukan justru **karena** build asli ini — semuanya
tidak mungkin terlihat dengan stub.

---

## 5. Perubahan perilaku yang perlu diketahui (API tetap kompatibel)

Tidak ada signature publik yang dihapus. Yang berubah adalah **perilaku** pada kasus yang
sebelumnya salah:

1. `WnrCoreConfig.enableMetrics = true` sekarang benar-benar mengaktifkan metrik (dulu
   butuh `WnrMetrics.enabled = true` juga).
2. `circuitBreakerDebugLog` default `false`; log CB hanya muncul bila diminta **dan**
   `silentMode == false`.
3. Respons 5xx kini dicatat `AntiDuplicateInterceptor` (request identik berikutnya dalam
   jendela duplikat akan diblokir — ini yang diinginkan).
4. Body kosong + tipe model → `Error(-2)`, bukan `Success(null)`; `WnrResponse<Unit>` →
   `Success(Unit)`.
5. `CancellationException` tidak lagi berubah menjadi `WnrResponse.Error`.
6. `getCoalesced` tidak lagi membagikan respons antar kredensial berbeda.
7. `WnrRequest.buildUrl()` melempar `IllegalArgumentException` bila placeholder `@Path`
   tidak diisi, dan meng-encode nilai path.
8. `JsonValidator` tidak lagi melaporkan `List<Int>`/array primitif sebagai invalid.

Semua perubahan di atas hanya memengaruhi input yang sebelumnya menghasilkan **perilaku
salah**; pemakaian normal tidak berubah.

---

## 6. Sisa batasan yang masih terbuka (jujur, belum diperbaiki)

Ini bukan regresi — sudah ada sejak 2.3.0 dan **belum** disentuh di 2.3.1:

1. `CircuitBreaker` global (satu objek `object`) dipakai bersama semua `WnrClient`, sehingga
   kegagalan satu host memengaruhi host lain.
2. `TokenAuthInterceptor` menyimpan token statis global — dua klien dengan pengguna berbeda
   dalam satu proses akan saling menimpa.
3. Respons duplikat dikembalikan sebagai `Error(-1)`, yang diklasifikasikan *transient* →
   `RetryManager` bisa mengulanginya.
4. `OpenApiGenerator` masih mengabaikan `@Field/@FieldMap/@Part/@Multipart/@Headers/@Url`
   (hanya path/query/body yang didokumentasikan) dan `refFor` masih membuang generic.
5. `JsonSampleMerger` hanya menggabungkan level teratas sample JSON.
6. Metode proxy blocking masih memakai `runBlocking` di thread pemanggil.
7. `POST/PUT/PATCH` tanpa body masih mengirim `{}` (bukan body kosong). Dipertahankan demi
   kompatibilitas server yang menolak body kosong; didokumentasikan, bukan bug tersembunyi.

---

## 7. Yang tidak dapat diverifikasi di **sandbox**, dan statusnya sekarang

| Keterbatasan sandbox | Status setelah CI |
|---|---|
| `./gradlew build` tidak bisa dijalankan (JDK 27 & Maven Central tidak terjangkau) | ✅ **ditutup** — GitHub Actions menjalankan build penuh di JDK 17/21/25/27 |
| Tidak ada jar dependensi asli (OkHttp 5.5.1, Gson 2.15, coroutines 1.11) | ✅ **ditutup** — CI memakai jar asli; bahkan menemukan 3 defect baru (F-28…F-30) |
| Tidak ada eksekusi JUnit 4 asli (hanya runner kecil) | ✅ **ditutup** — 151 test via Gradle+JUnit 4, 0 gagal |
| MockWebServer tidak bisa dipakai | ✅ **ditutup** — 8 test `WnrClientTest` lulus di runner |
| JDK 27 tidak tersedia | ✅ **ditutup** — job JDK 27 hijau |
| Tidak ada request HTTP nyata | ✅ **ditutup** — 8 test + demo ke `v1.quran.cgs.my.id/api` ([`LIVE-API.md`](LIVE-API.md)) |

Yang **masih** belum diverifikasi (jujur):

1. ~~**Request HTTP nyata ke server eksternal**~~ — ✅ **ditutup** oleh
   [`live-api.yml`](../.github/workflows/live-api.yml): 8 integration test + demo memanggil
   `https://v1.quran.cgs.my.id/api` sungguhan (hasil: 8 lulus, `coalescedJoins=2`). Rincian:
   [`LIVE-API.md`](LIVE-API.md). Yang **belum**: alur autentikasi (token/OAuth/401).
2. **Android device/emulator** — modul ini JVM murni; perilaku di ART + desugaring belum diuji.
3. **Upload multipart byte-per-byte dengan `MultipartBody` asli** — sudah diuji bentuk
   request-nya (`MultipartBody`, jumlah part), belum diuji isi wire-format (boundary) lawan server.
4. **`@Streaming` dengan file besar nyata** — jalur error sudah diuji, jalur sukses belum.

## 8. Cara menjalankan ulang test

```bash
./gradlew :wnr-core:test :wnr-tools:test
```

atau, tanpa Gradle (seperti pada audit ini): kompilasi `wnr-annotations` → `wnr-core` →
`wnr-tools`, lalu jalankan `AuditFuncTest` dan `AuditFuncToolsTest` dengan
`-Xfriend-paths` ke direktori kelas modul utama (dibutuhkan karena test memakai anggota
`internal`).

---

Dokumentasi terkait: [`AUDIT-2.3.0.md`](AUDIT-2.3.0.md) (audit dependensi),
[`PANDUAN.md`](PANDUAN.md) (cara pakai), [`VERSI-FITUR.md`](VERSI-FITUR.md) (fitur per versi).
