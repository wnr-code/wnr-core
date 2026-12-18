/**
 * Nama File    : RequestCoalescer.kt
 * Versi        : v1.0.0 (baru di wnr-core 2.0.0)
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * Menggabungkan request identik yang berjalan BERSAMAAN menjadi satu panggilan
 * jaringan saja. Sangat berguna ketika beberapa ViewModel / widget meminta data
 * yang sama pada waktu yang hampir bersamaan (misalnya saat layar dibuka ulang).
 *
 * Contoh:
 * ```
 * // 10 pemanggil bersamaan → hanya 1 request HTTP
 * val result = client.getCoalesced("/profile")
 * ```
 *
 * Request yang datang setelah request sebelumnya selesai akan tetap memanggil
 * jaringan lagi (bukan cache) — cache HTTP ditangani terpisah oleh OkHttp Cache.
 */

package com.wnr.core

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class RequestCoalescer {

    private val mutex = Mutex()
    private val inFlight = mutableMapOf<String, CompletableDeferred<WnrResponse<String>>>()

    private val joinedCount = java.util.concurrent.atomic.AtomicLong()

    /**
     * Jalankan [block] untuk [key]. Bila ada pemanggil lain dengan key sama yang
     * masih berjalan, hasilnya dibagi (tidak ada request kedua).
     */
    suspend fun execute(key: String, block: suspend () -> WnrResponse<String>): WnrResponse<String> {
        val existing = mutex.withLock { inFlight[key] }
        if (existing != null) {
            joinedCount.incrementAndGet()
            return existing.await()
        }

        val deferred = CompletableDeferred<WnrResponse<String>>()
        mutex.withLock { inFlight[key] = deferred }

        return try {
            val result = block()
            deferred.complete(result)
            result
        } catch (t: Throwable) {
            deferred.completeExceptionally(t)
            throw t
        } finally {
            mutex.withLock { inFlight.remove(key) }
        }
    }

    /** Jumlah pemanggil yang menumpang request milik pemanggil lain. */
    fun joinedRequests(): Long = joinedCount.get()

    /** Jumlah request yang sedang berjalan. */
    suspend fun size(): Int = mutex.withLock { inFlight.size }

    fun clear() {
        inFlight.clear()
    }
}
