/**
 * Nama File    : UploadProgressInterceptor.kt
 * Versi        : v2.0.0-SupremeUpload
 * Dibuat Pada  : 08 April 2025
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 * Pengembang   : AEP
 * Dibantu oleh : Intelligent AI Development Supreme AI-X
 *
 * Deskripsi    :
 * RequestBody kustom dengan pelacakan progress upload real-time.
 * Cocok untuk upload file besar dengan feedback ke UI/Logger.
 *
 * Fitur:
 * ✅ Notifikasi progress lengkap
 * ✅ Logging otomatis jika debug aktif
 * ✅ Bisa diperluas untuk fitur pause/resume (future plan)
 */

 package com.wnr.core

 import okhttp3.MediaType
 import okhttp3.RequestBody
 import okhttp3.MediaType.Companion.toMediaTypeOrNull
 import okio.BufferedSink
 import okio.source
 import java.io.File
 import kotlin.math.min
 
 /**
  * Listener untuk memantau progress upload.
  */
 interface ProgressListener {
     fun onProgressChanged(percentage: Int)
     fun onCompleted(durationMs: Long = -1)
     fun onError(exception: Exception)
 }
 
 /**
  * RequestBody upload file dengan pelacakan progress.
  *
  * @param file file yang akan diupload
  * @param contentType tipe konten MIME (contoh: "image/png")
  * @param listener listener untuk notifikasi progress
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
 
         try {
             file.inputStream().source().use { source ->
                 val totalBytes = contentLength()
                 var uploadedBytes = 0L
                 var read: Long
                 val bufferSize = DEFAULT_BUFFER_SIZE.toLong()
 
                 while (source.read(sink.buffer, bufferSize).also { read = it } != -1L) {
                     uploadedBytes += read
                     val progress = (uploadedBytes * 100 / totalBytes).toInt().coerceIn(0, 100)
                     listener.onProgressChanged(progress)
 
                     if (WnrCoreConfig.debugMode) {
                         println("⬆️ Upload progress: $progress% (${uploadedBytes}/$totalBytes bytes)")
                     }
 
                     sink.flush()
                 }
 
                 val duration = System.currentTimeMillis() - startTime
                 if (WnrCoreConfig.debugMode) {
                     println("✅ Upload selesai: ${file.name} (${totalBytes} bytes) dalam ${duration}ms")
                 }
 
                 listener.onCompleted(duration)
             }
         } catch (e: Exception) {
             listener.onError(e)
             throw e
         }
     }
 
     companion object {
         private const val DEFAULT_BUFFER_SIZE = 4096
     }
 }
 