/**
 * Nama File    : RequestHistoryTracker.kt
 * Versi        : v2.0.0-LogXPlus
 * Dibuat Pada  : 10 April 2025
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 * Pengembang   : AEP
 * Engine AI    : wnr-intelli-AEP
 *
 * Deskripsi    :
 * Melacak fingerprint request yang pernah dikirim untuk deteksi duplikasi API.
 * Cocok untuk:
 * ✅ Anti spam & flood protection
 * ✅ Validasi request unik dalam session aktif
 * ✅ Debug tracing fingerprint untuk testing
 *
 * 🧠 Penyimpanan hanya di memori (runtime saja). Reset saat app dimulai ulang.
 * Untuk penyimpanan permanen gunakan: `FingerprintDatabase.kt`
 */

 package com.wnr.core

 object RequestHistoryTracker {
 
     /** Set fingerprint request yang pernah dikirim (in-memory, thread-safe) */
     @Volatile
     private var historySet: MutableSet<String> = mutableSetOf()
 
     /**
      * Tambahkan fingerprint ke histori jika belum ada.
      * Digunakan untuk menyimpan hash unik dari setiap request.
      *
      * @param fingerprint hash unik (method + url + param + body)
      */
     @Synchronized
     fun add(fingerprint: String) {
         val added = historySet.add(fingerprint)
         if (WnrCoreConfig.debugMode && added) {
             Logger.log("📌 Fingerprint ditambahkan: $fingerprint")
         }
     }
 
     /**
      * Cek apakah fingerprint sudah pernah dikirim.
      * Return true jika duplikat.
      */
     @Synchronized
     fun exists(fingerprint: String): Boolean {
         val isDup = fingerprint in historySet
         if (WnrCoreConfig.debugMode && isDup) {
             Logger.log("⚠️ Duplikat terdeteksi: $fingerprint")
         }
         return isDup
     }
 
     /**
      * Bersihkan semua histori fingerprint.
      * Gunakan saat logout, ganti akun, atau reset session.
      */
     @Synchronized
     fun clear() {
         historySet.clear()
         if (WnrCoreConfig.debugMode) {
             Logger.log("🧹 Semua fingerprint dibersihkan dari memori.")
         }
     }
 
     /**
      * Total jumlah fingerprint yang tercatat.
      */
     fun size(): Int = historySet.size
 
     /**
      * Ambil semua fingerprint saat ini (readonly)
      */
     fun getAll(): Set<String> = historySet.toSet()
 
     /**
      * Print histori fingerprint saat ini (jika debug aktif)
      */
     fun printDebugLog() {
         if (WnrCoreConfig.debugMode) {
             Logger.log("🧠 Histori Fingerprint Saat Ini (${size()} total):")
             getAll().forEachIndexed { i, f -> Logger.log("   ${i + 1}. $f") }
         }
     }
 }
 