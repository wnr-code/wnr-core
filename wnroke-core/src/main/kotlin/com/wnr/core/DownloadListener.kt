/**
 * Nama File    : DownloadListener.kt
 * Versi        : v2.0.0-DownloadEventPlus
 * Dibuat Pada  : 08 April 2025
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 * Dibantu oleh : Intelligent AI Development Supreme AI-X
 *
 * Deskripsi    :
 * Interface callback untuk menerima status lengkap saat download file.
 * Mendukung integrasi dengan ViewModel, Compose, dan logging detail.
 *
 * Digunakan oleh:
 * - WnrClient.download()
 * - DownloadHelper.downloadFile()
 * - Future: DownloadManager, Flow observer
 *
 * 🔁 Fungsi-fungsi utama:
 * ✅ onProgress(percent) — update progress secara berkala
 * ✅ onStart(url) — saat mulai terhubung ke server
 * ✅ onSuccess(file) — saat file berhasil disimpan
 * ❌ onError(error) — jika gagal saat proses download
 * ⏱️ onFinished() — selalu dipanggil saat selesai (sukses/gagal)
 *
 * Dukungan     : https://trakteer.id/anichinapk/tip?open=true
 * Situs Utama  : https://wnr.app
 */

 package com.wnr.core

 import java.io.File
 
 /**
  * Listener untuk memantau lifecycle proses download file.
  */
 interface DownloadListener {
 
     /**
      * Dipanggil ketika download dimulai dan koneksi berhasil dibuat.
      *
      * @param url URL file yang akan diunduh
      */
     fun onStart(url: String) {}
 
     /**
      * Dipanggil secara berkala selama proses download berjalan.
      *
      * @param percent nilai persentase (0 - 100)
      */
     fun onProgress(percent: Int)
 
     /**
      * Dipanggil jika file berhasil diunduh dan disimpan.
      *
      * @param file file hasil download
      */
     fun onSuccess(file: File)
 
     /**
      * Dipanggil jika terjadi error selama proses download.
      *
      * @param error pesan error user-friendly
      */
     fun onError(error: String)
 
     /**
      * Dipanggil di akhir proses download, sukses atau gagal.
      * Bisa dipakai untuk reset UI atau stop shimmer.
      */
     fun onFinished() {}
 }
 