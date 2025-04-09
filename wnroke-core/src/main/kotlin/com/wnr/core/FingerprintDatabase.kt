/**
 * Nama File    : FingerprintDatabase.kt
 * Versi        : v2.0.0-FPGuardX
 * Dibuat Pada  : 10 April 2025
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 * Pengembang   : AEP
 * Dibantu oleh : Intelligent AI Development Supreme vAI
 *
 * Deskripsi    :
 * Manajemen fingerprint request berbasis file dan cache memori.
 * Digunakan untuk:
 * ✅ Deteksi duplikat request (anti spam / brute)
 * ✅ Audit sistem dan tracing fingerprint API
 * ✅ Proteksi CI/CD tracking dan integrasi anti-blind-retry
 *
 * Fitur Baru:
 * - Dukungan whitelist fingerprint → lewati validasi
 * - Logging pintar berdasarkan WnrCoreConfig
 * - Override path via environment / config
 * - Thread-safe & cache-aware untuk performa maksimal
 */

 package com.wnr.core

 import java.io.File
 
 object FingerprintDatabase {
 
     /** Path penyimpanan fingerprint default (bisa diubah secara dinamis) */
     var databasePath: String = System.getProperty("user.home") + "/fingerprint_db.txt"
 
     /** Cache in-memory untuk akses cepat */
     private val cache = mutableSetOf<String>()
 
     /** Daftar fingerprint yang diabaikan (tidak akan disimpan atau dicek) */
     private val whitelist = mutableSetOf<String>()
 
     /** Lock untuk sinkronisasi thread */
     private val lock = Any()
 
     init {
         loadFromFile()
     }
 
     /**
      * Tambahkan whitelist fingerprint agar tidak dicek/diblokir
      */
     fun addToWhitelist(vararg fingerprints: String) {
         synchronized(lock) {
             whitelist.addAll(fingerprints)
             if (WnrCoreConfig.debugMode) {
                 println("🟡 Whitelist fingerprint ditambahkan: ${fingerprints.toList()}")
             }
         }
     }
 
     /**
      * Cek apakah fingerprint sudah ada, dengan mempertimbangkan whitelist
      */
     fun exists(fingerprint: String): Boolean {
         synchronized(lock) {
             if (fingerprint in whitelist) return false
             return cache.contains(fingerprint)
         }
     }
 
     /**
      * Simpan fingerprint ke file jika belum ada dan bukan whitelist
      */
     fun save(fingerprint: String) {
         synchronized(lock) {
             if (fingerprint in whitelist || cache.contains(fingerprint)) return
             File(databasePath).appendText("$fingerprint\n")
             cache.add(fingerprint)
 
             if (WnrCoreConfig.debugMode) {
                 println("🧬 Fingerprint disimpan: $fingerprint")
             }
         }
     }
 
     /**
      * Memuat isi database fingerprint ke cache memori
      */
     private fun loadFromFile() {
         synchronized(lock) {
             val file = File(databasePath)
             if (!file.exists()) return
             val lines = file.readLines().filter { it.isNotBlank() }
             cache.addAll(lines)
 
             if (WnrCoreConfig.debugMode) {
                 println("📂 Fingerprint diload dari file (${lines.size} items)")
             }
         }
     }
 
     /**
      * Reset semua fingerprint dari file & cache
      */
     fun clear() {
         synchronized(lock) {
             File(databasePath).writeText("")
             cache.clear()
 
             if (WnrCoreConfig.debugMode) {
                 println("🧹 Semua fingerprint dihapus dari sistem.")
             }
         }
     }
 
     /**
      * Ambil jumlah total fingerprint tersimpan
      */
     fun size(): Int = synchronized(lock) { cache.size }
 
     /**
      * Ambil semua fingerprint dalam bentuk set read-only
      */
     fun all(): Set<String> = synchronized(lock) { cache.toSet() }
 
     /**
      * Ganti lokasi database secara manual (misal: environment test/prod)
      */
     fun overridePath(path: String) {
         synchronized(lock) {
             databasePath = path
             cache.clear()
             loadFromFile()
             if (WnrCoreConfig.debugMode) {
                 println("📁 Path fingerprint database diganti: $databasePath")
             }
         }
     }
 }
 