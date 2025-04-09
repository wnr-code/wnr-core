/**
 * Nama File    : ValidationLogger.kt
 * Versi        : v2.0.0-LogXPlusUltra
 * Dibuat Pada  : 10 April 2025
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 * Pengembang   : AEP
 * Engine AI    : wnr-intelli-AEP
 *
 * Deskripsi    :
 * Logger validasi JSON tingkat lanjut.
 * 📋 Mencatat hasil validasi JSON (berhasil/gagal) ke file lokal.
 * 📡 Cocok untuk debugging runtime, monitoring test, dan laporan CI/CD otomatis.
 *
 * ✨ Fitur Baru:
 * ✅ Struktur log yang rapi dan readable
 * ✅ Dukungan info tambahan & tag khusus
 * ✅ Fungsi clear & export log
 * ✅ Lokasi fleksibel via custom path (opsional)
 */

 package com.wnr.tools

 import java.io.File
 import java.text.SimpleDateFormat
 import java.util.*
 
 object ValidationLogger {
 
     /** Lokasi default log */
     private var logFile: File = File(System.getProperty("user.home"), "wnroke_validation_log.txt")
 
     /** Formatter tanggal untuk timestamp log */
     private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
 
     /** Ubah path file log jika perlu */
     fun setCustomLogPath(path: String) {
         logFile = File(path)
         logFile.parentFile?.mkdirs()
     }
 
     /**
      * Log error saat validasi gagal
      */
     fun logError(json: String, error: String, modelName: String, additionalInfo: String? = null, tag: String = "VALIDATION") {
         val timestamp = now()
         val message = buildString {
             appendLine("❌ [$timestamp] [$tag] Validation Error - Model: $modelName")
             appendLine("🔍 Message   : $error")
             appendLine("📦 JSON      : $json")
             additionalInfo?.let { appendLine("ℹ️  Info      : $it") }
             appendLine("──────────────────────────────────────────────────────")
         }
         logFile.appendText("$message\n")
     }
 
     /**
      * Log info saat validasi berhasil
      */
     fun logSuccess(json: String, modelName: String, additionalInfo: String? = null, tag: String = "VALIDATION") {
         val timestamp = now()
         val message = buildString {
             appendLine("✅ [$timestamp] [$tag] Validation OK - Model: $modelName")
             appendLine("📦 JSON      : $json")
             additionalInfo?.let { appendLine("ℹ️  Info      : $it") }
             appendLine("──────────────────────────────────────────────────────")
         }
         logFile.appendText("$message\n")
     }
 
     /**
      * Kosongkan log
      */
     fun clearLog() {
         if (logFile.exists()) logFile.writeText("")
     }
 
     /**
      * Baca semua isi log
      */
     fun readLog(): String {
         return if (logFile.exists()) logFile.readText() else "📭 Tidak ada log tersedia."
     }
 
     /**
      * Timestamp sekarang dalam format rapi
      */
     private fun now(): String = dateFormat.format(Date())
 }
 