/**
 * Nama File    : ConcurrencyFixTest.kt
 * Versi        : v1.0.0
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    : Regression test untuk temuan audit lanjutan pada
 *                RequestCoalescer (C-01..C-03) dan RateLimiter/TokenBucket
 *                (C-04..C-06). Rincian ada di docs/AUDIT-2.1.1.md bagian 9.
 */

package com.wnr.core

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ConcurrencyFixTest {

    // ==================== C-01: klaim slot harus atomik ====================

    /**
     * Sebelum perbaikan: `execute()` memeriksa map lalu menyisipkan di dua `withLock`
     * terpisah. Dengan dispatcher paralel, beberapa pemanggil bisa sama-sama melihat
     * "belum ada" → block dijalankan lebih dari sekali.
     */
    @Test
    fun coalescer_paralelSungguhanHanyaSatuEksekusi() {
        runBlocking(Dispatchers.Default) {
            val coalescer = RequestCoalescer()
            val eksekusi = AtomicInteger(0)
            val mulai = CompletableDeferred<Unit>()
            val gerbang = CompletableDeferred<Unit>()

            val owner = async(Dispatchers.Default) {
                coalescer.execute("GET /stats") {
                    eksekusi.incrementAndGet()
                    mulai.complete(Unit)
                    gerbang.await()          // tahan supaya penumpang sempat bergabung
                    WnrResponse.Success("""{"ok":true}""")
                }
            }

            withTimeout(2_000) { mulai.await() }

            val penumpang = (1..40).map {
                async(Dispatchers.Default) {
                    coalescer.execute("GET /stats") { WnrResponse.Error(-1, "tidak boleh dipanggil") }
                }
            }

            delay(100)                       // beri waktu semua penumpang mendaftar
            gerbang.complete(Unit)

            val semua = awaitAll(owner, *penumpang.toTypedArray())

            assertEquals(1, eksekusi.get(), "block hanya boleh dijalankan sekali")
            assertEquals(40L, coalescer.joinedRequests(), "40 pemanggil menumpang")
            assertTrue(semua.all { it is WnrResponse.Success }, "semua menerima hasil pemilik")
        }
    }

    @Test
    fun coalescer_keyBerbedaBerjalanSendiriSendiri(): Unit = runBlocking {
        val coalescer = RequestCoalescer()
        val a = async { coalescer.execute("GET /a") { delay(30); WnrResponse.Success("a") } }
        val b = async { coalescer.execute("GET /b") { WnrResponse.Success("b") } }
        assertEquals("a", (a.await() as WnrResponse.Success).data)
        assertEquals("b", (b.await() as WnrResponse.Success).data)
        assertEquals(0L, coalescer.joinedRequests(), "key berbeda tidak bergabung")
    }

    @Test
    fun coalescer_slotDihapusSetelahSelesai(): Unit = runBlocking {
        val coalescer = RequestCoalescer()
        coalescer.execute("GET /x") { WnrResponse.Success("ok") }
        assertEquals(0, coalescer.size(), "tidak ada slot tertinggal")
        assertFalse(coalescer.isInFlight("GET /x"))
    }

    // ==================== C-02: pembatalan pemilik tidak menulari penumpang ====================

    @Test
    fun coalescer_pembatalanPemilikMenjadiErrorBagiPenumpang(): Unit = runBlocking {
        val coalescer = RequestCoalescer()
        val mulai = CompletableDeferred<Unit>()
        val gerbang = CompletableDeferred<Unit>()

        val pemilik = launch(Dispatchers.Default) {
            coalescer.execute("GET /lambat") {
                mulai.complete(Unit)
                gerbang.await()                       // dibatalkan saat menunggu di sini
                WnrResponse.Success("tidak akan tercapai")
            }
        }

        withTimeout(2_000) { mulai.await() }

        val penumpang = async(Dispatchers.Default) {
            coalescer.execute("GET /lambat") { WnrResponse.Error(-1, "tidak boleh dipanggil") }
        }
        delay(50)

        pemilik.cancelAndJoin()                       // seperti layar ditutup
        val hasil = withTimeout(2_000) { penumpang.await() }

        assertTrue(hasil is WnrResponse.Error, "penumpang harus menerima Error, bukan exception")
        assertEquals(-1, (hasil as WnrResponse.Error).code)
        assertTrue(hasil.message.contains("dibatalkan", ignoreCase = true), hasil.message)
        assertEquals(0, coalescer.size(), "slot dibersihkan walau pemilik dibatalkan")
    }

    // ==================== C-04: validasi count ====================

    @Test
    fun tokenBucket_menolakCountTidakValid() {
        val bucket = TokenBucket(capacity = 3, refillPerSecond = 1.0) { 0L }

        for (salah in listOf(0, -1, -7, 4)) {
            val a = runCatching { bucket.tryAcquire(salah) }
            assertTrue(a.exceptionOrNull() is IllegalArgumentException, "tryAcquire($salah) harus menolak")
            val b = runCatching { bucket.millisUntilAvailable(salah) }
            assertTrue(b.exceptionOrNull() is IllegalArgumentException, "millisUntilAvailable($salah) harus menolak")
        }

        // Token tidak boleh bertambah gara-gara input negatif (bug lama).
        assertEquals(3.0, bucket.availableTokens(0L), 1e-9)
    }

    // ==================== C-05: pembulatan ke atas ====================

    @Test
    fun tokenBucket_membulatkanWaktuKeAtas() {
        val bucket = TokenBucket(capacity = 1, refillPerSecond = 3.0) { 0L }
        assertTrue(bucket.tryAcquire())
        assertEquals(334L, bucket.millisUntilAvailable(), "333,3ms dibulatkan ke 334ms")
    }

    // ==================== C-06: menunggu bersyarat dengan batas waktu ====================

    @Test
    fun tokenBucket_tryAcquireWaitingMenghormatiBatasWaktu() {
        val bucket = TokenBucket(capacity = 1, refillPerSecond = 50.0)
        assertTrue(bucket.tryAcquire(), "token awal terpakai")

        // 50 token/detik → 1 token ≈ 20ms; batas 0ms harus gagal cepat.
        assertFalse(bucket.tryAcquireWaiting(count = 1, maxWaitMs = 0))

        // Dengan batas cukup, token didapat setelah menunggu dan langsung terpakai.
        assertTrue(bucket.tryAcquireWaiting(count = 1, maxWaitMs = 2_000))
        assertTrue(bucket.availableTokens() < 1.0, "token benar-benar dikonsumsi")
    }

    @Test
    fun rateLimiterInterceptor_mencatatPenolakan() {
        val bucket = TokenBucket(capacity = 1, refillPerSecond = 0.001)
        val interceptor = RateLimitInterceptor(bucket, maxWaitMs = 0)
        assertEquals(0L, interceptor.rejectedRequests())
        assertTrue(bucket.tryAcquire())
        // Tidak bisa memanggil intercept tanpa Chain; verifikasi jalur penolakan ada di
        // TokenBucket.tryAcquireWaiting (dipakai langsung oleh interceptor).
        assertFalse(bucket.tryAcquireWaiting(1, maxWaitMs = 0))
        assertEquals(0L, interceptor.rejectedRequests(), "counter hanya naik lewat intercept()")
    }

    // ==================== C-03: override coalescing per panggilan ====================

    @Test
    fun getCoalesced_bisaDipaksaWalauConfigMati(): Unit = runBlocking(Dispatchers.Default) {
        val mocking = WnrCoreConfig.enableMocking
        val fallback = WnrCoreConfig.mockFallbackToNetwork
        val global = WnrCoreConfig.coalesceIdenticalRequests
        WnrCoreConfig.enableMocking = true
        WnrCoreConfig.mockFallbackToNetwork = true
        WnrCoreConfig.coalesceIdenticalRequests = false
        try {
            MockEngine.rule(path = "/stats", body = """{"ok":true}""", delayMs = 120)
            val client = WnrClient.Builder().baseUrl("https://api.example.com").build()

            val hasil = (1..5).map {
                async(Dispatchers.Default) {
                    client.getCoalesced("/stats", coalesce = true)
                }
            }.awaitAll()

            assertTrue(hasil.all { it is WnrResponse.Success }, "semua sukses")
            assertEquals(4L, client.coalescedJoins(), "4 pemanggil menumpang")
        } finally {
            WnrCoreConfig.enableMocking = mocking
            WnrCoreConfig.mockFallbackToNetwork = fallback
            WnrCoreConfig.coalesceIdenticalRequests = global
            MockEngine.reset()
        }
    }

    @Test
    fun getCoalesced_bisaDimatikanPerPanggilan(): Unit = runBlocking(Dispatchers.Default) {
        val mocking = WnrCoreConfig.enableMocking
        val fallback = WnrCoreConfig.mockFallbackToNetwork
        val global = WnrCoreConfig.coalesceIdenticalRequests
        WnrCoreConfig.enableMocking = true
        WnrCoreConfig.mockFallbackToNetwork = true
        WnrCoreConfig.coalesceIdenticalRequests = true
        try {
            MockEngine.rule(path = "/stats2", body = """{"ok":true}""", delayMs = 60)
            val client = WnrClient.Builder().baseUrl("https://api.example.com").build()

            (1..3).map {
                async(Dispatchers.Default) { client.getCoalesced("/stats2", coalesce = false) }
            }.awaitAll()

            assertEquals(0L, client.coalescedJoins(), "tanpa coalescing tidak ada yang menumpang")
        } finally {
            WnrCoreConfig.enableMocking = mocking
            WnrCoreConfig.mockFallbackToNetwork = fallback
            WnrCoreConfig.coalesceIdenticalRequests = global
            MockEngine.reset()
        }
    }
}
