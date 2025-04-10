/**
 * Nama File    : WnrClient.kt
 * Versi        : Infinity+ Edition v1.0.0
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 * Dibantu oleh : Intelligent AI Development Supreme AI-X
 *
 * Deskripsi    :
 * Client HTTP tingkat lanjut untuk Android/Kotlin dengan semua fitur mutakhir:
 * - Mendukung GET, POST, UPLOAD, DOWNLOAD (streamed)
 * - Logging, Header Global, CircuitBreaker, RetryManager
 * - Interceptor fingerprint duplikat, upload progress, download listener
 * - Kompatibel dengan coroutine, Compose, Flow, dan modular architecture
 *
 * 📦 Cocok sebagai pengganti Retrofit untuk aplikasi modern berbasis Android Compose & Jetpack.
 */

        //  * 🔗 Dukungan: https://trakteer.id/anichinapk/tip?open=true

        // ╔══════════════════════════════════════════════════════╗
        // ║                    W N R - C O R E                   ║
        // ║   Kotlin 2.x+ Ready • Async Networking • Clean API   ║
        // ║      Built for Speed, Power, and Future Tech         ║
        // ╚══════════════════════════════════════════════════════╝

 package com.wnr.core

 import kotlinx.coroutines.Dispatchers
 import kotlinx.coroutines.withContext
 import okhttp3.*
 import okhttp3.MediaType.Companion.toMediaTypeOrNull
 import okhttp3.RequestBody.Companion.toRequestBody
 import okio.buffer
 import okio.sink
 import java.io.File
 import java.io.IOException
 import java.util.concurrent.TimeUnit
 
 class WnrClient private constructor(
     private val baseUrl: String,
     private val enableLogging: Boolean
 ) {
 
     // ============================ HTTP CLIENT CONFIG ============================
     private val httpClient: OkHttpClient = OkHttpClient.Builder()
         .connectTimeout(WnrCoreConfig.uploadTimeoutSeconds, TimeUnit.SECONDS)
         .readTimeout(WnrCoreConfig.downloadTimeoutSeconds, TimeUnit.SECONDS)
         .writeTimeout(WnrCoreConfig.uploadTimeoutSeconds, TimeUnit.SECONDS)
         .addInterceptor(TokenAuthInterceptor())
         .apply {
             if (WnrCoreConfig.rejectDuplicateRequest) {
                 addInterceptor(AntiDuplicateInterceptor(WnrCoreConfig.usePersistentFingerprint))
             }
         }
         .build()
 
     private val retryManager = RetryManager()
 
     // ============================== PUBLIC API ==============================
 
     /**
      * Mengirim request GET
      */
     suspend fun get(endpoint: String): WnrResponse<String> {
         val builder = Request.Builder()
             .url(baseUrl + endpoint)
             .get()
         injectDefaultHeaders(builder)
         return CircuitBreaker.run {
             retryManager.executeWithRetry {
                 executeRequest(builder.build())
             }
         }
     }
 
     /**
      * Mengirim request POST dengan body JSON
      */
     suspend fun post(endpoint: String, jsonBody: String): WnrResponse<String> {
         val body = jsonBody.toRequestBody("application/json".toMediaTypeOrNull())
         val builder = Request.Builder()
             .url(baseUrl + endpoint)
             .post(body)
         injectDefaultHeaders(builder)
         return CircuitBreaker.run {
             retryManager.executeWithRetry {
                 executeRequest(builder.build())
             }
         }
     }
 
     /**
      * Upload file dengan progress
      */
     suspend fun uploadFile(
         endpoint: String,
         file: File,
         mimeType: String,
         listener: ProgressListener
     ): WnrResponse<String> {
         val requestBody = ProgressRequestBody(file, mimeType, listener)
         val builder = Request.Builder()
             .url(baseUrl + endpoint)
             .post(requestBody)
         injectDefaultHeaders(builder)
         return CircuitBreaker.run {
             retryManager.executeWithRetry {
                 uploadRequest(builder.build())
             }
         }
     }
 
     /**
      * Download file dengan progress ke outputFile
      */
     fun download(
         url: String,
         outputFile: File,
         listener: DownloadListener
     ) {
         val fullUrl = if (url.startsWith("http")) url else baseUrl + url
         val builder = Request.Builder().url(fullUrl)
         injectDefaultHeaders(builder)
 
         httpClient.newCall(builder.build()).enqueue(object : Callback {
             override fun onFailure(call: Call, e: IOException) {
                 listener.onError(e.message ?: "Gagal mengunduh file.")
             }
 
             override fun onResponse(call: Call, response: Response) {
                 if (!response.isSuccessful) {
                     listener.onError("Server error: ${response.code}")
                     return
                 }
 
                 val body = response.body ?: run {
                     listener.onError("Body kosong.")
                     return
                 }
 
                 try {
                     val totalBytes = body.contentLength()
                     val inputStream = body.byteStream()
                     val outputSink = outputFile.sink().buffer()
 
                     val buffer = ByteArray(8 * 1024)
                     var downloaded = 0L
                     var read: Int
 
                     while (inputStream.read(buffer).also { read = it } != -1) {
                         outputSink.write(buffer, 0, read)
                         downloaded += read
                         val progress = (downloaded * 100 / totalBytes).toInt().coerceAtMost(100)
                         listener.onProgress(progress)
                     }
 
                     outputSink.close()
                     inputStream.close()
                     listener.onSuccess(outputFile)
 
                     if (enableLogging) {
                         println("📥 Download selesai: ${outputFile.absolutePath}")
                     }
                 } catch (e: Exception) {
                     listener.onError(e.message ?: "Gagal menyimpan file.")
                 }
             }
         })
     }
 
     // ============================ INTERNAL HELPER ============================
 
     /**
      * Eksekusi request biasa (GET / POST)
      */
     private suspend fun executeRequest(request: Request): WnrResponse<String> {
         return withContext(Dispatchers.IO) {
             try {
                 val start = System.currentTimeMillis()
                 val response = httpClient.newCall(request).execute()
                 val bodyString = response.body?.string() ?: ""
 
                 if (enableLogging) {
                     Logger.logRequest(request)
                     Logger.logResponse(response, bodyString, start)
                 }
 
                 if (response.isSuccessful) {
                     WnrResponse.Success(bodyString)
                 } else {
                     WnrResponse.Error(response.code, bodyString)
                 }
             } catch (e: Exception) {
                 WnrResponse.Error(-1, e.message ?: "Terjadi kesalahan tidak diketahui")
             }
         }
     }
 
     /**
      * Eksekusi upload file
      */
     private suspend fun uploadRequest(request: Request): WnrResponse<String> {
         return withContext(Dispatchers.IO) {
             try {
                 val start = System.currentTimeMillis()
                 val response = httpClient.newCall(request).execute()
                 val responseBody = response.body?.string() ?: ""
 
                 if (enableLogging) {
                     Logger.logRequest(request)
                     Logger.logResponse(response, responseBody, start)
                 }
 
                 if (response.isSuccessful) {
                     WnrResponse.Success(responseBody)
                 } else {
                     WnrResponse.Error(response.code, responseBody)
                 }
             } catch (e: Exception) {
                 WnrResponse.Error(-1, e.message ?: "Terjadi kesalahan saat upload")
             }
         }
     }
 
     /**
      * Menyisipkan global header dari config
      */
     private fun injectDefaultHeaders(builder: Request.Builder) {
         WnrCoreConfig.defaultHeaders.forEach { (key, value) ->
             builder.addHeader(key, value)
         }
     }
 
     // ========================== BUILDER DSL ===========================
 
     /**
      * DSL builder class untuk memudahkan instansiasi WnrClient
      */
     class Builder {
         private var baseUrl: String = ""
         private var enableLogging: Boolean = false
 
         fun baseUrl(url: String) = apply { this.baseUrl = url }
         fun enableLogging(enable: Boolean) = apply { this.enableLogging = enable }
 
         fun build(): WnrClient {
             require(baseUrl.isNotEmpty()) { "Base URL tidak boleh kosong!" }
             return WnrClient(baseUrl, enableLogging)
         }
     }
 }
 