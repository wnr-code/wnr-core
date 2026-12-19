# 🤝 Berkontribusi ke WNR Core

Terima kasih sudah mau membantu. Dokumen ini singkat dan praktis.

## Lingkungan

| Kebutuhan | Versi |
|---|---|
| JDK | 17 (CI juga menguji 21, 25, 27) |
| Gradle | lewat wrapper (`./gradlew`, 9.9.4) — tidak perlu memasang Gradle |
| Kotlin | 2.5.0 (plugin, ditangani Gradle) |

Tidak perlu internet khusus: `./gradlew build` mengunduh dependensi dari Maven Central.

## Alur kerja

```bash
git clone https://github.com/wnr-code/wnr-core.git
cd wnr-core
./gradlew build            # kompilasi semua modul + seluruh test
./gradlew :sample-app:run  # demo tanpa jaringan
```

1. Buat branch dari `main`.
2. Tulis kode **dan** test. PR tanpa test untuk perbaikan bug akan diminta menambah test.
3. Pastikan `./gradlew build` hijau (CI menjalankan hal yang sama di JDK 17/21/25/27).
4. Buka PR dengan deskripsi: masalah → perbaikan → bukti (nama test / keluaran).

## Aturan yang dipakai proyek ini

- **Tidak ada klaim tanpa bukti.** Perbaikan bug wajib punya test yang gagal sebelum dan lulus sesudah.
- **Backward-compatible.** Jangan hapus/ubah signature publik; tambah fungsi baru bila perlu.
  Kalau memang harus breaking, tulis di `CHANGELOG.md` dan naikkan versi minor/major.
- **Bahasa dokumentasi: Indonesia**, istilah teknis boleh Inggris.
- **Tanpa stub di kode produksi.** Stub hanya boleh ada di test.
- Satu PR = satu tujuan. Perbaikan format terpisah dari perbaikan perilaku.

## Menambah test

- Unit test ada di `wnr-core/src/test/kotlin` dan `wnr-tools/src/test/kotlin`.
- Gunakan JUnit 4 + `kotlin.test`. Untuk test `suspend`, tulis
  `fun x(): Unit = runBlocking { … }` — JUnit 4 menolak method non-`void`.
- Integration test ke API sungguhan: lihat [`docs/LIVE-API.md`](docs/LIVE-API.md)
  (otomatis *skip* bila env `WNR_LIVE_API` kosong).

## Rilis

Proses rilis (bump versi → tag → artefak terbit) ada di
[`docs/PUBLIKASI.md`](docs/PUBLIKASI.md). Hanya maintainer yang membuat tag.

## Lisensi kontribusi

Dengan mengirim PR, Anda setuju kontribusi dilisensikan under [MIT](LICENSE).
