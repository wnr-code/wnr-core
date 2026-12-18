# 🔍 Audit 2.3.0 — Upgrade Dependensi & Perbaikan Defect

**Tanggal:** 18 Desember 2026
**Versi:** 2.3.0 (dari 2.2.0)
**Ruang lingkup:** (1) upgrade plugin & dependensi ke versi stabil terbaru, (2) perbaikan
seluruh temuan audit yang masih terbuka — bukan sekadar didokumentasikan.
**Repo:** <https://github.com/wnr-code/wnr-core>

---

## 1. Ringkasan

| Temuan | Status | Bukti |
|---|---|---|
| D-01 Anti-duplikat salah memblokir upload berbeda | ✅ Diperbaiki | `Audit3Test.fingerprint_bodyOneShotTidakDapatDipercaya`, `…bodyBiasaDihitungDanBerbeda` |
| D-02 History duplikat tidak dibersihkan saat dibaca | ✅ Diperbaiki | `Audit3Test.requestHistory_membersihkanEntriKedaluwarsaSaatDibaca` |
| D-03 `isValidJson` lenient (JSON rusak dianggap valid) | ✅ Diperbaiki | `Audit3Test` (4 test JSON) |
| D-04 `JsonValidator` false positive/negative list & map | ✅ Diperbaiki | `Audit3Test` (4 test struktur) |
| D-05 Redaksi log hanya header | ✅ Diperbaiki | `Audit3Test.logger_meredaksiQuerySensitif`, `…FieldJsonSensitif` |
| D-06 Client download "beku" (`by lazy`) | ✅ Diperbaiki | `Audit3Test.downloadHelper_clientDibangunUlangSaatTimeoutBerubah` |
| D-07 `flush()` tiap 8 KB saat upload | ✅ Diperbaiki | verifikasi kode + upload progress test lama |
| RateLimitInterceptor tanpa test | ✅ Ditambahkan | `Audit3Test.rateLimit_meloloskanSesuauKapasitasLaluMenolak` |

Seluruh 103 test lama + 15 test baru = **118 test lulus** di lingkungan verifikasi (lihat §6).

---

## 2. Matriks dependensi (diverifikasi 18 Des 2026)

| Komponen | Lama | Baru | Sumber verifikasi |
|---|---|---|---|
| OkHttp + mockwebserver | 4.12.0 | **5.5.1** | tag `parent-5.5.1`, dump API `okhttp/api/jvm/okhttp.api` |
| Gson | 2.10.1 | **2.15.0** | release `gson-parent-2.15.0` (24 Okt 2026) |
| kotlinx-coroutines | 1.7.3 | **1.11.0** | release 1.11.0 (8 Mei 2026) |
| kotlinx-serialization-json | 1.6.3 | **1.13.0** | release v1.13.0 (11 Nov 2026) |
| Kotlin (KGP) | 2.5.0 | 2.5.0 | sudah terbaru |
| JUnit 4 | 4.13.2 | 4.13.2 | rilis final |

### Mengapa bukan versi lain

- **coroutines 1.12.0** masih `-rc01` dan mengandung perubahan **breaking**
  (`NonCancellable` → `nonCancellable`, `await` → `consume`). Untuk SDK library,
  memaksa konsumen pindah ke RC tidak dapat diterima.
- **serialization 1.13.0** justru **mengembalikan** perilaku exception 1.11.x setelah
  1.12.0 sempat membungkus exception (breaking). 1.13.0 = pilihan paling konservatif.
- **Gson 2.15.0** mengubah default `Map` menjadi `LinkedHashMap` dan memperketat parsing
  (BOM, digit non-ASCII, unpaired surrogate). Tidak ada API kami yang bergantung pada
  `HashMap` acak, sehingga aman.
- **OkHttp 5.5.1**: `Response.body` menjadi **non-null**. Semua pemakaian di kode ini
  sudah aman di kedua versi (lihat §4).

---

## 3. Detail perbaikan

### D-01 — Anti-duplikat salah memblokir request berbeda

**Masalah.** `RequestFingerprint` memetakan setiap body yang tidak terbaca
(`isOneShot()`, `isDuplex()`, atau `writeTo` melempar exception) ke penanda yang sama,
yaitu `"<stream>"` / `"<unreadable>"`. Akibatnya dua upload **berbeda** dengan URL &
method sama mendapat fingerprint identik, lalu `AntiDuplicateInterceptor` memblokir yang
kedua sebagai "duplikat".

