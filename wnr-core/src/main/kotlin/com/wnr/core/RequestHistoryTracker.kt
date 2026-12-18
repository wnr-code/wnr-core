/**
 * Nama File    : RequestHistoryTracker.kt
 * Versi        : v2.1.1-AuditFix
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * Pelacak fingerprint request in-memory untuk deteksi duplikat.
 *
 * Catatan audit (2026-12):
 * - Dulu fingerprint disimpan selamanya: request GET yang sama tidak akan pernah
 *   bisa dikirim dua kali dalam satu sesi (bug fatal). Sekarang berbasis
 *   TTL/jendela waktu (`WnrCoreConfig.duplicateWindowMs`).
 * - `size()`/`getAll()` sekarang thread-safe.
 */

package com.wnr.core

object RequestHistoryTracker {

    private val lock = Any()

    /** fingerprint → waktu (epoch ms) terakhir dikirim */
    private val history = mutableMapOf<String, Long>()

    /** Tambahkan fingerprint (menggantikan timestamp lama bila ada). */
    fun add(fingerprint: String, now: Long = System.currentTimeMillis()) {
        synchronized(lock) {
            history[fingerprint] = now
            prune(now)
        }
        if (WnrCoreConfig.debugMode) Logger.log("📌 Fingerprint ditambahkan: $fingerprint")
    }

    /**
     * Apakah fingerprint sudah dikirim dalam jendela waktu `windowMs`.
     *
     * Audit 2.3.0 (D-02): dulu `prune()` hanya dipanggil di `add()`, jadi entri
     * kedaluwarsa tetap menumpuk (dan `size()` melaporkan angka palsu) selama
     * aplikasi hanya membaca. Sekarang pembersihan juga dilakukan di sini.
     */
    fun exists(
        fingerprint: String,
        windowMs: Long = WnrCoreConfig.duplicateWindowMs,
        now: Long = System.currentTimeMillis()
    ): Boolean = synchronized(lock) {
        prune(now)
        val last = history[fingerprint] ?: return false
        val isDuplicate = now - last <= windowMs
        if (WnrCoreConfig.debugMode && isDuplicate) Logger.log("⚠️ Duplikat terdeteksi: $fingerprint")
        isDuplicate
    }

    /** Hapus satu fingerprint (misal request gagal, harus bisa diulang). */
    fun remove(fingerprint: String) {
        synchronized(lock) { history.remove(fingerprint) }
    }

    /** Bersihkan semua histori (logout / ganti akun / reset session). */
    fun clear() {
        synchronized(lock) { history.clear() }
        if (WnrCoreConfig.debugMode) Logger.log("🧹 Semua fingerprint dibersihkan dari memori.")
    }

    /** Jumlah fingerprint yang masih tersimpan (entri kedaluwarsa sudah dibersihkan). */
    fun size(now: Long = System.currentTimeMillis()): Int = synchronized(lock) {
        prune(now)
        history.size
    }

    /** Snapshot fingerprint saat ini (entri kedaluwarsa sudah dibersihkan). */
    fun getAll(now: Long = System.currentTimeMillis()): Set<String> = synchronized(lock) {
        prune(now)
        history.keys.toSet()
    }

    fun printDebugLog() {
        if (!WnrCoreConfig.debugMode) return
        val all = getAll()
        Logger.log("🧠 Histori Fingerprint Saat Ini (${all.size} total):")
        all.forEachIndexed { i, f -> Logger.log("   ${i + 1}. $f") }
    }

    private fun prune(now: Long) {
        val window = WnrCoreConfig.duplicateWindowMs.coerceAtLeast(1L)
        val iterator = history.entries.iterator()
        while (iterator.hasNext()) {
            if (now - iterator.next().value > window) iterator.remove()
        }
    }
}
