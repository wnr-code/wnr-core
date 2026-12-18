# 🌐 Integration test ke API sungguhan

Dokumen ini mencatat pengujian wnr-core terhadap **API publik nyata**, bukan stub dan bukan
MockWebServer: [`https://v1.quran.cgs.my.id/api`](https://v1.quran.cgs.my.id/) (API Al-Qur'an,
publik, tanpa kunci).

> Kenapa perlu: seluruh test unit memakai stub/MockWebServer — bagus untuk logika, tetapi
> tidak membuktikan bahwa klien benar-benar bekerja melewati DNS, TLS, HTTP/2, kompresi,
> header, dan server yang berperilaku nyata.

---

## 1. Hasil nyata

Workflow [`live-api.yml`](../.github/workflows/live-api.yml), commit `fffa296`:

```
LIVE API: 8 test, 8 lulus, 0 gagal, 0 dilewati
```

| # | Test | Yang dibuktikan |
|---|---|---|
| 1 | `daftarSurah_114Surah` | GET + parsing JSON → model (`List< SurahRingkas >`), 114 surah, urut 1…114 |
| 2 | `surah1_memuatTujuhAyat` | relasi bersarang `data.ayahs[]`, 7 ayat, terjemahan Indonesia benar |
| 3 | `jsonQuery_membacaJSONtanpaModel` | `JsonQuery` pada JSON sungguhan (int/string/exists) + path rusak → `null` (F-03) |
| 4 | `anotasi_path_memanggilEndpointNyata` | proxy `@GET("surah/{nomor}/{edisi}")` + `@Path` |
| 5 | `surahTidakAda_menjadiErrorDenganKodeAsli` | 404 server → `WnrResponse.Error(404)`, **bukan exception** |
| 6 | `streaming_membacaBodyTanpaBufferPenuh` | `executeStreaming` membaca 1054 char body utuh |
| 7 | `metrik_mencatatRequestNyata` | `WnrMetrics` mencatat request nyata |
| 8 | `coalescing_tigaPemanggilBersamaan` | 3 pemanggil bersamaan → `coalescedJoins=2` (2 menumpang 1 request) |

Demo `sample-app` (task `liveDemo`) pada run yang sama:

```
📖 Demo wnr-core → https://v1.quran.cgs.my.id/api

── 1. GET /surah → parsing ke model Kotlin
   ✅ 114 surah dalam 445 ms
      1. Al-Faatiha — 7 ayat (Meccan)
      2. Al-Baqara — 286 ayat (Medinan)
      3. Aal-i-Imraan — 200 ayat (Medinan)

── 2. GET /ayah/1:1 → JsonQuery tanpa model
   edisi     : id.indonesian
   surah     : Al-Faatiha
   ayat      : 1
   terjemahan: Dengan menyebut nama Allah Yang Maha Pemurah lagi Maha Penyayang.…

── 3. Interface @GET("surah/{nomor}/{edisi}") → Al-Faatiha
   ✅ body 1584 char, terdeteksi 7 ayat

── 4. GET /surah/999 → harus Error (bukan exception)
   ✅ ditangani sebagai Error(404) — {"code":404,"status":"error",…}

── 5. executeStreaming GET /surah/112
   ✅ status=200 contentType=application/json panjang=1054 char

✅ Semua bagian berhasil — klien bekerja lawan API sungguhan.
```

---

## 2. Cara menjalankan

### Di CI (otomatis / manual)

```bash
# manual, base URL default
gh workflow run live-api.yml

# manual, base URL lain
gh workflow run live-api.yml -f base_url=https://api.contoh.com/v1

# jadwal: setiap Senin 03:17 UTC (deteksi kalau API mitra berubah)
```

Hasilnya dikirim sebagai **commit comment** berisi jumlah test, status step, log demo, dan
60 baris terakhir log test — supaya bisa dibaca tanpa membuka UI Actions.

### Di mesin sendiri

```bash
# 1) integration test (dilewati bila env tidak diset)
WNR_LIVE_API=https://v1.quran.cgs.my.id/api \
  ./gradlew :wnr-core:test --tests "com.wnr.core.LiveApiTest"

# 2) demo yang mencetak hasil ke layar
./gradlew :sample-app:liveDemo
# atau base URL lain:
./gradlew :sample-app:liveDemo --args="https://api.contoh.com"
```

`LiveApiTest` memakai `org.junit.Assume`, jadi **`./gradlew build` biasa tetap deterministik**:
tanpa `WNR_LIVE_API`, kedelapan test tercatat *skipped*, bukan gagal. Terbukti di CI utama —
`TEST TOTAL: 159 test, 151 lulus, 0 gagal, 8 dilewati (18 kelas hasil)`.

---

## 3. Bentuk API yang dipakai

| Endpoint | Isi |
|---|---|
| `GET /api/surah` | daftar 114 surah (`data[]`) |
| `GET /api/surah/{nomor}/{edisi}` | surah lengkap + `data.ayahs[]` |
| `GET /api/ayah/{surah}:{ayat}/{edisi}` | satu ayat (`data.text`, `data.edition`, `data.surah`) |
| `GET /api/edition?format=text&language=id` | daftar edisi per bahasa |

Model minimum yang dipakai test (Gson mengabaikan field lain):

```kotlin
data class DaftarSurah(val code: Int, val status: String, val data: List<SurahRingkas>)
data class SurahRingkas(val number: Int, val englishName: String?, val numberOfAyahs: Int?)

data class ResponsSurah(val code: Int, val status: String, val data: SurahLengkap)
data class SurahLengkap(val number: Int, val englishName: String?, val numberOfAyahs: Int, val ayahs: List<Ayat>)
data class Ayat(val number: Int, val numberInSurah: Int, val text: String)
```

---

## 4. Dua bug yang ditemukan run pertama (bukan bug library)

Run perdana: **7 dari 8 test lulus**, demo gagal. Penyebabnya kesalahan di kode uji saya
sendiri — dicatat supaya tidak terulang:

1. `mainClass.set("com.sample.app.QuranLiveDemo")` → **ClassNotFoundException**. `fun main`
   top-level di `QuranLiveDemo.kt` menghasilkan kelas `QuranLiveDemoKt`.
2. `assertEquals(1, JsonQuery.int(json, "data.surah.numberOfAyahs"))` → salah angka.
   `numberOfAyahs` Al-Faatiha = **7**; yang bernilai 1 adalah `data.surah.number`.

Setelah diperbaiki: 8/8 lulus. **Tidak ada bug library yang ditemukan** oleh API nyata —
artinya perilaku `WnrClient`, `WnrCallAdapter`, `JsonQuery`, `WnrMetrics`, dan
`RequestCoalescer` konsisten antara stub, MockWebServer, dan server sungguhan.

---

## 5. Batasan (jujur)

1. Yang diuji adalah **API JSON publik tanpa autentikasi**. Alur token/OAuth, refresh token,
   dan 401 belum diuji lawan server nyata.
2. **Multipart upload** belum diuji ke server nyata (butuh endpoint penerima file).
3. **Audio/gambar biner** dari API ini belum diuji lewat `Downloader` (URL aset tidak
   didokumentasikan sebagai endpoint stabil); streaming baru diuji pada body JSON.
4. Hasil bergantung pada ketersediaan pihak ketiga — kalau API mitra down, workflow merah
   meski kode kita benar. Karena itu workflow ini **terpisah** dari `ci.yml` (yang wajib hijau).
