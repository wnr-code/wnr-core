/**
 * Nama File    : ValidationLogger.kt
 * Versi        : v2.1.1-AuditFix
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 * Pengembang   : AEP
 *
 * Deskripsi    :
 * Pencatat hasil validasi JSON ke file (CI/CD, debugging, audit).
 *
 * Catatan audit (2026-12):
 * - `SimpleDateFormat` tidak thread-safe (bisa menghasilkan timestamp rusak saat
 *   dipakai paralel). Diganti `java.time`.
 * - Folder parent dibuat otomatis saat menulis (dulu hanya saat ganti path).
 * - Semua operasi tulis disinkronkan agar log tidak saling menimpa.
 */

package com.wnr.tools

import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

object ValidationLogger {

    private var logFile: File = File(System.getProperty("user.home"), "wnroke_validation_log.txt")

    private val formatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    private val lock = Any()

    /** Ubah lokasi file log. */
    @Synchronized
    fun setCustomLogPath(path: String) {
        logFile = File(path)
        logFile.parentFile?.mkdirs()
    }

    /** Path log saat ini. */
    fun currentLogPath(): String = logFile.absolutePath

    /** Catat validasi gagal. */
    fun logError(
        json: String,
        error: String,
        modelName: String,
        additionalInfo: String? = null,
        tag: String = "VALIDATION"
    ) {
        val message = buildString {
            appendLine("❌ [${now()}] [$tag] Validation Error - Model: $modelName")
            appendLine("🔍 Message   : $error")
            appendLine("📦 JSON      : $json")
            additionalInfo?.let { appendLine("ℹ️  Info      : $it") }
            appendLine("──────────────────────────────────────────────────────")
        }
        write(message)
    }

    /** Catat validasi berhasil. */
    fun logSuccess(
        json: String,
        modelName: String,
        additionalInfo: String? = null,
        tag: String = "VALIDATION"
    ) {
        val message = buildString {
            appendLine("✅ [${now()}] [$tag] Validation OK - Model: $modelName")
            appendLine("📦 JSON      : $json")
            additionalInfo?.let { appendLine("ℹ️  Info      : $it") }
            appendLine("──────────────────────────────────────────────────────")
        }
        write(message)
    }

    /** Kosongkan log. */
    fun clearLog() = synchronized(lock) {
        runCatching { if (logFile.exists()) logFile.writeText("") }
        Unit
    }

    /** Baca seluruh isi log. */
    fun readLog(): String = synchronized(lock) {
        if (logFile.exists()) logFile.readText() else "📭 Tidak ada log tersedia."
    }

    private fun write(message: String) {
        synchronized(lock) {
            runCatching {
                logFile.parentFile?.mkdirs()
                logFile.appendText("$message\n")
            }
        }
    }

    private fun now(): String = LocalDateTime.now().format(formatter)
}
