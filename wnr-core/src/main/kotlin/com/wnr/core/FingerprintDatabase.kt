/**
 * Nama File    : FingerprintDatabase.kt
 * Versi        : v2.1.1-AuditFix
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * Penyimpanan fingerprint persisten berbasis file + cache memori.
 *
 * Catatan audit (2026-12):
 * - Format file sekarang `fingerprint<TAB>timestampMs` (baris lama tanpa timestamp
 *   tetap terbaca, dianggap sangat lama sehingga tidak memblokir request baru).
 * - Pengecekan duplikat memakai jendela waktu, sama seperti RequestHistoryTracker.
 * - Cache dibatasi (prune otomatis) agar file tidak tumbuh tanpa batas.
 */

package com.wnr.core

import java.io.File

object FingerprintDatabase {

    /** Batas entri di memori sekaligus (mencegah pertumbuhan tanpa batas). */
    internal const val MAX_ENTRIES = 2_000

    /** Path penyimpanan fingerprint (bisa diubah secara dinamis). */
    @Volatile
    var databasePath: String = System.getProperty("user.home") + "/fingerprint_db.txt"

    private val lock = Any()
    private val cache = mutableMapOf<String, Long>()
    private val whitelist = mutableSetOf<String>()

    init {
        loadFromFile()
    }

    fun addToWhitelist(vararg fingerprints: String) {
        synchronized(lock) {
            whitelist.addAll(fingerprints)
            if (WnrCoreConfig.debugMode) {
                Logger.log("🟡 Whitelist fingerprint ditambahkan: ${fingerprints.toList()}")
            }
        }
    }

    /** True jika fingerprint sudah dipakai dalam jendela waktu tertentu. */
    fun exists(
        fingerprint: String,
        windowMs: Long = WnrCoreConfig.duplicateWindowMs,
        now: Long = System.currentTimeMillis()
    ): Boolean = synchronized(lock) {
        if (fingerprint in whitelist) return false
        pruneLocked(now.coerceAtLeast(0L))
        val last = cache[fingerprint] ?: return false
        now - last <= windowMs
    }

    /**
     * Simpan fingerprint (tidak melakukan apa pun jika sudah ada / whitelist).
     *
     * Audit 2.3.1 (F-04): dokumen dulu menjanjikan "prune otomatis", tetapi tidak ada
     * pembersihan sama sekali — cache dan file tumbuh tanpa batas selamanya. Sekarang
     * entri yang lebih tua dari jendela duplikat dibuang, jumlah entri dibatasi, dan
     * file ditulis ulang (kompak) saat ada entri kedaluwarsa atau cache terlalu besar.
     */
    fun save(fingerprint: String, now: Long = System.currentTimeMillis()) {
        synchronized(lock) {
            if (fingerprint in whitelist) return
            cache[fingerprint] = now
            val pruned = pruneLocked(now.coerceAtLeast(0L))
            runCatching {
                if (pruned || cache.size > MAX_ENTRIES) {
                    compactFileLocked()   // tulis ulang: sudah memuat entri baru
                } else {
                    File(databasePath).appendText("$fingerprint\t$now\n")
                }
            }.onFailure {
                Logger.error("Gagal menyimpan fingerprint: ${it.message}")
            }
            if (WnrCoreConfig.debugMode) Logger.log("🧬 Fingerprint disimpan: $fingerprint")
        }
    }

    /**
     * Buang entri yang lebih tua dari jendela duplikat (entri seperti itu tidak akan
     * pernah memblokir request lagi) dan pangkas bila melebihi [MAX_ENTRIES].
     * @return true bila ada entri yang dibuang
     */
    private fun pruneLocked(now: Long): Boolean {
        val window = WnrCoreConfig.duplicateWindowMs.coerceAtLeast(1L)
        val before = cache.size
        cache.entries.removeAll { (_, ts) -> now - ts > window }

        if (cache.size > MAX_ENTRIES) {
            cache.entries
                .sortedBy { it.value }
                .take(cache.size - MAX_ENTRIES)
                .forEach { cache.remove(it.key) }
        }
        return cache.size != before
    }

    /** Tulis ulang file hanya berisi entri aktif (hindari file tumbuh selamanya). */
    private fun compactFileLocked() {
        runCatching {
            val target = File(databasePath)
            target.parentFile?.mkdirs()
            val temp = File(databasePath + ".tmp")
            temp.writeText(cache.entries.joinToString("") { (fp, ts) -> "$fp\t$ts\n" })
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
        }.onFailure {
            Logger.error("Gagal memadatkan fingerprint database: ${it.message}")
        }
    }

    /** Muat isi file ke cache. */
    private fun loadFromFile() {
        synchronized(lock) {
            cache.clear()
            val file = File(databasePath)
            if (!file.exists()) return

            file.useLines { lines ->
                lines.filter { it.isNotBlank() }.forEach { line ->
                    val parts = line.trim().split('\t')
                    val fp = parts[0]
                    val ts = parts.getOrNull(1)?.toLongOrNull() ?: 0L
                    cache[fp] = ts
                }
            }
            if (WnrCoreConfig.debugMode) {
                Logger.log("📂 Fingerprint diload dari file (${cache.size} items)")
            }
        }
    }

    /** Hapus semua fingerprint (file + cache). */
    fun clear() {
        synchronized(lock) {
            runCatching { File(databasePath).writeText("") }
            cache.clear()
            if (WnrCoreConfig.debugMode) Logger.log("🧹 Semua fingerprint dihapus dari sistem.")
        }
    }

    fun size(now: Long = System.currentTimeMillis()): Int = synchronized(lock) {
        pruneLocked(now)
        cache.size
    }

    fun all(): Set<String> = synchronized(lock) { cache.keys.toSet() }

    /** Ganti lokasi database (misal test/prod). */
    fun overridePath(path: String) {
        synchronized(lock) {
            databasePath = path
            loadFromFile()
            if (WnrCoreConfig.debugMode) Logger.log("📁 Path fingerprint database diganti: $databasePath")
        }
    }
}