**Perbaikan.**
- `RequestFingerprint.fromOrNull(request, …)` mengembalikan `null` bila body tidak dapat
  dibaca dengan aman.
- `AntiDuplicateInterceptor` memakai `fromOrNull`; bila `null`, pengecekan duplikat
  **dilewati** (dengan log saat debug) — salah blokir lebih buruk daripada tidak dedupe.
- `RequestFingerprint.from` dipertahankan (kompatibilitas) dan sekarang memakai penanda
  unik berbasis `contentLength()`.

### D-02 — Entri kedaluwarsa tidak pernah dibersihkan saat hanya membaca

`prune()` hanya dipanggil dari `add()`. Aplikasi yang selesai mengirim request lalu hanya
membaca `exists()`/`size()`/`getAll()` akan melihat data basi (dan `size()` salah).
Kini ketiganya memanggil `prune()` lebih dulu; `size()`/`getAll()` menerima `now`
opsional sehingga perilaku default tidak berubah.

### D-03 — Validasi JSON lenient

`com.google.gson.JsonParser.parseString` bersifat lenient: `{nama:"Ani"}`, `{'a':1}`,
`01`, `{"a":1} xyz` semuanya "valid". Ditambahkan `JsonSyntax` (≈180 baris, tanpa
dependensi) yang menegakkan RFC 8259:

- kunci wajib berkutip ganda, string hanya kutip ganda;
- angka tanpa nol di depan / tanpa `+` / tanpa titik menggantung;
- menolak teks sisa setelah dokumen, karakter kontrol mentah, escape tak dikenal;
- kedalaman maksimum 512 (proteksi stack overflow dari input jahat).

`JsonParser.isValidJson` dan `JsonValidator.isValidJson` sekarang memakai ini.

### D-04 — Validator struktur: list/map generik

| Kasus | Sebelum | Sesudah |
|---|---|---|
| `List<*>`, `List<Any>`, `Set<Any>` | dianggap model → error palsu "harus JSON object" | dilewati dengan benar |
| `List<Int>` berisi `"abc"` | tidak dicek (lolos) | dilaporkan: tipe tidak cocok |
| `Map<String, Int>` bernilai string | tidak dicek | dilaporkan |
| `List<Model>` berisi `"bukan objek"` | dilewati diam-diam | dilaporkan: `items[0]` harus JSON object |

### D-05 — Redaksi log

Sebelumnya hanya nama header sensitif yang disamarkan. Parameter query sensitif
(`token`, `api_key`, `password`, `signature`, `otp`, …) dan field JSON sensitif
(termasuk `cvv`, `nik`, `ktp`) kini disamarkan oleh `Logger.redactUrl`/`Logger.redactJson`.
Tetap mengikuti switch `WnrCoreConfig.redactSensitiveHeaders`.

### D-06 — Client download beku

`private val client by lazy { … }` membaca timeout sekali saja; perubahan config setelah
itu tidak berpengaruh. Kini client di-cache berdasarkan pasangan timeout dan dibangun
ulang bila nilainya berubah, plus `invalidateClient()`.

### D-07 — Flush per 8 KB

`ProgressRequestBody.writeTo` memanggil `sink.flush()` setiap chunk 8 KB → satu syscall
per 8 KB, memperlambat upload. Flush dipindah ke akhir penulisan (OkHttp sudah mengatur
buffering). Logika persentase (`lastPercent`) **tidak** diubah agar tidak mengubah
perilaku listener.

---

## 4. OkHttp 5: dampak dan keputusan

| Perubahan OkHttp 5 | Dampak ke kode ini |
|---|---|
| `Response.body` non-null | Semua akses memakai `?.`/`?:` defensif → tetap kompilasi di 4 & 5. Tidak ada NPE baru. |
| Artefak dipisah JVM/Android | `com.squareup.okhttp3:okhttp:5.5.1` tetap satu koordinat untuk JVM/Android. |
| MockWebServer koordinat baru | `mockwebserver3` (+`-junit4`/`-junit5`); koordinat lama masih dipublikasikan dan dipakai test. |
| Builder-less `Request()` | Tidak dipakai; API builder tetap ada. |

Keputusan: **tidak** menghapus `?.` pada `response.body`. Menghapusnya akan membuat
library tidak bisa dipakai bersama OkHttp 4 (konsumen transitive dependency) tanpa
keuntungan fungsional. Ini didokumentasikan sebagai konsekuensi sadar.

