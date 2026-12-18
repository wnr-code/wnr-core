/**
 * Nama File    : WnrBanner.kt
 * Versi        : v2.0.0
 * Dibuat Pada  : 10 April 2025
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 * Pengembang   : AEP
 *
 * Deskripsi    :
 * Menyediakan footer banner default untuk semua tool atau logger
 * berbasis WNR Core. Digunakan untuk identitas AI Engine dan platform.
 */

 package com.wnr.core

 object WnrBanner {
 
     fun printPoweredByBanner() {
         println(
             """
 ╔══════════════════════════════════════════════════════════════╗
 ║   ⚡ Powered by: wnr-intelli-AEP Engine                      ║
 ║   🧠 Mode: SmartScan AI Engine Runtime                       ║
 ║   🛠️  Kotlin 2.x · wnr-core ${WnrCoreConfig.VERSION}                  ║
 ║   🔗 https://github.com/wnr-code                             ║
 ╚══════════════════════════════════════════════════════════════╝
 """.trimIndent()
         )
     }
 }
 