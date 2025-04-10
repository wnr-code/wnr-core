/**
 * Nama File    : CircuitBreaker.kt
 * Versi        : v3.0.0-DewaShield-AEP
 * Dibuat Pada  : 10 April 2025
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 * Pengembang   : AEP
 * Engine AI    : wnr-intelli-AEP
 *
 * Deskripsi    :
 * Circuit Breaker dengan kemampuan pemantauan dan recovery otomatis.
 * Mencegah request terus-menerus ke server saat sedang error beruntun.
 *
 * Fitur Unggulan:
 * ✅ Auto reset setelah cooldown
 * ✅ Debug log aktif/inaktif via konfigurasi
 * ✅ Manual forceOpen dan forceReset
 * ✅ Dapat diintegrasikan dengan DevTools, Dashboard, atau AI HealthMonitor
 * ✅ Mendukung tracing dan testing
 */

 package com.wnr.core

 import kotlinx.coroutines.delay
 import java.util.concurrent.atomic.AtomicInteger
 
 object CircuitBreaker {
 
     private val failureCount = AtomicInteger(0)
     private var lastFailureTime: Long = 0
     private var isOpen = false
 
     /**
      * Apakah circuit breaker sedang aktif (memblokir request)?
      */
     fun isOpen(): Boolean {
         if (!WnrCoreConfig.circuitBreakerEnabled) return false
 
         val now = System.currentTimeMillis()
         val elapsed = now - lastFailureTime
         val resetTime = WnrCoreConfig.circuitBreakerResetTimeMs
 
         if (isOpen && elapsed > resetTime) {
             // Reset otomatis jika sudah lewat waktu blokir
             failureCount.set(0)
             isOpen = false
             log("✅ CircuitBreaker dibuka kembali setelah cooldown (${resetTime}ms)")
         }
 
         return isOpen
     }
 
     /**
      * Jika request sukses, reset counter dan buka circuit (jika sebelumnya error)
      */
     fun onSuccess() {
         if (isOpen || failureCount.get() > 0) {
             log("✅ Request sukses, reset counter CircuitBreaker.")
         }
         failureCount.set(0)
         isOpen = false
     }
 
     /**
      * Jika request gagal, naikkan counter dan aktifkan breaker jika perlu
      */
     fun onFailure() {
         if (!WnrCoreConfig.circuitBreakerEnabled) return
 
         val count = failureCount.incrementAndGet()
         lastFailureTime = System.currentTimeMillis()
 
         log("❌ Kegagalan ke-$count dari threshold ${WnrCoreConfig.circuitBreakerThreshold}")
 
         if (count >= WnrCoreConfig.circuitBreakerThreshold) {
             isOpen = true
             log("🛑 CircuitBreaker AKTIF! Semua request akan diblok selama ${WnrCoreConfig.circuitBreakerResetTimeMs}ms")
         }
     }
 
     /**
      * Eksekusi request dalam pelindung CircuitBreaker.
      * Mengembalikan error langsung jika sedang cooldown.
      */
     suspend fun <T> run(block: suspend () -> WnResponse<T>): WnResponse<T> {
         return if (isOpen()) {
             log("🚫 CircuitBreaker: Request ditolak (cooldown aktif).")
             WnResponse.Error(-999, "CircuitBreaker aktif: request ditolak.")
         } else {
             val result = block()
             when (result) {
                 is WnResponse.Success -> onSuccess()
                 is WnResponse.Error -> onFailure()
                 else -> {} // Ignore loading
             }
             result
         }
     }
 
     /**
      * Force open breaker secara manual untuk testing atau simulasi.
      */
     fun forceOpen() {
         isOpen = true
         lastFailureTime = System.currentTimeMillis()
         log("⚠️ CircuitBreaker diaktifkan manual (testing/devtools)")
     }
 
     /**
      * Force reset breaker ke kondisi normal.
      */
     fun forceReset() {
         isOpen = false
         failureCount.set(0)
         lastFailureTime = 0
         log("🔄 CircuitBreaker di-reset manual.")
     }
 
     /**
      * Dapatkan status lengkap saat ini untuk debug / monitoring.
      */
     fun getStatus(): String {
         return if (isOpen) {
             "🚧 STATUS: OPEN → Blokir aktif selama ${System.currentTimeMillis() - lastFailureTime}ms"
         } else {
             "✅ STATUS: CLOSED → CircuitBreaker normal"
         }
     }
 
     /**
      * Log internal hanya jika aktif di konfigurasi.
      */
     private fun log(message: String) {
         if (WnrCoreConfig.circuitBreakerDebugLog) {
             println("🧠 [CircuitBreaker] $message")
         }
     }
 }
 