---

## 5. Temuan tambahan saat verifikasi

Ketika menjalankan test dengan toolchain Kotlin 2.5, ditemukan bahwa trik
`object : TypeToken<T>() {}.type` **tetap benar** (menghasilkan tipe konkret) — ini
diverifikasi dengan probe terpisah sebelum menyimpulkan, karena implementasi stub yang
salah sempat membuatnya tampak ter-erase menjadi `Object`. Tidak ada perubahan kode
produk yang diperlukan; temuan ini dicatat agar tidak "memperbaiki" hal yang bukan bug.

---

## 6. Verifikasi yang benar-benar dijalankan

Lingkungan: kotlinc 2.5.0, JDK 25 (target `-jvm-target 17`), tanpa Maven Central.

```
wnr-annotations : kompilasi OK
wnr-core (115 kelas) : kompilasi OK
wnr-tools (24 kelas) : kompilasi OK
test core + tools : kompilasi OK
```

Hasil eksekusi test (14 kelas):

| Kelas | Hasil |
|---|---|
| WnrResponseTest | 5/5 |
| RetryManagerTest | 6/6 |
| RequestTrackingTest | 7/7 |
| WnrRequestTest | 6/6 |
| V2FeaturesTest | 12/12 |
| V21FeaturesTest | 11/11 |
| BugfixTest | 15/15 |
| ConcurrencyFixTest | 10/10 |
| JsonMapperTest | 9/9 |
| **Audit3Test (baru)** | **15/15** |
| ModelGeneratorToolsTest | 11/11 |
| JsonSchemaExporterTest | 3/3 |
| GeneratorTest | 5/5 |
| CliTest | 3/3 |
| **Total** | **118/118 lulus, 0 gagal** |

Test dijalankan dengan **stub** untuk OkHttp/Okio/Gson (lingkungan ini tidak dapat
mengunduh artefak dari Maven Central). Stub tersebut dibuat semi-fungsional — parser JSON
sungguhan, binding refleksi, `ResponseBody` berbasis byte — sehingga test benar-benar
menjalankan logika produk, bukan sekadar kompilasi. Detail batasannya ada di §7.

---

## 7. Yang TIDAK dapat diverifikasi di lingkungan ini (jujur)

1. **`./gradlew build` dengan dependensi asli belum dijalankan** — Maven Central,
   Gradle Plugin Portal, dan layanan unduh Gradle tidak dapat dijangkau (koneksi `000`).
   Karena itu perilaku runtime *persis* OkHttp 5.5.1/Gson 2.15.0 belum diuji langsung.
2. **JDK 27 belum dieksekusi.** Sandbox hanya menyediakan JDK 25. Kompatibilitas JDK 27
   berdasar pada dokumen resmi (Gradle 9.8.0+ mendukung JVM 27). Mohon jalankan
   `./gradlew build` di mesin Anda (JDK 27) untuk konfirmasi akhir.
3. **`WnrClientTest` (MockWebServer asli) belum pernah dieksekusi** — butuh artefak
   `mockwebserver` dari Maven Central. Test ini ada di repo dan akan berjalan pada
   `./gradlew build`.
4. **Stub ≠ library asli.** Jika ada perbedaan semantik halus antara stub dan OkHttp/Gson
   asli, test di sini tidak akan menangkapnya.

Perintah konfirmasi di mesin Anda:

```bash
git fetch origin && git checkout arena/7a2b952c-wnr-core
./gradlew clean build --no-daemon
```

---

## 8. Kompatibilitas

- **API:** tidak ada yang dihapus/diubah. Fungsi baru bersifat aditif dengan nilai default
  yang mempertahankan perilaku lama (`size()`, `getAll()`, `RequestFingerprint.from`).
- **Perubahan perilaku yang disengaja** (dokumentasi wajib dibaca konsumen):
  1. `isValidJson` kini **menolak** JSON non-standar yang dulu lolos (D-03).
  2. Anti-duplikat **tidak lagi** memblokir request berbody streaming (D-01).
  3. Log tidak lagi menampilkan token/password pada query & body (D-05).
- **Modul:** `wnr-annotations`, `wnr-core`, `wnr-tools`, `sample-app` tetap sama; bisa
  dipakai dari Android Studio, IntelliJ IDEA, dan proyek Kotlin backend.
