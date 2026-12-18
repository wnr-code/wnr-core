/**
 * Nama File    : WnrClient.kt
 * Versi        : v2.0.0 (wnr-core 2.0.0)
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * Client HTTP berbasis OkHttp: GET/POST/PUT/PATCH/DELETE, upload & download,
 * logging, retry, circuit breaker, anti-duplicate, mock engine, metrik, dan
 * penggabungan request identik.
 *
 * Baru di 2.0.0:
 * - HTTP cache (OkHttp Cache) opsional lewat `Builder.cache(dir, maxBytes)`
 * - `callTimeout`, `User-Agent` default
 * - `getCoalesced()` → request identik bersamaan dibagi satu panggilan
 * - metrik otomatis (`WnrMetrics`) + dukungan `MockEngine`
 * - `close()` untuk menutup dispatcher & koneksi
 */

package com.wnr.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cache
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
    extraInterceptors: List<Interceptor> = emptyList(),
    cacheDir: File? = null,
    cacheSizeBytes: Long = DEFAULT_CACHE_SIZE
) {

    /** Base URL tanpa garis miring di akhir. */
    private val baseUrl: String = baseUrl.trimEnd('/')

    /** Penanda request yang sedang di-retry, agar tidak diblokir anti-duplicate. */
    internal class RetryMarker

    private val coalescer = RequestCoalescer()

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(WnrCoreConfig.connectTimeoutSeconds, TimeUnit.SECONDS)
        .readTimeout(WnrCoreConfig.downloadTimeoutSeconds, TimeUnit.SECONDS)
        .writeTimeout(WnrCoreConfig.uploadTimeoutSeconds, TimeUnit.SECONDS)
        .apply {
            if (WnrCoreConfig.callTimeoutSeconds > 0) {
                callTimeout(WnrCoreConfig.callTimeoutSeconds, TimeUnit.SECONDS)
            }
            if (cacheDir != null) {
                cache(Cache(cacheDir, cacheSizeBytes))
            }
        }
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

    /** GET. */
    suspend fun get(endpoint: String, query: Map<String, String> = emptyMap()): WnrResponse<String> {
        val builder = Request.Builder().url(urlFor(endpoint, query)).get()
        injectDefaultHeaders(builder)
        return executeWithPolicy(builder.build())
    }

    /**
     * GET dengan penggabungan request identik yang berjalan bersamaan.
     * 10 pemanggil bersamaan → 1 request jaringan.
     */
    suspend fun getCoalesced(
        endpoint: String,
        query: Map<String, String> = emptyMap(),
        // Audit 2.1.1 (C-03): bisa dipaksa per-panggilan tanpa mengubah konfigurasi global.
        coalesce: Boolean = WnrCoreConfig.coalesceIdenticalRequests
    ): WnrResponse<String> {
        val url = urlFor(endpoint, query)
        if (!coalesce) return get(endpoint, query)

        return coalescer.execute(coalescingKey(url)) {
            val builder = Request.Builder().url(url).get()
            injectDefaultHeaders(builder)
            executeWithPolicy(builder.build())
        }
    }

    /** POST dengan body JSON. */
    suspend fun post(endpoint: String, jsonBody: String): WnrResponse<String> = send("POST", endpoint, jsonBody)

    /** PUT dengan body JSON. */
    suspend fun put(endpoint: String, jsonBody: String): WnrResponse<String> = send("PUT", endpoint, jsonBody)

    /** PATCH dengan body JSON. */
    suspend fun patch(endpoint: String, jsonBody: String): WnrResponse<String> = send("PATCH", endpoint, jsonBody)

    /** DELETE (body opsional). */
    suspend fun delete(endpoint: String, jsonBody: String? = null): WnrResponse<String> {
        val body = jsonBody?.toRequestBody(JSON)
        val builder = Request.Builder().url(urlFor(endpoint)).apply {
            if (body != null) delete(body) else delete()
        }
        injectDefaultHeaders(builder)
        return executeWithPolicy(builder.build())
    }

    /**
     * Eksekusi request yang sudah dibangun (dipakai proxy anotasi).
     * Retry + circuit breaker + mock + metrik diterapkan di sini.
     */
    suspend fun execute(
        request: Request,
        retryManagerOverride: RetryManager? = null
    ): WnrResponse<String> {
        val builder = request.newBuilder()
        WnrCoreConfig.defaultHeaders.forEach { (key, value) ->
            if (request.header(key) == null) builder.header(key, value)
        }
        return executeWithPolicy(builder.build(), retryManagerOverride)
    }

    /**
     * Eksekusi request dengan body **streaming** (tidak dimuat ke memori).
     *
     * Pemanggil WAJIB menutup `StreamedResponse` (pakai `use { }`) agar koneksi
     * kembali ke pool. Bila server membalas non-2xx, body dibaca sebagai teks
     * (biasanya kecil) dan dikembalikan sebagai [WnrResponse.Error].
     */
    suspend fun executeStreaming(request: Request): WnrResponse<StreamedResponse> = withContext(Dispatchers.IO) {
        val startedAt = System.currentTimeMillis()

        fun recordMetric(code: Int) {
            if (!WnrCoreConfig.enableMetrics) return
            WnrMetrics.record(
                method = request.method,
                endpoint = request.url.encodedPath(),
                code = code,
                durationMs = System.currentTimeMillis() - startedAt
            )
        }

        try {
            val response = httpClient.newCall(request).execute()
            if (!response.isSuccessful) {
                val errorBody = runCatching { response.body?.string() ?: "" }.getOrDefault("")
                val hint = RetryManager.parseRetryAfter(response.headers.get("Retry-After"))
                response.close()
                recordMetric(response.code)
                return@withContext WnrResponse.Error(
                    code = response.code,
                    message = errorBody.ifBlank { response.message },
                    retryAfterMs = hint
                )
            }
            recordMetric(response.code)
            WnrResponse.Success(StreamedResponse(response, response.code))
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            recordMetric(-1)
            WnrResponse.Error(-1, e.message ?: "Koneksi gagal", e)
        } catch (e: Exception) {
            recordMetric(-1)
            WnrResponse.Error(-1, e.message ?: "Terjadi kesalahan tidak diketahui", e)
        }
    }

    /** Upload file dengan progress. */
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
     * @return [Call] agar bisa dibatalkan (`call.cancel()`)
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

    /** Metrik milik client ini (agregat dengan client lain, lihat WnrMetrics). */
    fun metrics(): MetricsSnapshot = WnrMetrics.snapshot()

    /** Tutup dispatcher & koneksi (panggil saat aplikasi/service berhenti). */
    fun close() {
        httpClient.dispatcher.executorService.shutdown()
        httpClient.connectionPool.evictAll()
        httpClient.cache?.close()
    }

    /** Alias lama. */
    fun shutdown() = close()

    /** Statistik penggabungan request (berapa pemanggil menumpang request lain). */
    fun coalescedJoins(): Long = coalescer.joinedRequests()

    /**
     * Kunci penggabungan request.
     *
     * Audit 2.3.1 (F-27): dulu kuncinya hanya `"GET $url"`, sehingga dua pemanggil
     * yang berjalan bersamaan dengan **kredensial berbeda** (token diganti saat
     * login/logout, atau header default berisi identitas pengguna) bisa berbagi satu
     * respons — berpotensi menampilkan data pengguna lain. Kredensial kini menjadi
     * bagian kunci (di-hash, tidak pernah disimpan mentah).
     */
    internal fun coalescingKey(url: String): String {
        val auth = TokenAuthInterceptor.getToken().orEmpty()
        val headers = WnrCoreConfig.defaultHeaders.entries
            .sortedBy { it.key.lowercase() }
            .joinToString("&") { "${it.key.lowercase()}=${it.value}" }
        if (auth.isEmpty() && headers.isEmpty()) return "GET $url"
        val material = "auth:$auth|headers:$headers"
        val hash = java.security.MessageDigest.getInstance("SHA-256")
            .digest(material.toByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(16)
        return "GET $url|ctx:$hash"
    }

    // ============================ INTERNAL HELPER ============================

    private suspend fun send(method: String, endpoint: String, jsonBody: String): WnrResponse<String> {
        val body = jsonBody.toRequestBody(JSON)
        val builder = Request.Builder().url(urlFor(endpoint)).method(method, body)
        injectDefaultHeaders(builder)
        return executeWithPolicy(builder.build())
    }

    /**
     * Hasil satu percobaan HTTP: response + kode status asli.
     *
     * Audit 2.3.1 (F-06): dulu metrik mencatat `200` untuk **semua** respons sukses,
     * sehingga 201/204 dan statistik per-status tidak pernah benar. Kode asli kini
     * dibawa terpisah agar `WnrResponse.Success` tetap kompatibel.
     */
    private data class Attempt(val response: WnrResponse<String>, val status: Int)

    /** Satu eksekusi HTTP tanpa retry (mock & log diterapkan di sini). */
    private suspend fun executeRaw(request: Request): Attempt = withContext(Dispatchers.IO) {
        if (WnrCoreConfig.enableMocking) {
            val mocked = MockEngine.respond(request)
            if (mocked != null) {
                val (status, body) = mocked
                return@withContext Attempt(
                    if (status in 200..299) WnrResponse.Success(body) else WnrResponse.Error(status, body),
                    status
                )
            }
            // 2.1.1: perilaku saat tidak ada rule bisa diatur lewat config.
            if (!WnrCoreConfig.mockFallbackToNetwork) {
                return@withContext Attempt(
                    WnrResponse.Error(
                        404,
                        "Mock tidak ditemukan untuk ${request.method} ${request.url.encodedPath()} " +
                            "(mockFallbackToNetwork = false)"
                    ),
                    404
                )
            }
        }

        val start = System.currentTimeMillis()
        try {
            httpClient.newCall(request).execute().use { response ->
                val bodyString = response.body?.string() ?: ""
                if (enableLogging || WnrCoreConfig.enableLogging) {
                    Logger.logRequest(request)
                    Logger.logResponse(response, bodyString, start)
                }
                val typed = if (response.isSuccessful) {
                    WnrResponse.Success(bodyString)
                } else {
                    WnrResponse.Error(
                        code = response.code,
                        message = bodyString.ifBlank { response.message },
                        retryAfterMs = RetryManager.parseRetryAfter(response.headers.get("Retry-After"))
                    )
                }
                Attempt(typed, response.code)
            }
        } catch (e: CancellationException) {
            // Audit 2.3.1 (F-08): pembatalan coroutine jangan diubah menjadi error biasa.
            throw e
        } catch (e: IOException) {
            Attempt(WnrResponse.Error(-1, e.message ?: "Koneksi gagal", e), -1)
        } catch (e: Exception) {
            Attempt(WnrResponse.Error(-1, e.message ?: "Terjadi kesalahan tidak diketahui", e), -1)
        }
    }

    /** Retry + circuit breaker + metrik. */
    private suspend fun executeWithPolicy(
        request: Request,
        retryManagerOverride: RetryManager? = null
    ): WnrResponse<String> {
        val manager = retryManagerOverride ?: retryManager
        val startedAt = System.currentTimeMillis()
        var attempts = 0
        var lastStatus = 0

        val result = CircuitBreaker.run {
            manager.executeWithRetry {
                val attemptRequest = if (attempts++ == 0) {
                    request
                } else {
                    request.newBuilder().tag(RetryMarker::class.java, RetryMarker()).build()
                }
                executeRaw(attemptRequest).also { lastStatus = it.status }.response
            }
        }

        if (WnrCoreConfig.enableMetrics) {
            val code = when (result) {
                is WnrResponse.Success -> lastStatus.takeIf { it in 200..299 } ?: 200
                is WnrResponse.Error -> result.code
                WnrResponse.Loading -> 0
            }
            WnrMetrics.record(
                method = request.method,
                endpoint = request.url.encodedPath(),
                code = code,
                durationMs = System.currentTimeMillis() - startedAt,
                attempts = attempts.coerceAtLeast(1)
            )
        }

        return result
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

    /** Encode query value sesuai RFC 3986 (spasi → %20, bukan +). */
    private fun encode(value: String): String =
        java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    /**
     * Menyisipkan global header dari config.
     * BUG 2.1.1: `User-Agent` dulu SELALU ditimpa, menghapus UA khusus yang sudah
     * di-set pemanggil. Sekarang hanya dipasang bila header belum ada.
     */
    private fun injectDefaultHeaders(builder: Request.Builder) {
        WnrCoreConfig.defaultHeaders.forEach { (key, value) ->
            builder.header(key, value)
        }
        val agent = WnrCoreConfig.userAgent
        if (!agent.isNullOrBlank()) {
            val probe = builder.build()
            if (probe.header("User-Agent") == null) {
                builder.header("User-Agent", agent)
            }
        }
    }

    // ========================== BUILDER DSL ===========================

    class Builder {
        private var baseUrl: String = ""
        private var enableLogging: Boolean = WnrCoreConfig.enableLogging
        private val interceptors = mutableListOf<Interceptor>()
        private var cacheDir: File? = null
        private var cacheSizeBytes: Long = DEFAULT_CACHE_SIZE

        fun baseUrl(url: String) = apply { this.baseUrl = url }
        fun enableLogging(enable: Boolean) = apply { this.enableLogging = enable }
        fun addInterceptor(interceptor: Interceptor) = apply { interceptors.add(interceptor) }

        /** Aktifkan HTTP cache OkHttp (GET) di folder tertentu. */
        fun cache(dir: File, maxSizeBytes: Long = DEFAULT_CACHE_SIZE) = apply {
            this.cacheDir = dir
            this.cacheSizeBytes = maxSizeBytes
        }

        /** Batasi laju request per detik memakai token bucket. */
        fun rateLimit(requestsPerSecond: Int, burst: Int = requestsPerSecond) = apply {
            addInterceptor(RateLimitInterceptor(TokenBucket(burst, requestsPerSecond.toDouble())))
        }

        fun build(): WnrClient {
            require(baseUrl.isNotBlank()) { "Base URL tidak boleh kosong!" }
            require(baseUrl.startsWith("http://") || baseUrl.startsWith("https://")) {
                "Base URL harus diawali http:// atau https:// (ditemukan: $baseUrl)"
            }
            return WnrClient(baseUrl, enableLogging, interceptors.toList(), cacheDir, cacheSizeBytes)
        }
    }

    internal companion object {
        val JSON = "application/json; charset=utf-8".toMediaTypeOrNull()
        const val DEFAULT_CACHE_SIZE = 10L * 1024 * 1024
    }
}
