/**
 * Nama File    : DownloadHelper.kt
 * Versi        : v2.0.0-DownloadEngine
 * Dibuat Pada  : 08 April 2025
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 * Dibantu oleh : Intelligent AI Development Supreme AI-X
 *
 * Deskripsi    :
 * Utilitas untuk mengunduh file dari internet dengan dukungan progress dan error handling.
 * Cocok untuk mendownload video, dokumen, APK, ZIP, atau konten berukuran besar.
 *
 * 🔋 Fitur:
 * ✅ Progress download real-time (percent)
 * ✅ Penanganan error dengan pesan yang ramah developer
 * ✅ Kompatibel untuk background download service atau UI progresif
 *
 * Dukungan     : https://trakteer.id/anichinapk/tip?open=true
 * Situs Utama  : https://wnr.app
 */

 package com.wnr.core

 import okhttp3.*
 import okio.buffer
 import okio.sink
 import java.io.File
 import java.io.IOException
 
 /**
  * Interface untuk memantau status download
  */
 interface DownloadListener {
     fun onProgress(percent: Int)
     fun onSuccess(file: File)
     fun onError(error: String)
 }
 
 /**
  * Utilitas global untuk mengunduh file dari URL ke storage lokal.
  */
 object DownloadHelper {
 
     private val client = OkHttpClient()
 
     /**
      * Unduh file dari URL ke file tujuan
      *
      * @param url URL lengkap file yang ingin diunduh
      * @param outputFile File tujuan penyimpanan lokal
      * @param listener Listener untuk progress dan status
      */
     fun downloadFile(
         url: String,
         outputFile: File,
         listener: DownloadListener
     ) {
         val request = Request.Builder().url(url).build()
 
         client.newCall(request).enqueue(object : Callback {
             override fun onFailure(call: Call, e: IOException) {
                 listener.onError(e.message ?: "❌ Gagal mengunduh file.")
             }
 
             override fun onResponse(call: Call, response: Response) {
                 if (!response.isSuccessful) {
                     listener.onError("❌ Server error: ${response.code}")
                     return
                 }
 
                 val body = response.body
                 if (body == null) {
                     listener.onError("❌ Body response kosong.")
                     return
                 }
 
                 try {
                     val totalBytes = body.contentLength()
                     val inputStream = body.byteStream()
                     val outputSink = outputFile.sink().buffer()
 
                     val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                     var downloadedBytes = 0L
                     var read: Int
 
                     while (inputStream.read(buffer).also { read = it } != -1) {
                         outputSink.write(buffer, 0, read)
                         downloadedBytes += read
 
                         // Hitung persentase progres
                         val progress = ((downloadedBytes.toDouble() / totalBytes) * 100).toInt()
                             .coerceAtMost(100)
                         listener.onProgress(progress)
                     }
 
                     outputSink.close()
                     inputStream.close()
                     listener.onSuccess(outputFile)
 
                 } catch (e: Exception) {
                     listener.onError("❌ Gagal menyimpan file: ${e.message}")
                 }
             }
         })
     }
 
     private const val DEFAULT_BUFFER_SIZE = 8 * 1024 // 8 KB
 }
 