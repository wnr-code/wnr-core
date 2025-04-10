/**
 * Nama File    : WnrLogReader.kt
 * Versi        : v2.0.0-TerminalViewX
 * Dibuat Pada  : 10 April 2025
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 * Pengembang   : AEP
 * Engine AI    : wnr-intelli-AEP
 *
 * Deskripsi    :
 * CLI tools untuk membaca log debug dari sistem WNR Core.
 * Mendukung pencarian log dengan kata kunci dan visualisasi terminal.
 *
 * 📦 Default log path : ~/wnr_debug_log.txt
 * 🔍 Argumen CLI:
 *      [0] path file log (opsional)
 *      [1] keyword filter (opsional)
 *
 * 📡 Kompatibel dengan sistem WNR Logger dan ValidationLogger.
 */

 package com.wnr.tools

 import com.wnr.core.WnrBanner
 import java.io.File
 
 fun main(args: Array<String>) {
     WnrBanner.printPoweredByBanner()
 
     val version = "v2.0.0-TerminalViewX"
     println("📖 WNR Log Reader $version\n")
 
     val defaultPath = "${System.getProperty("user.home")}/wnr_debug_log.txt"
     val logFilePath = args.getOrNull(0) ?: defaultPath
     val keyword = args.getOrNull(1)
 
     val file = File(logFilePath)
 
     if (!file.exists()) {
         println("❌ File log tidak ditemukan: $logFilePath")
         return
     }
 
     println("📁 Membaca log: $logFilePath")
     println("🔍 Filter     : ${keyword ?: "TANPA FILTER"}")
     println("───────────────────────────────────────────────")
 
     val lines = file.readLines()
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
 