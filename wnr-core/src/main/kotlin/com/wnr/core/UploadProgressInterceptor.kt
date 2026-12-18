/**
 * Nama File    : UploadProgressInterceptor.kt
 * Versi        : v2.1.1-AuditFix
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * RequestBody kustom dengan pelacakan progress upload real-time.
 *
 * Catatan audit (2026-12):
 * - Implementasi lama menulis langsung ke buffer internal sink tanpa `emit()`,
 *   sehingga byte tidak benar-benar terkirim dan progres tidak akurat.
 *   Sekarang memakai pola resmi OkHttp: baca Source → `sink.write(buffer, read)` → `flush()`.
 * - Callback hanya dipanggil saat persentase berubah (tidak spam ribuan kali).
 * - `onCompleted` tidak lagi dipanggil jika `writeTo` gagal.
 */

package com.wnr.core

import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody
import okio.BufferedSink
import okio.Buffer
import okio.source
import java.io.File

/** Listener progress upload. */
interface ProgressListener {
    fun onProgressChanged(percentage: Int)
    fun onCompleted(durationMs: Long = -1)
    fun onError(exception: Exception)
}

/**
 * RequestBody upload file dengan progress.
 *
 * @param file file yang akan diupload
 * @param contentType tipe MIME (contoh: "image/png")
 * @param listener listener notifikasi progress
 */
class ProgressRequestBody(
    private val file: File,
    private val contentType: String,
    private val listener: ProgressListener
) : RequestBody() {

    override fun contentType(): MediaType? = contentType.toMediaTypeOrNull()

    override fun contentLength(): Long = file.length()

    override fun writeTo(sink: BufferedSink) {
        val startTime = System.currentTimeMillis()
        val totalBytes = contentLength()
        var uploadedBytes = 0L
        var lastPercent = -1
        val buffer = Buffer()

        try {
            file.source().use { source ->
                while (true) {
                    val read = source.read(buffer, BUFFER_SIZE.toLong())
                    if (read == -1L) break

                    // Audit 2.3.0 (D-07): `flush()` per potongan (8 KB) memaksa syscall
                    // untuk setiap 8 KB dan memperlambat upload. Cukup tulis ke sink;
                    // flush sekali di akhir (OkHttp yang mengatur buffering).
                    sink.write(buffer, read)

                    uploadedBytes += read
                    val percent = if (totalBytes > 0L) {
                        (uploadedBytes * 100 / totalBytes).toInt().coerceIn(0, 100)
                    } else {
                        -1
                    }
                    if (percent != lastPercent) {
                        lastPercent = percent
                        listener.onProgressChanged(percent)
                        if (WnrCoreConfig.debugMode) {
                            println("⬆️ Upload progress: $percent% ($uploadedBytes/$totalBytes bytes)")
                        }
                    }
                }
            }

            sink.flush()

            val duration = System.currentTimeMillis() - startTime
            listener.onCompleted(duration)
            if (WnrCoreConfig.debugMode) {
                println("✅ Upload selesai: ${file.name} ($totalBytes bytes) dalam ${duration}ms")
            }
        } catch (e: Exception) {
            listener.onError(e)
            throw e
        }
    }

    private companion object {
        const val BUFFER_SIZE = 8 * 1024
    }
}
