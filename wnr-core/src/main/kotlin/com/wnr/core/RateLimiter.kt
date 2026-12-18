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
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.ceil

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

    /**
     * Ambil [count] token bila tersedia.
     *
     * `count` harus 1..[capacity]: nilai negatif dulu justru **menambah** token
     * (audit 2.1.1, C-04), dan nilai di atas kapasitas tidak akan pernah terpenuhi.
     */
    fun tryAcquire(count: Int = 1, now: Long = clock()): Boolean {
        requireValidCount(count)
        return tryAcquireInternal(count, now)
    }

    private fun requireValidCount(count: Int) {
        require(count in 1..capacity) {
            "count harus 1..$capacity (diberikan $count)"
        }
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
        requireValidCount(count)
        return millisUntilAvailableInternal(count, now)
    }

    private fun millisUntilAvailableInternal(count: Int, now: Long): Long = synchronized(lock) {
        refill(now)
        if (tokens >= count) return 0L
        val missing = count - tokens
        // ceil, bukan truncate: 1 token pada 3/detik = 333,3ms → tunggu 334ms,
        // supaya tidak bangun terlalu cepat lalu tidur lagi (audit 2.1.1, C-05).
        ceil((missing / refillPerSecond) * 1000.0).toLong().coerceAtLeast(1L)
    }

    /** Ambil token sambil menunggu tanpa batas (blocking). */
    fun acquire(count: Int = 1) {
        requireValidCount(count)
        while (!tryAcquire(count)) {
            Thread.sleep(millisUntilAvailable(count))
        }
    }

    /**
     * Tunggu token maksimal [maxWaitMs] milidetik.
     *
     * @return `true` bila token didapat, `false` bila batas waktu habis (tidak ada token diambil).
     */
    fun tryAcquireWaiting(count: Int = 1, maxWaitMs: Long = 5_000L): Boolean {
        requireValidCount(count)
        require(maxWaitMs >= 0) { "maxWaitMs tidak boleh negatif" }
        val deadline = clock() + maxWaitMs
        while (true) {
            if (tryAcquire(count)) return true
            val wait = millisUntilAvailable(count)
            // +1ms toleransi pembulatan agar tidak menolak tepat di batas.
            if (clock() + wait > deadline + 1) return false
            Thread.sleep(wait)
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
 *
 * Catatan: `intercept` bersifat **blocking** (kontrak OkHttp). Bila dipakai dari
 * `Dispatchers.Main`, jalankan request lewat `withContext(Dispatchers.IO)`.
 */
class RateLimitInterceptor(
    private val bucket: TokenBucket,
    private val maxWaitMs: Long = 5_000L
) : Interceptor {

    private val rejected = AtomicLong()

    /** Jumlah request yang ditolak karena batas tunggu habis. */
    fun rejectedRequests(): Long = rejected.get()

    override fun intercept(chain: Interceptor.Chain): Response {
        if (WnrCoreConfig.debugMode) {
            val wait = bucket.millisUntilAvailable()
            if (wait > 0) Logger.log("🐢 RateLimit: menunggu ${wait}ms")
        }

        // Audit 2.1.1 (C-06): dulu token diambil dengan `tryAcquire()` tanpa memeriksa
        // hasilnya — bila thread lain menyerobot token saat tidur, request tetap lolos
        // dan batas laju terlampaui. Sekarang menunggu secara bersyarat + batas waktu.
        if (!bucket.tryAcquireWaiting(count = 1, maxWaitMs = maxWaitMs)) {
            rejected.incrementAndGet()
            val need = bucket.millisUntilAvailable()
            throw IOException("Rate limit terlampaui: perlu menunggu ${need}ms (batas ${maxWaitMs}ms).")
        }
        return chain.proceed(chain.request())
    }
}
