/**
 * Nama File    : WnrClient.kt
 * Versi        : v1.1.0-AuditFix
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 *
 * Deskripsi    :
 * Client HTTP ringan berbasis OkHttp: GET/POST/PUT/PATCH/DELETE, upload & download
 * dengan progress, logging, retry, circuit breaker, dan anti-duplicate request.
 *
 * Catatan audit (2026-12):
 * - Memakai `WnrCoreConfig.uploadTimeoutSeconds/downloadTimeoutSeconds` yang dulu
 *   tidak ada (error kompilasi), plus timeout koneksi.
 * - Response/body selalu ditutup (`use {}`) → tidak ada kebocoran koneksi.
 * - Retry tidak lagi bertabrakan dengan anti-duplicate interceptor.
 * - URL dinormalisasi (`base/` + `/path` tidak lagi menjadi `//`).
 * - Ditambah `execute(Request)` agar proxy anotasi memakai client yang sama.
 */

package com.wnr.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class WnrClient internal constructor(
    baseUrl: String,
    private val enableLogging: Boolean,
    extraInterceptors: List<Interceptor> = emptyList()
) {

    /** Base URL tanpa garis miring di akhir. */
    private val baseUrl: String = baseUrl.trimEnd('/')

    /** Penanda request yang sedang di-retry, agar tidak diblokir anti-duplicate. */
    internal class RetryMarker

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(WnrCoreConfig.connectTimeoutSeconds, TimeUnit.SECONDS)
        .readTimeout(WnrCoreConfig.downloadTimeoutSeconds, TimeUnit.SECONDS)
        .writeTimeout(WnrCoreConfig.uploadTimeoutSeconds, TimeUnit.SECONDS)
        .addInterceptor(TokenAuthInterceptor())
        .apply {
            if (WnrCoreConfig.rejectDuplicateRequest) {
                addInterceptor(AntiDuplicateInterceptor(WnrCoreConfig.usePersistentFingerprint))
            }
            extraInterceptors.forEach { addInterceptor(it) }
            WnrCoreConfig.globalInterceptors.forEach { addInterceptor(it) }
        }
        .build()

    private val retryManager = RetryManager()

    // ============================== PUBLIC API ==============================

    /** GET */
    suspend fun get(endpoint: String, query: Map<String, String> = emptyMap()): WnrResponse<String> {
        val builder = Request.Builder().url(urlFor(endpoint, query)).get()
        injectDefaultHeaders(builder)
        return executeWithPolicy(builder.build())
    }

    /** POST dengan body JSON */
    suspend fun post(endpoint: String, jsonBody: String): WnrResponse<String> =
        send("POST", endpoint, jsonBody)

    /** PUT dengan body JSON */
    suspend fun put(endpoint: String, jsonBody: String): WnrResponse<String> =
        send("PUT", endpoint, jsonBody)

    /** PATCH dengan body JSON */
    suspend fun patch(endpoint: String, jsonBody: String): WnrResponse<String> =
        send("PATCH", endpoint, jsonBody)

    /** DELETE (body opsional) */
    suspend fun delete(endpoint: String, jsonBody: String? = null): WnrResponse<String> {
        val body = jsonBody?.toRequestBody(JSON)
        val builder = Request.Builder().url(urlFor(endpoint)).apply {
            if (body != null) delete(body) else delete()
        }
        injectDefaultHeaders(builder)
        return executeWithPolicy(builder.build())
    }

    /**
     * Eksekusi request yang sudah dibangun (dipakai oleh WnrClientBuilder / proxy anotasi).
     * Retry + CircuitBreaker diterapkan di sini.
     */
    suspend fun execute(
        request: Request,
        retryManagerOverride: RetryManager? = null
    ): WnrResponse<String> {
        // Sisipkan global header tanpa menimpa header yang sudah di-set pemanggil.
        val builder = request.newBuilder()
        WnrCoreConfig.defaultHeaders.forEach { (key, value) ->
            if (request.header(key) == null) builder.header(key, value)
        }
        return executeWithPolicy(builder.build(), retryManagerOverride)
    }

    /**
     * Upload file dengan progress.
     */
    suspend fun uploadFile(
        endpoint: String,
        file: File,
        mimeType: String,
        listener: ProgressListener
    ): WnrResponse<String> {
        val requestBody = ProgressRequestBody(file, mimeType, listener)
        val builder = Request.Builder().url(urlFor(endpoint)).post(requestBody)
        injectDefaultHeaders(builder)
        return executeWithPolicy(builder.build())
    }

    /**
     * Download file dengan progress ke [outputFile].
     * @return [Call] agar bisa dibatalkan (`call.cancel()`).
     */
    fun download(url: String, outputFile: File, listener: DownloadListener): Call {
        val fullUrl = urlFor(url)
        val builder = Request.Builder().url(fullUrl).get()
        injectDefaultHeaders(builder)

        val call = httpClient.newCall(builder.build())
        listener.onStart(fullUrl)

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
                                val buffer = ByteArray(8 * 1024)
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    output.write(buffer, 0, read)
                                    downloaded += read
                                    listener.onProgress(DownloadHelper.percentOf(downloaded, total))
                                }
                            }
                        }
                        if (enableLogging) {
                            Logger.log("📥 Download selesai: ${outputFile.absolutePath} ($downloaded bytes)")
                        }
                        listener.onSuccess(outputFile)
                    } catch (e: Exception) {
                        runCatching { if (outputFile.exists()) outputFile.delete() }
                        listener.onError(e.message ?: "Gagal menyimpan file.")
                    } finally {
                        listener.onFinished()
                    }
                }
            }
        })

        return call
    }

    /** Matikan dispatcher & koneksi (panggil saat aplikasi/service berhenti). */
    fun shutdown() {
        httpClient.dispatcher.executorService.shutdown()
        httpClient.connectionPool.evictAll()
    }

    // ============================ INTERNAL HELPER ============================

    private suspend fun send(method: String, endpoint: String, jsonBody: String): WnrResponse<String> {
        val body = jsonBody.toRequestBody(JSON)
        val builder = Request.Builder().url(urlFor(endpoint)).method(method, body)
        injectDefaultHeaders(builder)
        return executeWithPolicy(builder.build())
    }

    /** Satu eksekusi HTTP tanpa retry. */
    private suspend fun executeRaw(request: Request): WnrResponse<String> = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            httpClient.newCall(request).execute().use { response ->
                val bodyString = response.body?.string() ?: ""
                if (enableLogging || WnrCoreConfig.enableLogging) {
                    Logger.logRequest(request)
                    Logger.logResponse(response, bodyString, start)
                }
                if (response.isSuccessful) {
                    WnrResponse.Success(bodyString)
                } else {
                    WnrResponse.Error(response.code, bodyString.ifBlank { response.message })
                }
            }
        } catch (e: IOException) {
            WnrResponse.Error(-1, e.message ?: "Koneksi gagal", e)
        } catch (e: Exception) {
            WnrResponse.Error(-1, e.message ?: "Terjadi kesalahan tidak diketahui", e)
        }
    }

    /** Retry + circuit breaker. */
    private suspend fun executeWithPolicy(
        request: Request,
        retryManagerOverride: RetryManager? = null
    ): WnrResponse<String> {
        val manager = retryManagerOverride ?: retryManager
        return CircuitBreaker.run {
            var attempt = 0
            manager.executeWithRetry {
                val attemptRequest = if (attempt++ == 0) {
                    request
                } else {
                    request.newBuilder().tag(RetryMarker::class.java, RetryMarker()).build()
                }
                executeRaw(attemptRequest)
            }
        }
    }

    /**
     * Gabungkan base URL + endpoint + query dengan aman.
     * Mendukung URL absolut (http/https) untuk download.
     */
    internal fun urlFor(endpoint: String, query: Map<String, String> = emptyMap()): String {
        val base = when {
            endpoint.startsWith("http://") || endpoint.startsWith("https://") -> endpoint
            endpoint.isEmpty() -> baseUrl
            else -> baseUrl + "/" + endpoint.trimStart('/')
        }
        if (query.isEmpty()) return base

        val encoded = query.entries.joinToString("&") { (k, v) ->
            "${encode(k)}=${encode(v)}"
        }
        val separator = if (base.contains('?')) "&" else "?"
        return base + separator + encoded
    }

    private fun encode(value: String): String =
        java.net.URLEncoder.encode(value, "UTF-8")

    /** Menyisipkan global header dari config */
    private fun injectDefaultHeaders(builder: Request.Builder) {
        WnrCoreConfig.defaultHeaders.forEach { (key, value) ->
            builder.header(key, value)
        }
    }

    // ========================== BUILDER DSL ===========================

    class Builder {
        private var baseUrl: String = ""
        private var enableLogging: Boolean = WnrCoreConfig.enableLogging
        private val interceptors = mutableListOf<Interceptor>()

        fun baseUrl(url: String) = apply { this.baseUrl = url }
        fun enableLogging(enable: Boolean) = apply { this.enableLogging = enable }
        fun addInterceptor(interceptor: Interceptor) = apply { interceptors.add(interceptor) }

        fun build(): WnrClient {
            require(baseUrl.isNotBlank()) { "Base URL tidak boleh kosong!" }
            require(baseUrl.startsWith("http://") || baseUrl.startsWith("https://")) {
                "Base URL harus diawali http:// atau https:// (ditemukan: $baseUrl)"
            }
            return WnrClient(baseUrl, enableLogging, interceptors.toList())
        }
    }

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaTypeOrNull()
    }
}
