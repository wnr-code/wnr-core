/**
 * Nama File    : RetryManager.kt
 * Versi        : v3.0.0-InfinitySupreme
 * Dibuat Pada  : 08 April 2025
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 * Pengembang   : AEP
 * Dibantu oleh : Intelligent AI Development Supreme AI-X
 *
 * Deskripsi    :
 * RetryManager adalah pengelola otomatis untuk eksekusi ulang
 * pada permintaan yang gagal karena error sementara.
 *
 * Cocok untuk:
 * ✅ API error temporer
 * ✅ Timeout, koneksi lambat, server overload
 * ✅ Integrasi ke CircuitBreaker dan Logger
 */

 package com.wnr.core

 import kotlinx.coroutines.delay
 import kotlin.math.min
 
 /**
  * RetryManager: pengatur percobaan ulang (retry) otomatis.
  *
  * @param maxRetry jumlah maksimal percobaan
  * @param initialDelay waktu tunggu awal (ms)
  * @param backoffMultiplier pengali backoff (misal: 2.0)
  */
 class RetryManager(
     private val maxRetry: Int = WnrCoreConfig.maxRetryCount,
     private val initialDelay: Long = WnrCoreConfig.retryInitialDelay,
     private val backoffMultiplier: Double = WnrCoreConfig.retryBackoffMultiplier,
     private val sourceTag: String = "Default"
 ) {
 
     /**
      * Eksekusi dengan retry. Mengembalikan response sukses atau error terakhir.
      *
      * @param block blok suspend yang akan dijalankan
      * @param onFinalFailure handler opsional jika semua percobaan gagal
      */
     suspend fun <T> executeWithRetry(
         block: suspend () -> WnResponse<T>,
         onFinalFailure: ((Int) -> Unit)? = null
     ): WnResponse<T> {
         var attempt = 0
         var delayMs = initialDelay
 
         while (attempt < maxRetry) {
             val result = block()
 
             if (result is WnResponse.Success) {
                 logSuccess(attempt)
                 return result
             }
 
             attempt++
             logRetry(attempt, delayMs, result)
 
             if (attempt < maxRetry) {
                 delay(delayMs)
                 delayMs = calculateBackoff(delayMs)
             } else {
                 logFinalFailure()
                 onFinalFailure?.invoke(attempt)
                 return result
             }
         }
 
         return WnResponse.Error(-1, "Gagal setelah $maxRetry percobaan.")
     }
 
     /**
      * Hitung backoff delay berikutnya (max 60 detik)
      */
     private fun calculateBackoff(currentDelay: Long): Long {
         return min((currentDelay * backoffMultiplier).toLong(), 60_000L)
     }
 
     /**
      * Logging percobaan ulang
      */
     private fun logRetry(attempt: Int, delay: Long, result: WnResponse<*>) {
         if (WnrCoreConfig.debugMode || WnrCoreConfig.enableLogging) {
             val message = when (result) {
                 is WnResponse.Error -> result.message
                 else -> "Unknown error"
             }
             Logger.log("🔁 [$sourceTag] Retry #$attempt → Delay: ${delay}ms → Message: $message")
         }
     }
 
     /**
      * Logging jika berhasil setelah retry
      */
     private fun logSuccess(attempt: Int) {
         if (WnrCoreConfig.enableLogging) {
             Logger.log("✅ [$sourceTag] Sukses setelah percobaan ke-$attempt")
         }
     }
 
     /**
      * Logging kegagalan akhir
      */
     private fun logFinalFailure() {
         Logger.log("❌ [$sourceTag] Semua retry gagal setelah $maxRetry percobaan.")
     }
 }
 