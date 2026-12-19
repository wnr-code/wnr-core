# 🤖 CI — GitHub Actions untuk wnr-core

Dokumen ini menjelaskan CI proyek: apa yang dijalankan, hasil nyatanya, dan cara memakainya.

> **Kenapa penting:** sebelumnya `./gradlew build` **belum pernah** dijalankan (sandbox agen
> tidak punya JDK 27 dan tidak bisa mengunduh dari Maven Central). CI ini menutup celah itu —
> dan langsung menemukan **3 defect yang tidak mungkin terlihat dengan stub** (F-28, F-29, F-30).

---

## 1. Workflow yang tersedia

| File | Pemicu | Isi |
|---|---|---|
| [`.github/workflows/ci.yml`](../.github/workflows/ci.yml) | push ke `main` / `arena/**`, PR ke `main`, manual | `./gradlew build` pada JDK **17, 21, 25, 27** + hitung hasil test + unggah laporan + job demo `sample-app` |
| [`.github/workflows/release.yml`](../.github/workflows/release.yml) | tag `v*` (mis. `v2.3.1`) | build ulang dari tag, lampirkan jar (`wnr-annotations`, `wnr-core`, `wnr-tools`) ke GitHub Release |
| [`.github/workflows/live-api.yml`](../.github/workflows/live-api.yml) | manual, push bersyarat, mingguan | integration test ke API **sungguhan** + demo — lihat [`LIVE-API.md`](LIVE-API.md) |

### Kenapa `max-parallel: 1`

Run pertama menjalankan 4 job serentak; tiga lulus, **JDK 27 gagal** karena Maven Central
membalas **HTTP 429 Too Many Requests** saat keempat job mengunduh Kotlin Gradle Plugin
bersamaan. Matriks kini berjalan bergantian sehingga unduhan bersifat inkremental.

---

## 2. Hasil nyata (bukan klaim)

Run pada commit `340a151`:

| Job | Hasil |
|---|---|
| Build & test — JDK 17 | ✅ sukses |
| Build & test — JDK 21 | ✅ sukses |
| Build & test — JDK 25 | ✅ sukses |
| Build & test — JDK 27 | ✅ sukses |
| Demo `sample-app` (end-to-end, tanpa jaringan) | ✅ sukses |

Angka diambil dari XML JUnit di runner:

```
TEST TOTAL: 151 test, 151 lulus, 0 gagal, 0 dilewati (17 kelas hasil)
```

151 = 143 test yang dijalankan di sandbox **+ 8 test `WnrClientTest`** berbasis
**MockWebServer asli** (sebelumnya tidak pernah dieksekusi sama sekali).

---

## 3. Cara memakai

### Otomatis

```bash
git push origin main          # CI jalan untuk main
git push origin arena/xxx     # CI juga jalan untuk branch kerja agen
```

### Manual

```bash
gh workflow run ci.yml --ref <branch>      # butuh izin Actions
gh run list --limit 5
gh run watch <run-id>
```

### Menjalankan hal yang sama di lokal

```bash
./gradlew clean build                      # semua modul + seluruh test
./gradlew :sample-app:run                  # demo tanpa jaringan
./gradlew build -Pwnr.jvmTarget=21         # bytecode target lain (11/17/21/25)
```

---

## 4. Kalau CI merah, baca apa?

Setiap kegagalan build otomatis mengirim **commit comment** berisi 60 baris log paling
relevan (`e:`, `FAILED`, `What went wrong`, `Caused by`). Contoh yang pernah muncul:

```
e: WnrClient.kt:154:40 'fun encodedPath(): String' is deprecated. moved to val.
```

Artinya API OkHttp berubah pada versi baru — bukan kesalahan Gradle. Perbaiki source,
push lagi; komentar berikutnya menunjukkan progres.

Ringkasan sukses (jumlah test) juga dikirim sebagai commit comment pada job JDK 17.

---

## 5. Rilis dari tag

```bash
git tag v2.3.1 && git push origin v2.3.1
```

`release.yml` akan build ulang dari tag, menjalankan seluruh test, lalu membuat GitHub
Release berisi jar tiap modul. JitPack mem-build tag yang sama, sehingga
`implementation("com.github.wnr-code:wnr-core:2.3.1")` bisa dipakai.

> Catatan: `build` **tidak** menerbitkan ke Maven Central (butuh signing + Sonatype —
> lihat [`FEATURES.md`](../FEATURES.md) bagian ❌). Untuk sekarang tersedia JitPack dan
> `./gradlew publishToMavenLocal`.

---

## 6. Yang tetap belum diverifikasi CI

1. ~~Request ke API sungguhan~~ — ✅ ditutup oleh `live-api.yml` (8 test + demo). Yang belum:
   alur autentikasi (token/OAuth/401).
2. Android device/emulator (ART + desugaring).
3. Wire-format multipart lawan server nyata; jalur sukses `@Streaming` untuk file besar.

Dokumentasi audit lengkap: [`AUDIT-FUNGSIONAL.md`](AUDIT-FUNGSIONAL.md).
