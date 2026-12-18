/**
 * Nama File    : DownloadHelper.kt
 * Versi        : v2.1.1-AuditFix
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * Utilitas global untuk mengunduh file ke storage lokal dengan progress.
 *
 * Catatan audit (2026-12):
 * - `DownloadListener` duplikat dihapus (sekarang hanya satu, di DownloadListener.kt).
 * - `onStart`/`onFinished` sekarang benar-benar dipanggil.
 * - Content-Length tidak diketahui (-1) tidak lagi menghasilkan persen negatif.
 * - File parsial dihapus saat gagal, dan body response selalu ditutup.
 */

package com.wnr.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException

object DownloadHelper {

    private val clientLock = Any()

    @Volatile
    private var cachedClient: OkHttpClient? = null

    @Volatile
    private var cachedKey: Pair<Long, Long>? = null

    /**
     * Client dibangun ulang bila `connectTimeoutSeconds`/`downloadTimeoutSeconds` berubah.
     *
     * Audit 2.3.0 (D-06): dulu memakai `by lazy` sehingga nilai config yang diubah
     * setelah pemanggilan pertama **diabaikan selamanya** (timeout lama tetap dipakai).
     */
    private fun client(): OkHttpClient {
        val key = WnrCoreConfig.connectTimeoutSeconds to WnrCoreConfig.downloadTimeoutSeconds
        cachedClient?.let { if (cachedKey == key) return it }
        synchronized(clientLock) {
            val current = cachedClient
            if (current != null && cachedKey == key) return current
            val built = OkHttpClient.Builder()
                .connectTimeout(WnrCoreConfig.connectTimeoutSeconds, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(WnrCoreConfig.downloadTimeoutSeconds, java.util.concurrent.TimeUnit.SECONDS)
                .build()
            cachedClient = built
            cachedKey = key
            return built
        }
    }

    /** Paksa pembuatan ulang client pada unduhan berikutnya. */
    fun invalidateClient() {
        synchronized(clientLock) {
            cachedClient = null
            cachedKey = null
        }
    }

    /**
     * Unduh file secara sinkron (blocking). Aman dipanggil dari `Dispatchers.IO`.
     *
     * @return true jika berhasil disimpan
     */
    suspend fun downloadToFile(
        url: String,
        outputFile: File,
        listener: DownloadListener? = null
    ): Boolean = withContext(Dispatchers.IO) {
        listener?.onStart(url)
        try {
            val request = Request.Builder().url(url).get().build()
            client().newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    listener?.onError("Server error: ${response.code}")
                    return@withContext false
                }
                val body = response.body ?: run {
                    listener?.onError("Body response kosong.")
                    return@withContext false
                }

                outputFile.parentFile?.mkdirs()
                val total = body.contentLength()
                var downloaded = 0L

                body.byteStream().use { input ->
                    outputFile.outputStream().use { output ->
                        val buffer = ByteArray(BUFFER_SIZE)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            listener?.onProgress(percentOf(downloaded, total))
                        }
                    }
                }
                listener?.onSuccess(outputFile)
                true
            }
        } catch (e: Exception) {
            runCatching { if (outputFile.exists()) outputFile.delete() }
            listener?.onError(e.message ?: "Gagal mengunduh file.")
            false
        } finally {
            listener?.onFinished()
        }
    }

    /** Versi async (non-blocking) berbasis callback. Mengembalikan [Call] agar bisa dibatalkan. */
    fun downloadFile(
        url: String,
        outputFile: File,
        listener: DownloadListener
    ): Call {
        val request = Request.Builder().url(url).get().build()
        val call = client().newCall(request)
        listener.onStart(url)

        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runCatching { if (outputFile.exists()) outputFile.delete() }
                listener.onError(e.message ?: "Gagal mengunduh file.")
                listener.onFinished()
            }

            override fun onResponse(call: Call, response: Response) {
                response.use {
                    if (!response.isSuccessful) {
                        listener.onError("Server error: ${response.code}")
                        listener.onFinished()
                        return
                    }
                    val body = response.body
                    if (body == null) {
                        listener.onError("Body response kosong.")
                        listener.onFinished()
                        return
                    }

                    try {
                        outputFile.parentFile?.mkdirs()
                        val total = body.contentLength()
                        var downloaded = 0L

                        body.byteStream().use { input ->
                            outputFile.outputStream().use { output ->
                                val buffer = ByteArray(BUFFER_SIZE)
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    output.write(buffer, 0, read)
                                    downloaded += read
                                    listener.onProgress(percentOf(downloaded, total))
                                }
                            }
                        }
                        listener.onSuccess(outputFile)
                    } catch (e: Exception) {
                        runCatching { if (outputFile.exists()) outputFile.delete() }
                        listener.onError("Gagal menyimpan file: ${e.message}")
                    } finally {
                        listener.onFinished()
                    }
                }
            }
        })

        return call
    }

    /** Hitung persen dengan aman (-1 = ukuran tidak diketahui). */
    internal fun percentOf(downloaded: Long, total: Long): Int {
        if (total <= 0L) return -1
        return ((downloaded.toDouble() / total) * 100).toInt().coerceIn(0, 100)
    }

    private const val BUFFER_SIZE = 8 * 1024
}
