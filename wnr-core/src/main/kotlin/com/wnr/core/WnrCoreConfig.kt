/**
 * Nama File    : WnrCoreConfig.kt
 * Versi        : v2.2.0-AuditFix
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 *
 * Deskripsi    :
 * Konfigurasi global tunggal untuk seluruh ekosistem WNR.
 * Semua flag di sini bersifat runtime (bisa diubah kapan saja).
 *
 * Catatan audit (2026-12):
 * - Nilai default dibuat "aman produksi": logging MATI, retry/dedupe tetap aktif.
 * - Ditambah timeout HTTP (connect/read/write) yang sebelumnya dipakai oleh
 *   WnrClient tapi belum dideklarasikan (sumber error kompilasi).
 */

package com.wnr.core

import okhttp3.Interceptor

object WnrCoreConfig {

    // ===================== LOGGING =====================
    /** Aktifkan log request/response. Default MATI agar token/body tidak bocor ke log produksi. */
    var enableLogging: Boolean = false

    /** Tulis fingerprint request ke log */
    var enableRequestFingerprint: Boolean = false

    /** Tulis log ke file lokal (lokasi diatur di logFilePath) */
    var enableLogToFile: Boolean = false

    /** Lokasi file log (jika enableLogToFile true) */
    var logFilePath: String? = null

    /** Nonaktifkan semua log, override semua flag di atas */
    var silentMode: Boolean = false

    /** Mode debug developer (log tambahan + stacktrace internal) */
    var debugMode: Boolean = false

    /** Redaksi nilai header sensitif (Authorization, Cookie, ...) saat logging */
    var redactSensitiveHeaders: Boolean = true

    // ===================== TIMEOUT HTTP =====================
    /** Timeout koneksi (detik) */
    var connectTimeoutSeconds: Long = 20L

    /** Timeout upload / tulis body (detik) */
    var uploadTimeoutSeconds: Long = 60L

    /** Timeout download / baca body (detik) */
    var downloadTimeoutSeconds: Long = 60L

    // ===================== HEADER DEFAULT =====================
    /** Header default yang otomatis disisipkan ke semua request */
    var defaultHeaders: MutableMap<String, String> = mutableMapOf()

    // ===================== FINGERPRINT / REQUEST TRACKER =====================
    /** Gunakan fingerprint persisten (disimpan ke file) */
    var usePersistentFingerprint: Boolean = false

    /** Blokir request duplikat (double click / spam) */
    var rejectDuplicateRequest: Boolean = false

    /**
     * Jendela waktu (ms) untuk menganggap dua request identik sebagai duplikat.
     * Request yang sama setelah jendela ini lewat akan diizinkan lagi.
     */
    var duplicateWindowMs: Long = 1_500L

    // ===================== RETRY CONFIG =====================
    /** Aktifkan auto-retry request */
    var enableRetry: Boolean = true

    /** Jumlah retry maksimum */
    var maxRetryCount: Int = 3

    /** Delay awal sebelum retry pertama (ms) */
    var retryInitialDelay: Long = 1000L

    /** Faktor kenaikan delay (exponential backoff multiplier) */
    var retryBackoffMultiplier: Double = 2.0

    /** Retry hanya untuk error transient (5xx, 408, 429, IO). Matikan untuk retry semua error. */
    var retryOnlyTransientErrors: Boolean = true

    // ===================== CIRCUIT BREAKER =====================
    /** Aktifkan pemutus otomatis jika banyak gagal */
    var circuitBreakerEnabled: Boolean = true

    /** Jumlah gagal berturut-turut sebelum blokir */
    var circuitBreakerThreshold: Int = 5

    /** Waktu blokir aktif sebelum reset otomatis (ms) */
    var circuitBreakerResetTimeMs: Long = 60_000L

    /** Log aktivitas internal circuit breaker */
    var circuitBreakerDebugLog: Boolean = true

    // ===================== INTERCEPTOR & EXTENSIONS =====================
    /** Interceptor OkHttp global tambahan */
    var globalInterceptors: MutableList<Interceptor> = mutableListOf()

    // ===================== MOCK / TESTING / JSON =====================
    /** Aktifkan response mock berdasarkan anotasi @Mockable (belum diimplementasikan) */
    var enableMocking: Boolean = false

    /** Gunakan parser JSON custom (misal: Moshi/Gson adapter) */
    var useCustomJsonParser: Boolean = false
}
