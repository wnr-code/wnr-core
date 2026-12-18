/**
 * Nama File    : StreamedResponse.kt
 * Versi        : v1.0.0 (baru di wnr-core 2.1.0)
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * Hasil request "streaming": body TIDAK dibaca seluruhnya ke memori, tetapi
 * diserahkan sebagai [inputStream]. Dipakai untuk file besar, CSV, NDJSON,
 * atau respons yang tidak boleh ditahan di RAM.
 *
 * **Penting:** anda wajib memanggil [close] (atau memakai `use { }`) supaya
 * koneksi dikembalikan ke pool OkHttp.
 *
 * Contoh:
 * ```kotlin
 * val res = client.executeStreaming(
 *     Request.Builder().url("https://example.com/besar.ndjson").get().build()
 * )
 * when (res) {
 *     is WnrResponse.Success -> res.data.use { stream ->
 *         stream.inputStream.bufferedReader().forEachLine { line -> proses(line) }
 *     }
 *     is WnrResponse.Error -> println("Gagal ${res.code}: ${res.message}")
 *     WnrResponse.Loading -> Unit
 * }
 * ```
 */

package com.wnr.core

import okhttp3.Response
import java.io.InputStream

/** Body respons streaming + metadata. */
class StreamedResponse internal constructor(
    private val response: Response,
    val code: Int
) : AutoCloseable {

    /** Stream body mentah. Baca sampai habis, lalu tutup. */
    val inputStream: InputStream
        get() = response.body?.byteStream() ?: InputStream.nullInputStream()

    /** Media type dari server (mis. `application/x-ndjson`). */
    val contentType: String?
        get() = response.body?.contentType()?.toString()

    /** Panjang body bila server mengirim `Content-Length`, selain itu -1. */
    val contentLength: Long
        get() = response.body?.contentLength() ?: -1L

    /** Header respons (mis. `ETag`, `Content-Disposition`). */
    fun header(name: String): String? = response.headers.get(name)

    /** Baca seluruh body sebagai teks (hati-hati untuk body besar). */
    fun readText(): String = response.body?.string() ?: ""

    override fun close() {
        response.close()
    }
}
