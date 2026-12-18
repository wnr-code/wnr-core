/**
 * Nama File    : Downloader.kt
 * Versi        : v1.0.0 (baru di wnr-core 2.0.0)
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * Downloader "serius" untuk file besar: mendukung **resume** (HTTP Range),
 * verifikasi **SHA-256**, cleanup file parsial, dan progress.
 *
 * Contoh:
 * ```
 * val result = Downloader.download(
 *     client = myOkHttpClient,
 *     url = "https://example.com/apk/app.apk",
 *     target = File(context.filesDir, "app.apk"),
 *     options = DownloadOptions(resume = true, expectedSha256 = "ab12...")
 * )
 * when (result) {
 *     is DownloadResult.Success -> println("OK ${result.file} (${result.bytes} byte, resumed=${result.resumed})")
 *     is DownloadResult.Failure -> println("Gagal: ${result.message}")
 * }
 * ```
 *
 * Catatan: server harus mendukung `Accept-Ranges`/`Range` agar resume efektif;
 * bila tidak, unduhan dimulai dari awal secara otomatis.
 */

package com.wnr.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Opsi unduhan. */
data class DownloadOptions(
    /** Lanjutkan dari file `.part` bila ada. */
    val resume: Boolean = true,
    /** Bila diisi, file diverifikasi SHA-256 sebelum dianggap sukses. */
    val expectedSha256: String? = null,
    /** Header tambahan (auth, dsb). */
    val headers: Map<String, String> = emptyMap(),
    /** Timpa file tujuan bila sudah ada. */
    val overwrite: Boolean = true,
    /** Buang file parsial saat gagal. */
    val deletePartialOnFailure: Boolean = true
)

/** Hasil unduhan. */
sealed class DownloadResult {
    data class Success(
        val file: File,
        val bytes: Long,
        val resumed: Boolean,
        val sha256: String?
    ) : DownloadResult()

    data class Failure(
        val message: String,
        val cause: Throwable? = null
    ) : DownloadResult()
}

object Downloader {

    /**
     * Unduh [url] ke [target].
     *
     * @param client OkHttpClient (boleh memakai interceptor auth/log milik Anda)
     * @param listener opsional, untuk progress (dipanggil di thread IO)
     */
    suspend fun download(
        client: OkHttpClient,
        url: String,
        target: File,
        options: DownloadOptions = DownloadOptions(),
        listener: DownloadListener? = null
    ): DownloadResult = withContext(Dispatchers.IO) {
        val partFile = File(target.parentFile, target.name + ".part")
        target.parentFile?.mkdirs()

        if (target.exists() && !options.overwrite) {
            // BUG 2.1.1: dulu mengembalikan expectedSha256 seolah sudah diverifikasi.
            // Sekarang hash benar-benar dihitung (murah untuk file lokal).
            return@withContext DownloadResult.Success(
                file = target,
                bytes = target.length(),
                resumed = false,
                sha256 = options.expectedSha256?.let { expected ->
                    val actual = sha256(target)
                    if (!actual.equals(expected, ignoreCase = true)) {
                        listener?.onError("Checksum tidak cocok (diharapkan $expected, didapat $actual)")
                        return@withContext DownloadResult.Failure(
                            "Checksum tidak cocok (diharapkan $expected, didapat $actual)"
                        )
                    }
                    actual
                }
            )
        }

        listener?.onStart(url)

        var resumed = false
        var existingBytes = 0L

        try {
            if (options.resume && partFile.exists()) existingBytes = partFile.length()

            val requestBuilder = Request.Builder().url(url).get()
            options.headers.forEach { (k, v) -> requestBuilder.header(k, v) }
            if (existingBytes > 0) requestBuilder.header("Range", "bytes=$existingBytes-")

            client.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    listener?.onError("Server error: ${response.code}")
                    return@withContext DownloadResult.Failure("Server error: ${response.code}")
                }

                val body = response.body ?: return@withContext DownloadResult.Failure("Body response kosong.")

                // Server mengabaikan Range → mulai dari nol.
                if (existingBytes > 0 && response.code != 206) {
                    existingBytes = 0L
                    runCatching { partFile.writeText("") }
                }
                resumed = existingBytes > 0

                val total = if (body.contentLength() > 0) body.contentLength() + existingBytes else -1L
                var downloaded = existingBytes

                body.byteStream().use { input ->
                    java.io.FileOutputStream(partFile, true).use { output ->
                        val buffer = ByteArray(BUFFER_SIZE)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            listener?.onProgress(DownloadHelper.percentOf(downloaded, total))
                        }
                    }
                }

                val checksum = sha256(partFile)
                if (options.expectedSha256 != null &&
                    !checksum.equals(options.expectedSha256, ignoreCase = true)
                ) {
                    if (options.deletePartialOnFailure) partFile.delete()
                    val message = "Checksum tidak cocok (diharapkan ${options.expectedSha256}, didapat $checksum)"
                    listener?.onError(message)
                    return@withContext DownloadResult.Failure(message)
                }

                if (target.exists() && !target.delete()) {
                    return@withContext DownloadResult.Failure("Tidak bisa menimpa file: ${target.absolutePath}")
                }
                if (!partFile.renameTo(target)) {
                    partFile.copyTo(target, overwrite = true)
                    partFile.delete()
                }

                listener?.onSuccess(target)
                DownloadResult.Success(target, downloaded, resumed, checksum)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            // Audit 2.3.1 (F-08): pembatalan tidak boleh dianggap kegagalan jaringan.
            throw e
        } catch (e: IOException) {
            if (options.deletePartialOnFailure) runCatching { partFile.delete() }
            listener?.onError(e.message ?: "Gagal mengunduh file.")
            DownloadResult.Failure(e.message ?: "Gagal mengunduh file.", e)
        } catch (e: Exception) {
            if (options.deletePartialOnFailure) runCatching { partFile.delete() }
            listener?.onError(e.message ?: "Gagal menyimpan file.")
            DownloadResult.Failure(e.message ?: "Gagal menyimpan file.", e)
        } finally {
            listener?.onFinished()
        }
    }

    /** SHA-256 dari isi file (hex lowercase). */
    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** SHA-256 dari byte array. */
    fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private const val BUFFER_SIZE = 16 * 1024
}
