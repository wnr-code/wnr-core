/**
 * Nama File    : WnrMetrics.kt
 * Versi        : v1.0.0 (baru di wnr-core 2.0.0)
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * Metrik runtime ringan untuk memantau kesehatan API di aplikasi produksi
 * tanpa harus menambahkan library observability.
 *
 * Yang dicatat:
 * - jumlah request, sukses, gagal, dan retry
 * - durasi (rata-rata + p95 dari 512 sample terakhir)
 * - statistik per endpoint (method + path)
 * - status code yang paling sering muncul
 *
 * Semua operasi thread-safe dan overhead-nya kecil (tanpa alokasi list besar).
 *
 * Contoh:
 * ```
 * WnrMetrics.enabled = true
 * // ... lakukan request ...
 * val s = WnrMetrics.snapshot()
 * println("sukses=${s.success} gagal=${s.failure} p95=${s.p95DurationMs}ms")
 * println(s.endpoints["GET /users"])   // EndpointStats(...)
 * ```
 */

package com.wnr.core

import java.util.concurrent.atomic.AtomicLong

object WnrMetrics {

    /**
     * Aktifkan/matikan pencatatan. Default mati (tanpa overhead).
     *
     * Audit 2.3.1 (F-23): dulu ada DUA saklar — `WnrMetrics.enabled` dan
     * `WnrCoreConfig.enableMetrics`. Menyalakan yang satu (yang didokumentasikan
     * sebagai saklar utama) tidak berpengaruh karena `record()` hanya melihat
     * flag ini. Sekarang keduanya bekerja: metrik aktif bila salah satu menyala.
     */
    @Volatile
    var enabled: Boolean = false

    /** Ukuran ring buffer durasi untuk menghitung p95. */
    var sampleSize: Int = 512

    private val total = AtomicLong()
    private val success = AtomicLong()
    private val failure = AtomicLong()
    private val retries = AtomicLong()
    private val coalesced = AtomicLong()
    private val totalDurationMs = AtomicLong()

    private val lock = Any()
    private val durations = ArrayDeque<Long>()
    private val perEndpoint = mutableMapOf<String, MutableEndpointStats>()
    private val statusCodes = mutableMapOf<Int, Long>()

    /** Catat satu request yang selesai. */
    fun record(
        method: String,
        endpoint: String,
        code: Int,
        durationMs: Long,
        attempts: Int = 1,
        coalescedRequest: Boolean = false
    ) {
        if (!enabled && !WnrCoreConfig.enableMetrics) return

        total.incrementAndGet()
        totalDurationMs.addAndGet(durationMs)
        if (code in 200..299) success.incrementAndGet() else failure.incrementAndGet()
        if (attempts > 1) retries.addAndGet((attempts - 1).toLong())
        if (coalescedRequest) coalesced.incrementAndGet()

        synchronized(lock) {
            durations.addLast(durationMs)
            while (durations.size > sampleSize) durations.removeFirst()

            val key = "$method ${normalize(endpoint)}"
            val stats = perEndpoint.getOrPut(key) { MutableEndpointStats() }
            stats.count++
            stats.totalMs += durationMs
            if (code in 200..299) stats.success++ else stats.failure++
            if (durationMs > stats.maxMs) stats.maxMs = durationMs

            statusCodes[code] = (statusCodes[code] ?: 0L) + 1
        }
    }

    /** Snapshot metrik saat ini (aman dibaca kapan saja). */
    fun snapshot(): MetricsSnapshot = synchronized(lock) {
        val sorted = durations.sorted()
        MetricsSnapshot(
            totalRequests = total.get(),
            success = success.get(),
            failure = failure.get(),
            retries = retries.get(),
            coalescedRequests = coalesced.get(),
            averageDurationMs = if (total.get() == 0L) 0.0 else totalDurationMs.get().toDouble() / total.get(),
            p95DurationMs = percentile(sorted, 0.95),
            statusCodes = statusCodes.toMap(),
            endpoints = perEndpoint.mapValues { (_, s) ->
                EndpointStats(
                    count = s.count,
                    success = s.success,
                    failure = s.failure,
                    averageMs = if (s.count == 0L) 0.0 else s.totalMs.toDouble() / s.count,
                    maxMs = s.maxMs
                )
            }
        )
    }

    /** Reset semua metrik (misal setelah upload laporan). */
    fun reset() {
        synchronized(lock) {
            total.set(0); success.set(0); failure.set(0); retries.set(0); coalesced.set(0)
            totalDurationMs.set(0)
            durations.clear()
            perEndpoint.clear()
            statusCodes.clear()
        }
    }

    /** Ringkasan satu baris, cocok untuk log/dashboard. */
    fun summary(): String {
        val s = snapshot()
        return "WNR-METRICS total=${s.totalRequests} ok=${s.success} err=${s.failure} " +
            "retry=${s.retries} avg=${"%.1f".format(s.averageDurationMs)}ms p95=${s.p95DurationMs}ms"
    }

    private fun percentile(sorted: List<Long>, p: Double): Long {
        if (sorted.isEmpty()) return 0
        val rawIndex = kotlin.math.ceil((sorted.size - 1) * p).toInt()
        val index = rawIndex.coerceIn(0, sorted.size - 1)
        return sorted[index]
    }

    /** Ubah URL menjadi pola agar metrik tidak pecah per ID, misal /users/123 → /users/{id}. */
    internal fun normalize(endpoint: String): String {
        val path = endpoint.substringAfter("://", endpoint).substringAfter('/', "")
        val clean = if (endpoint.contains("://")) "/$path" else endpoint
        return clean
            .substringBefore('?')
            .split('/')
            .joinToString("/") { segment ->
                when {
                    segment.isEmpty() -> segment
                    segment.toLongOrNull() != null -> "{id}"
                    segment.matches(Regex("[0-9a-fA-F]{8}-[0-9a-fA-F-]{27,}")) -> "{uuid}"
                    else -> segment
                }
            }
            .ifBlank { "/" }
    }

    private class MutableEndpointStats {
        var count: Long = 0
        var success: Long = 0
        var failure: Long = 0
        var totalMs: Long = 0
        var maxMs: Long = 0
    }
}

/** Statistik satu endpoint. */
data class EndpointStats(
    val count: Long,
    val success: Long,
    val failure: Long,
    val averageMs: Double,
    val maxMs: Long
)

/** Snapshot metrik lengkap. */
data class MetricsSnapshot(
    val totalRequests: Long,
    val success: Long,
    val failure: Long,
    val retries: Long,
    val coalescedRequests: Long,
    val averageDurationMs: Double,
    val p95DurationMs: Long,
    val statusCodes: Map<Int, Long>,
    val endpoints: Map<String, EndpointStats>
) {
    val successRate: Double
        get() = if (totalRequests == 0L) 1.0 else success.toDouble() / totalRequests
}
