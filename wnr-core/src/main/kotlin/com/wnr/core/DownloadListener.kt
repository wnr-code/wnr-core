/**
 * Nama File    : DownloadListener.kt
 * Versi        : v2.1.0-AuditFix
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * Callback lifecycle download. Satu-satunya deklarasi DownloadListener di library
 * (sebelumnya ada DUA deklarasi berbeda di DownloadHelper.kt & DownloadListener.kt
 * sehingga library tidak bisa dikompilasi).
 *
 * Catatan audit (2026-12):
 * - Semua callback punya implementasi default kecuali onProgress/onSuccess/onError,
 *   jadi pemakaian lama tetap jalan tanpa boilerplate.
 * - Semua callback dipanggil dari thread background OkHttp. Bungkus sendiri dengan
 *   `withContext(Dispatchers.Main)` bila perlu update UI.
 */

package com.wnr.core

import java.io.File

/** Listener untuk memantau lifecycle proses download file. */
interface DownloadListener {

    /** Dipanggil saat download dimulai (koneksi berhasil). */
    fun onStart(url: String) {}

    /**
     * Progress download dalam persen (0..100).
     * Bernilai -1 jika server tidak mengirim Content-Length (ukuran tidak diketahui).
     */
    fun onProgress(percent: Int)

    /** Dipanggil jika file berhasil diunduh dan disimpan. */
    fun onSuccess(file: File)

    /** Dipanggil jika terjadi error (pesan siap tampil ke user). */
    fun onError(error: String)

    /** Dipanggil di akhir proses, baik sukses maupun gagal. */
    fun onFinished() {}
}
