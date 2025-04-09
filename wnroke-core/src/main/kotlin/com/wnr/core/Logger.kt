/**
 * Nama File    : Logger.kt
 * Versi        : v2.0.0-InfinityDebug
 * Dibuat Pada  : 08 April 2025
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 * Dibantu oleh : Intelligent AI Development Supreme AI-X
 *
 * Deskripsi    :
 * Logger global untuk seluruh proses HTTP (request, response, error).
 * Mendukung:
 * - JSON pretty print
 * - Header detail
 * - Fingerprint injection
 * - Durasi request
 * - Penyimpanan log ke file
 *
 * 📦 Didesain untuk integrasi dengan:
 * - CircuitBreaker
 * - RetryManager
 * - Fingerprint Tracker
 *
 * Dukungan     : https://trakteer.id/anichinapk/tip?open=true
 * Situs Utama  : https://wnr.app
 */

 package com.wnr.core

 import android.util.Log
 import okhttp3.Request
 import okhttp3.Response
 import org.json.JSONArray
 import org.json.JSONObject
 import java.io.File
 import java.text.SimpleDateFormat
 import java.util.*
 
 object Logger {
 
     private const val TAG = "WNR-LOG"
 
     /**
      * Log request HTTP ke konsol dan file jika aktif
      */
     fun logRequest(request: Request) {
         if (!WnrCoreConfig.enableLogging || WnrCoreConfig.silentMode) return
 
         val log = buildString {
             appendLine("➡️ REQUEST: ${request.method} ${request.url}")
             request.headers.forEach { appendLine("🔸 Header: ${it.first}: ${it.second}") }
 
             if (WnrCoreConfig.enableRequestFingerprint) {
                 appendLine("🧬 Fingerprint: ${RequestFingerprint.from(request)}")
             }
         }
 
         logToConsoleAndFile(log)
     }
 
     /**
      * Log response HTTP ke konsol dan file
      */
     fun logResponse(response: Response, body: String, startTime: Long = 0L) {
         if (!WnrCoreConfig.enableLogging || WnrCoreConfig.silentMode) return
 
         val log = buildString {
             appendLine("⬅️ RESPONSE: ${response.code} ${response.message}")
             if (startTime > 0L) {
                 val duration = System.currentTimeMillis() - startTime
                 appendLine("⏱️ Duration: ${duration}ms")
             }
 
             appendLine("📦 Body:").appendLine(prettyJson(body))
         }
 
         logToConsoleAndFile(log)
     }
 
     /**
      * Log bebas dari internal tool lain
      */
     fun log(message: String) {
         if (!WnrCoreConfig.enableLogging || WnrCoreConfig.silentMode) return
         logToConsoleAndFile("📘 INFO: $message")
     }
 
     /**
      * Log error khusus (bisa digunakan global)
      */
     fun error(message: String) {
         if (!WnrCoreConfig.silentMode) {
             Log.e(TAG, "❌ ERROR: $message")
         }
         if (WnrCoreConfig.enableLogToFile) {
             saveLogToFile("❌ ERROR: $message")
         }
     }
 
     /**
      * Format JSON agar lebih rapi
      */
     private fun prettyJson(json: String): String {
         return try {
             val trimmed = json.trim()
             if (trimmed.startsWith("{")) JSONObject(trimmed).toString(4)
             else if (trimmed.startsWith("[")) JSONArray(trimmed).toString(4)
             else json
         } catch (_: Exception) {
             json
         }
     }
 
     /**
      * Tulis ke Logcat dan file jika diaktifkan
      */
     private fun logToConsoleAndFile(log: String) {
         Log.d(TAG, log)
         if (WnrCoreConfig.enableLogToFile) {
             saveLogToFile(log)
         }
     }
 
     /**
      * Simpan ke file log (lokasi dari WnrCoreConfig atau default)
      */
     private fun saveLogToFile(content: String) {
         try {
             val filePath = WnrCoreConfig.logFilePath
                 ?: "${System.getProperty("user.home")}/wnr_debug_log.txt"
             val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
             File(filePath).appendText("[$timestamp]\n$content\n\n")
         } catch (e: Exception) {
             Log.e(TAG, "💥 Gagal menyimpan log ke file: ${e.localizedMessage}")
         }
     }
 }
 