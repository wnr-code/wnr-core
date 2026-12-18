/**
 * Nama File    : Logger.kt
 * Versi        : v2.1.1-AuditFix
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * Logger global untuk seluruh proses HTTP (request, response, error).
 *
 * Catatan audit (2026-12):
 * - SEBELUMNYA file ini mengimpor `android.util.Log` + `org.json`, sehingga library
 *   tidak bisa dipakai/di-unit-test di JVM murni. Sekarang 100% tanpa dependensi Android.
 * - Nilai header sensitif (Authorization/Cookie/Token) otomatis diredaksi.
 * - Output bisa diarahkan ke Logcat lewat `Logger.setSink { ... }`.
 */

package com.wnr.core

import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Logger {

    private const val TAG = "WNR-LOG"

    private val SENSITIVE_HEADERS = setOf(
        "authorization", "cookie", "set-cookie", "proxy-authorization", "x-api-key", "token"
    )

    /**
     * Parameter query & field JSON yang nilainya tidak boleh muncul di log.
     * Audit 2.3.0 (D-05): sebelumnya hanya header yang diredaksi, sehingga
     * `?access_token=…` dan `"password":"…"` tercetak apa adanya.
     */
    private val SENSITIVE_PARAMS = setOf(
        "token", "access_token", "refresh_token", "id_token", "api_key", "apikey",
        "key", "secret", "password", "passwd", "pwd", "signature", "sig",
        "auth", "authorization", "session", "sessionid", "pin", "otp", "code"
    )

    private val SENSITIVE_JSON_KEYS = SENSITIVE_PARAMS + setOf(
        "credit_card", "creditcard", "card_number", "cvv", "cvc", "ssn", "nik", "ktp"
    )

    /** Sink log. Default: stdout. Di Android bisa diganti ke Logcat. */
    private var sink: (level: String, message: String) -> Unit = { level, message ->
        if (level == "E") System.err.println("[$TAG] $message") else println("[$TAG] $message")
    }

    /**
     * Ganti tujuan output log.
     * Contoh Android: `Logger.setSink { level, msg -> Log.println(if (level == "E") Log.ERROR else Log.DEBUG, "WNR-LOG", msg) }`
     */
    fun setSink(newSink: (level: String, message: String) -> Unit) {
        sink = newSink
    }

    /** Log request HTTP ke konsol dan file jika aktif */
    fun logRequest(request: Request) {
        if (!isEnabled()) return

        val log = buildString {
            appendLine("➡️ REQUEST: ${request.method} ${redactUrl(request.url.toString())}")
            request.headers.forEach { (name, value) ->
                appendLine("🔸 Header: $name: ${maskIfSensitive(name, value)}")
            }
            if (WnrCoreConfig.enableRequestFingerprint) {
                appendLine("🧬 Fingerprint: ${RequestFingerprint.from(request)}")
            }
        }

        logToConsoleAndFile(log)
    }

    /** Log response HTTP + durasi */
    fun logResponse(response: Response, body: String, startTime: Long = 0L) {
        if (!isEnabled()) return

        val log = buildString {
            appendLine("⬅️ RESPONSE: ${response.code} ${response.message}")
            if (startTime > 0L) {
                appendLine("⏱️ Duration: ${System.currentTimeMillis() - startTime}ms")
            }
            appendLine("📦 Body:").appendLine(redactJson(prettyJson(body)))
        }

        logToConsoleAndFile(log)
    }

    /** Log bebas dari internal tool lain */
    fun log(message: String) {
        if (!isEnabled()) return
        logToConsoleAndFile("📘 INFO: $message")
    }

    /** Log error khusus (bisa digunakan global) */
    fun error(message: String) {
        if (WnrCoreConfig.silentMode) return
        sink("E", "❌ ERROR: $message")
        if (WnrCoreConfig.enableLogToFile) {
            saveLogToFile("❌ ERROR: $message")
        }
    }

    /** Apakah logging aktif? (debugMode juga mengaktifkan log — bug 2.1.1) */
    fun isEnabled(): Boolean =
        (WnrCoreConfig.enableLogging || WnrCoreConfig.debugMode) && !WnrCoreConfig.silentMode

    /** Samarkan nilai parameter query sensitif pada URL (bentuk apa adanya, tanpa parsing). */
    fun redactUrl(url: String): String {
        if (!WnrCoreConfig.redactSensitiveHeaders) return url
        val qIndex = url.indexOf('?')
        if (qIndex < 0) return url
        val base = url.substring(0, qIndex)
        val query = url.substring(qIndex + 1)
        val redacted = query.split('&').joinToString("&") { part ->
            val name = part.substringBefore('=').lowercase(Locale.ROOT)
            if (name in SENSITIVE_PARAMS && part.contains('=')) "$name=███" else part
        }
        return "$base?$redacted"
    }

    /**
     * Samarkan nilai field sensitif pada teks JSON (regex sederhana, tetap aman untuk
     * JSON besar). Dipakai untuk body request/response di log.
     */
    fun redactJson(json: String): String {
        if (!WnrCoreConfig.redactSensitiveHeaders || json.isEmpty()) return json
        var result = json
        SENSITIVE_JSON_KEYS.forEach { key ->
            val regex = Regex("(\"$key\"\\s*:\\s*)(\"[^\"]*\"|[-0-9.eE+]+|true|false|null)", RegexOption.IGNORE_CASE)
            result = regex.replace(result) { m -> m.groupValues[1] + "\"███\"" }
        }
        return result
    }

    internal fun maskIfSensitive(name: String, value: String): String {
        if (!WnrCoreConfig.redactSensitiveHeaders) return value
        return if (name.lowercase(Locale.ROOT) in SENSITIVE_HEADERS) "███ (redacted)" else value
    }

    /** Format JSON agar lebih rapi */
    fun prettyJson(json: String): String {
        val trimmed = json.trim()
        if (trimmed.isEmpty()) return json
        return try {
            val element = com.google.gson.JsonParser.parseString(trimmed)
            com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(element)
        } catch (_: Exception) {
            json
        }
    }

    private fun logToConsoleAndFile(log: String) {
        sink("D", log)
        if (WnrCoreConfig.enableLogToFile) {
            saveLogToFile(log)
        }
    }

    /** Simpan ke file log (lokasi dari WnrCoreConfig atau default) */
    @Synchronized
    private fun saveLogToFile(content: String) {
        try {
            val filePath = WnrCoreConfig.logFilePath
                ?: "${System.getProperty("user.home")}/wnr_debug_log.txt"
            val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
            File(filePath).appendText("[$timestamp]\n$content\n\n")
        } catch (e: Exception) {
            sink("E", "💥 Gagal menyimpan log ke file: ${e.localizedMessage}")
        }
    }
}
