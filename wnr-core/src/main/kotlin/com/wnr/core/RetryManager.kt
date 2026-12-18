/**
 * Nama File    : RetryManager.kt
 * Versi        : v3.1.0-AuditFix
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 * Pengembang   : AEP
 *
 * Deskripsi    :
 * Pengelola retry otomatis dengan exponential backoff + jitter.
 *
 * Catatan audit (2026-12), BUG yang diperbaiki:
 * 1. Typo kelas `WnResponse` (harus `WnrResponse`) → library tidak bisa dikompilasi.
 * 2. Dulu SEMUA error di-retry, termasuk 400/401/403/404 yang tidak akan pernah
 *    berubah hasilnya (boros kuota & memperlambat UI). Sekarang error 4xx
 *    (kecuali 408 & 429) langsung dikembalikan.
 * 3. `WnrCoreConfig.enableRetry` kini benar-benar dihormati.
 * 4. Ditambah jitter agar banyak client tidak retry bersamaan (thundering herd).
 */

package com.wnr.core

import kotlinx.coroutines.delay
import kotlin.math.min
import kotlin.random.Random

/**
 * @param maxRetry jumlah total percobaan (bukan jumlah retry tambahan)
 * @param initialDelay jeda awal (ms)
 * @param backoffMultiplier pengali backoff
 * @param sourceTag tag untuk log
 * @param shouldRetry predikat penentu apakah sebuah hasil layak di-retry
 */
class RetryManager(
    private val maxRetry: Int = WnrCoreConfig.maxRetryCount,
    private val initialDelay: Long = WnrCoreConfig.retryInitialDelay,
    private val backoffMultiplier: Double = WnrCoreConfig.retryBackoffMultiplier,
    private val sourceTag: String = "Default",
    private val shouldRetry: (WnrResponse<*>) -> Boolean = ::isTransientFailure
) {

    /**
     * Eksekusi [block] dengan retry.
     *
     * Catatan: [block] sengaja diletakkan sebagai parameter TERAKHIR agar bisa
     * dipanggil dengan trailing lambda (`executeWithRetry { ... }`). Bila parameter
     * opsional diletakkan setelahnya, Kotlin gagal meng-infer tipe T.
     *
     * @param onFinalFailure handler opsional berisi jumlah percobaan yang sudah dilakukan
     */
    suspend fun <T> executeWithRetry(
        onFinalFailure: ((Int) -> Unit)? = null,
        block: suspend () -> WnrResponse<T>
    ): WnrResponse<T> {
        val attempts = maxRetry.coerceAtLeast(1)
        var attempt = 0
        var delayMs = initialDelay.coerceAtLeast(0L)
        var lastResult: WnrResponse<T>? = null

        while (attempt < attempts) {
            attempt++
            val result = block()
            lastResult = result

            if (result is WnrResponse.Success) {
                logSuccess(attempt)
                return result
            }

            val retryAllowed = attempt < attempts &&
                WnrCoreConfig.enableRetry &&
                shouldRetry(result)

            if (!retryAllowed) {
                if (attempt < attempts) {
                    logNoRetry(attempt, result)
                } else {
                    logFinalFailure(attempt)
                }
                onFinalFailure?.invoke(attempt)
                return result
            }

            // Bila server mengirim `Retry-After`, hormati saran itu (dibatasi MAX_DELAY_MS).
            val serverHint = (result as? WnrResponse.Error)?.retryAfterMs
            val wait = when {
                serverHint == null -> withJitter(delayMs)
                else -> serverHint.coerceIn(0L, MAX_DELAY_MS)
            }

            logRetry(attempt, wait, result)
            if (wait > 0) delay(wait)
            delayMs = calculateBackoff(delayMs)
        }

        return lastResult ?: WnrResponse.Error(-1, "Gagal setelah $attempts percobaan.")
    }

    /** Delay berikutnya, dibatasi 60 detik. */
    private fun calculateBackoff(currentDelay: Long): Long =
        min((currentDelay * backoffMultiplier).toLong(), MAX_DELAY_MS)

    /** Tambahkan jitter 0-20% agar tidak semua client retry di detik yang sama. */
    private fun withJitter(delayMs: Long): Long {
        if (delayMs <= 0L) return 0L
        val jitter = (delayMs * 0.2 * Random.nextDouble()).toLong()
        return delayMs + jitter
    }

    private fun logRetry(attempt: Int, delay: Long, result: WnrResponse<*>) {
        if (WnrCoreConfig.debugMode || WnrCoreConfig.enableLogging) {
            val message = (result as? WnrResponse.Error)?.message ?: "Unknown error"
            Logger.log("🔁 [$sourceTag] Percobaan #$attempt gagal → retry dalam ${delay}ms → $message")
        }
    }

    private fun logNoRetry(attempt: Int, result: WnrResponse<*>) {
        if (WnrCoreConfig.debugMode) {
            val code = (result as? WnrResponse.Error)?.code
            Logger.log("⏹️ [$sourceTag] Percobaan #$attempt gagal (kode $code) → tidak di-retry.")
        }
    }

    private fun logSuccess(attempt: Int) {
        if (WnrCoreConfig.enableLogging && attempt > 1) {
            Logger.log("✅ [$sourceTag] Sukses setelah percobaan ke-$attempt")
        }
    }

    private fun logFinalFailure(attempt: Int) {
        Logger.log("❌ [$sourceTag] Semua retry gagal setelah $attempt percobaan.")
    }

    companion object {
        private const val MAX_DELAY_MS = 60_000L

        /**
         * Baca header `Retry-After` sesuai RFC 7231:
         * - angka detik: `"120"` → 120_000 ms
         * - tanggal HTTP: `"Wed, 21 Oct 2015 07:28:00 GMT"` → selisih ke [nowMs]
         *
         * @return milidetik (>= 0) atau `null` bila header kosong/tidak valid
         */
        fun parseRetryAfter(value: String?, nowMs: Long = System.currentTimeMillis()): Long? {
            val raw = value?.trim().orEmpty()
            if (raw.isEmpty()) return null

            raw.toLongOrNull()?.let { seconds ->
                val clamped = seconds.coerceAtLeast(0L)
                // Audit 2.3.1 (F-19): `detik * 1000` bisa overflow (mis. header
                // "9223372036854775807") dan menghasilkan nilai negatif → retry tanpa jeda.
                return if (clamped > Long.MAX_VALUE / 1000L) Long.MAX_VALUE else clamped * 1000L
            }

            return try {
                val format = java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", java.util.Locale.US)
                format.timeZone = java.util.TimeZone.getTimeZone("GMT")
                val target = format.parse(raw)?.time ?: return null
                (target - nowMs).coerceAtLeast(0L)
            } catch (_: Exception) {
                null
            }
        }

        /** Error yang layak diulang: masalah jaringan, timeout, 408, 429, 5xx. */
        fun isTransientFailure(result: WnrResponse<*>): Boolean {
            if (result !is WnrResponse.Error) return false
            if (!WnrCoreConfig.retryOnlyTransientErrors) return true
            val code = result.code
            return code == -1 || code == 408 || code == 429 || code in 500..599
        }
    }
}
