/**
 * Nama File    : WnrLogReader.kt
 * Versi        : v2.1.1-AuditFix
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 * Pengembang   : AEP
 *
 * Deskripsi    :
 * CLI pembaca log debug WNR Core.
 *
 * Catatan audit (2026-12):
 * - Dulu ada DUA `fun main` top-level di package `com.wnr.tools` (file ini dan
 *   WnrModelGenCli.kt) → "conflicting overloads", library tidak bisa dikompilasi.
 *   Sekarang tiap CLI adalah `object` dengan `@JvmStatic fun main`.
 *
 * Pemakaian: `wnr-log-reader [pathLog] [keyword]`
 */

package com.wnr.tools

import com.wnr.core.WnrBanner
import java.io.File

object WnrLogReader {

    private const val VERSION = "v2.1.1"

    @JvmStatic
    fun main(args: Array<String>) {
        WnrBanner.printPoweredByBanner()
        println("📖 WNR Log Reader $VERSION\n")

        val defaultPath = "${System.getProperty("user.home")}/wnr_debug_log.txt"
        val logFilePath = args.getOrNull(0) ?: defaultPath
        val keyword = args.getOrNull(1)

        val file = File(logFilePath)
        if (!file.exists()) {
            println("❌ File log tidak ditemukan: $logFilePath")
            return
        }

        println("📁 Membaca log: ${file.absolutePath}")
        println("🔍 Filter     : ${keyword ?: "TANPA FILTER"}")
        println("───────────────────────────────────────────────")

        val lines = runCatching { file.readLines() }.getOrElse {
            println("❌ Gagal membaca log: ${it.message}")
            return
        }

        val filtered = keyword?.let { key ->
            lines.filter { it.contains(key, ignoreCase = true) }
        } ?: lines

        if (filtered.isEmpty()) {
            println("⚠️  Tidak ada baris yang cocok dengan filter.")
        } else {
            filtered.forEachIndexed { index, line ->
                println("${"%04d".format(index + 1)} | $line")
            }
        }

        println("\n✅ Selesai. Total baris ditampilkan: ${filtered.size}")
    }
}
