/**
 * Nama File    : CircuitBreaker.kt
 * Versi        : v3.1.0-AuditFix
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 * Pengembang   : AEP
 *
 * Deskripsi    :
 * Circuit breaker global: berhenti mengirim request saat server terus gagal,
 * lalu mencoba lagi setelah cooldown.
 *
 * Catatan audit (2026-12), BUG yang diperbaiki:
 * 1. Typo kelas `WnResponse` (harus `WnrResponse`) → error kompilasi.
 * 2. State tidak thread-safe (`isOpen`, `lastFailureTime`). Sekarang memakai
 *    AtomicBoolean + AtomicLong sehingga aman dipakai banyak thread sekaligus.
 * 3. Setelah cooldown, breaker dulu reset counters tetapi `getStatus()` masih
 *    melaporkan kondisi lama. Sekarang status selalu konsisten.
 */

package com.wnr.core

import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

object CircuitBreaker {

    private val failureCount = AtomicInteger(0)
    private val lastFailureTime = AtomicLong(0L)
    private val open = AtomicBoolean(false)

    /** Apakah circuit breaker sedang memblokir request? */
    fun isOpen(): Boolean {
        if (!WnrCoreConfig.circuitBreakerEnabled) return false
        if (!open.get()) return false

        val elapsed = System.currentTimeMillis() - lastFailureTime.get()
        if (elapsed > WnrCoreConfig.circuitBreakerResetTimeMs) {
            if (open.compareAndSet(true, false)) {
                failureCount.set(0)
                log("✅ CircuitBreaker kembali normal setelah cooldown (${elapsed}ms)")
            }
            return false
        }
        return true
    }

    /** Request sukses → reset counter. */
    fun onSuccess() {
        if (open.get() || failureCount.get() > 0) {
            log("✅ Request sukses, reset counter CircuitBreaker.")
        }
        failureCount.set(0)
        open.set(false)
    }

    /** Request gagal → naikkan counter, buka breaker bila melewati threshold. */
    fun onFailure() {
        if (!WnrCoreConfig.circuitBreakerEnabled) return

        val count = failureCount.incrementAndGet()
        lastFailureTime.set(System.currentTimeMillis())
        log("❌ Kegagalan ke-$count dari threshold ${WnrCoreConfig.circuitBreakerThreshold}")

        if (count >= WnrCoreConfig.circuitBreakerThreshold && open.compareAndSet(false, true)) {
            log("🛑 CircuitBreaker AKTIF! Semua request diblokir ${WnrCoreConfig.circuitBreakerResetTimeMs}ms")
        }
    }

    /**
     * Jalankan [block] di bawah perlindungan circuit breaker.
     * Mengembalikan error langsung bila breaker sedang terbuka.
     */
    suspend fun <T> run(block: suspend () -> WnrResponse<T>): WnrResponse<T> {
        if (isOpen()) {
            log("🚫 CircuitBreaker: Request ditolak (cooldown aktif).")
            return WnrResponse.Error(CODE_OPEN, "CircuitBreaker aktif: request ditolak.")
        }

        val result = block()
        when (result) {
            is WnrResponse.Success -> onSuccess()
            // BUG 2.1.1: dulu SEMUA error dihitung, termasuk 400/401/404 (kesalahan
            // pemanggil). Akibatnya breaker bisa terbuka hanya karena input salah.
            is WnrResponse.Error -> if (RetryManager.isTransientFailure(result)) onFailure()
            WnrResponse.Loading -> Unit
        }
        return result
    }

    /** Aktifkan breaker secara manual (testing/devtools). */
    fun forceOpen() {
        open.set(true)
        lastFailureTime.set(System.currentTimeMillis())
        log("⚠️ CircuitBreaker diaktifkan manual (testing/devtools)")
    }

    /** Reset breaker ke kondisi normal. */
    fun forceReset() {
        open.set(false)
        failureCount.set(0)
        lastFailureTime.set(0L)
        log("🔄 CircuitBreaker di-reset manual.")
    }

    /** Status lengkap untuk debug/monitoring. */
    fun getStatus(): String {
        return if (isOpen()) {
            "🚧 STATUS: OPEN → blokir aktif (${System.currentTimeMillis() - lastFailureTime.get()}ms)"
        } else {
            "✅ STATUS: CLOSED → CircuitBreaker normal (gagal berturut: ${failureCount.get()})"
        }
    }

    /** Jumlah kegagalan berturut-turut saat ini. */
    fun failureCount(): Int = failureCount.get()

    /** Audit 2.3.1 (F-07): `silentMode` kini benar-benar mematikan output breaker. */
    private fun log(message: String) {
        if (WnrCoreConfig.silentMode) return
        if (WnrCoreConfig.circuitBreakerDebugLog) {
            println("🧠 [CircuitBreaker] $message")
        }
    }

    /** Kode error pseudo saat breaker menolak request. */
    const val CODE_OPEN = -999
}
