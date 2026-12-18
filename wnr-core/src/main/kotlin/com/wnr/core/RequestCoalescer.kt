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

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class RequestCoalescer {

    private val mutex = Mutex()
    private val inFlight = mutableMapOf<String, CompletableDeferred<WnrResponse<String>>>()

    private val joinedCount = java.util.concurrent.atomic.AtomicLong()

    /**
     * Jalankan [block] untuk [key]. Bila ada pemanggil lain dengan key sama yang
     * masih berjalan, hasilnya dibagi (tidak ada request kedua).
     *
     * Klaim slot dilakukan **atomik** di dalam satu `withLock` (audit 2.1.1, C-01):
     * versi sebelumnya memeriksa lalu menyisipkan dalam dua kunci terpisah sehingga
     * dua pemanggil paralel bisa sama-sama menjadi "pemilik" dan request terkirim dua kali.
     */
    suspend fun execute(key: String, block: suspend () -> WnrResponse<String>): WnrResponse<String> {
        val (deferred, isOwner) = mutex.withLock {
            val running = inFlight[key]
            if (running != null) {
                running to false
            } else {
                CompletableDeferred<WnrResponse<String>>().also { inFlight[key] = it } to true
            }
        }

        // ---- Penumpang: berbagi hasil pemilik ----
        if (!isOwner) {
            joinedCount.incrementAndGet()
            return try {
                deferred.await()
            } catch (c: CancellationException) {
                // Pemilik dibatalkan (mis. layarnya ditutup). Jangan tulari pembatalan
                // ke pemanggil ini: kalau konteks kita masih aktif, laporkan sebagai Error.
                if (currentCoroutineContext().isActive) {
                    WnrResponse.Error(-1, "Request dibatalkan oleh pemanggil lain")
                } else {
                    throw c
                }
            }
        }

        // ---- Pemilik: jalankan sekali, bagikan hasilnya ----
        return try {
            val result = block()
            deferred.complete(result)
            result
        } catch (t: Throwable) {
            deferred.completeExceptionally(t)
            throw t
        } finally {
            // Hapus hanya bila slot masih milik kita (jangan hapus milik request lain).
            //
            // Audit 2.3.1 (F-01): `Mutex.lock()` bersifat cancellable. Bila coroutine
            // pemilik dibatalkan, pembersihan di `finally` dulu ikut melempar
            // CancellationException sehingga entri TIDAK PERNAH terhapus. Akibatnya
            // semua pemanggil berikutnya dengan key sama langsung menumpang deferred
            // yang sudah gagal — permanen, sampai proses mati.
            // `NonCancellable` memastikan pembersihan selalu berjalan.
            withContext(NonCancellable) {
                mutex.withLock { if (inFlight[key] === deferred) inFlight.remove(key) }
            }
        }
    }

    /** Benar bila ada request lain dengan [key] yang sedang berjalan (untuk monitoring). */
    suspend fun isInFlight(key: String): Boolean = mutex.withLock { inFlight.containsKey(key) }

    /** Jumlah pemanggil yang menumpang request milik pemanggil lain. */
    fun joinedRequests(): Long = joinedCount.get()

    /** Jumlah request yang sedang berjalan. */
    suspend fun size(): Int = mutex.withLock { inFlight.size }

}
