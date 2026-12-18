/**
 * Nama File    : RateLimiter.kt
 * Versi        : v1.0.0 (baru di wnr-core 2.0.0)
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * Pembatas laju request (token bucket) untuk melindungi server dari banjir request
 * dari aplikasi Anda sendiri — misalnya saat user menekan tombol berulang atau
 * saat melakukan sinkronisasi massal.
 *
 * Contoh:
 * ```
 * // maksimal 5 request per detik, burst 5
 * val limiter = TokenBucket(capacity = 5, refillPerSecond = 5.0)
 * val client = WnrClient.Builder()
 *     .baseUrl("https://api.example.com")
 *     .addInterceptor(RateLimitInterceptor(limiter))
 *     .build()
 * ```
 *
 * `TokenBucket` bisa diuji deterministik karena waktu (clock) bisa di-inject.
 */

package com.wnr.core

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/**
 * Token bucket thread-safe.
 *
 * @param capacity jumlah token maksimum (burst)
 * @param refillPerSecond kecepatan pengisian ulang token per detik
 * @param clock sumber waktu (ms) — bisa diganti untuk unit test
 */
class TokenBucket(
    private val capacity: Int,
    private val refillPerSecond: Double,
    private val clock: () -> Long = System::currentTimeMillis
) {
    init {
        require(capacity > 0) { "capacity harus > 0" }
        require(refillPerSecond > 0) { "refillPerSecond harus > 0" }
    }

    private val lock = Any()
    private var tokens: Double = capacity.toDouble()
    private var lastRefill: Long = clock()

    /** Ambil [count] token bila tersedia. */
    fun tryAcquire(count: Int = 1, now: Long = clock()): Boolean {
        require(count <= capacity) { "count ($count) melebihi capacity ($capacity) — token tidak akan pernah tersedia" }
        return tryAcquireInternal(count, now)
    }

    private fun tryAcquireInternal(count: Int, now: Long): Boolean = synchronized(lock) {
        refill(now)
        if (tokens >= count) {
            tokens -= count
            true
        } else {
            false
        }
    }

    /**
     * Berapa milidetik harus menunggu sampai [count] token tersedia.
     * 0 berarti boleh langsung jalan.
     */
    fun millisUntilAvailable(count: Int = 1, now: Long = clock()): Long {
        require(count <= capacity) { "count ($count) melebihi capacity ($capacity)" }
        return millisUntilAvailableInternal(count, now)
    }

    private fun millisUntilAvailableInternal(count: Int, now: Long): Long = synchronized(lock) {
        refill(now)
        if (tokens >= count) return 0L
        val missing = count - tokens
        ((missing / refillPerSecond) * 1000.0).toLong().coerceAtLeast(1L)
    }

    /** Ambil token sambil menunggu (blocking). */
    fun acquire(count: Int = 1) {
        while (true) {
            if (tryAcquire(count)) return
            val wait = millisUntilAvailable(count)
            if (wait > 0) Thread.sleep(wait)
        }
    }

    /** Sisa token saat ini (untuk monitoring). */
    fun availableTokens(now: Long = clock()): Double = synchronized(lock) {
        refill(now)
        tokens
    }

    private fun refill(now: Long) {
        val elapsed = now - lastRefill
        if (elapsed <= 0) return
        lastRefill = now
        tokens = (tokens + (elapsed / 1000.0) * refillPerSecond).coerceAtMost(capacity.toDouble())
    }
}

/**
 * Interceptor OkHttp yang menunggu sampai token tersedia.
 * Bila penantian melebihi [maxWaitMs], request digagalkan dengan `IOException`
 * supaya UI tidak menggantung terlalu lama.
 */
class RateLimitInterceptor(
    private val bucket: TokenBucket,
    private val maxWaitMs: Long = 5_000L
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val wait = bucket.millisUntilAvailable()
        if (wait > maxWaitMs) {
            throw IOException("Rate limit terlampaui: perlu menunggu ${wait}ms (batas ${maxWaitMs}ms).")
        }
        if (wait > 0) {
            if (WnrCoreConfig.debugMode) Logger.log("🐢 RateLimit: menunggu ${wait}ms")
            Thread.sleep(wait)
        }
        bucket.tryAcquire()
        return chain.proceed(chain.request())
    }
}
