/**
 * Nama File    : WnrCoreConfig.kt
 * Versi        : v2.1-Infinity-Supreme
 * Dibuat Pada  : 08 April 2025
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 * Dibantu oleh : Intelligent AI Development Supreme AI-X
 *
 * Deskripsi    :
 * Konfigurasi global tunggal untuk seluruh ekosistem WNR.
 * Memegang semua flag internal, logging, retry, mock, keamanan, dan mode masa depan.
 *
 * Integrasi dengan:
 * - WnrClientBuilder
 * - WnrInterceptor
 * - WnrAnnotationProcessor
 * - WnrMockEngine
 * - WnrCallExecutor
 * - WnrCircuitBreaker
 *
 * 📡 Bisa diakses dan di-set dari manapun (singleton global).
 */

 package com.wnr.core

 object WnrCoreConfig {
 
     // ===================== LOGGING =====================
     /** Aktifkan semua log request/response (Logcat) */
     var enableLogging: Boolean = true
 
     /** Tulis fingerprint request ke log */
     var enableRequestFingerprint: Boolean = false
 
     /** Tulis log ke file lokal (lokasi diatur di logFilePath) */
     var enableLogToFile: Boolean = false
 
     /** Lokasi file log (jika enableLogToFile true) */
     var logFilePath: String? = null
 
     /** Nonaktifkan semua log, override semua flag di atas */
     var silentMode: Boolean = false
 
     /** Mode debug developer (aktifkan log tambahan dan trace internal) */
     var debugMode: Boolean = false
 
 
     // ===================== HEADER DEFAULT =====================
     /** Header default yang otomatis disisipkan ke semua request */
     var defaultHeaders: MutableMap<String, String> = mutableMapOf()
 
 
     // ===================== FINGERPRINT / REQUEST TRACKER =====================
     /** Gunakan fingerprint unik setiap request */
     var usePersistentFingerprint: Boolean = false
 
     /** Blokir request jika fingerprint sudah pernah dikirim (anti duplikat) */
     var rejectDuplicateRequest: Boolean = false
 
 
     // ===================== RETRY CONFIG =====================
     /** Aktifkan auto-retry request */
     var enableRetry: Boolean = true
 
     /** Jumlah retry maksimum */
     var maxRetryCount: Int = 3
 
     /** Delay awal sebelum retry pertama (ms) */
     var retryInitialDelay: Long = 1000L
 
     /** Faktor kenaikan delay (exponential backoff multiplier) */
     var retryBackoffMultiplier: Double = 2.0
 
 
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
     /** Interceptor global tambahan */
     var globalInterceptors: MutableList<Any> = mutableListOf()
 
     /** Aktifkan mode auto reconnect saat network drop */
     var enableAutoReconnect: Boolean = true
 
 
     // ===================== MOCK / TESTING / JSON =====================
     /** Aktifkan response mock berdasarkan anotasi @Mockable */
     var enableMocking: Boolean = false
 
     /** Gunakan parser JSON custom (misal: Moshi/Gson adapter) */
     var useCustomJsonParser: Boolean = false
 
 
     // ===================== FUTURE COMPAT / SDK AWARE =====================
     /** Aktifkan mode kompatibel untuk SDK Android masa depan */
     var sdkFutureCompatible: Boolean = true
 
     /** Simulasi test atau profil sistem yang sensitif terhadap SDK versi baru */
     var forceLegacyCompatibilityMode: Boolean = false
 }
 