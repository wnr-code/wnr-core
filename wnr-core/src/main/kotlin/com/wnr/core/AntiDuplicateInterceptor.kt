/**
 * Nama File    : AntiDuplicateInterceptor.kt
 * Versi        : v3.0.0-FingerprintShieldX
 * Dibuat Pada  : 10 April 2025
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 * Pengembang   : AEP
 * Engine AI    : wnr-intelli-AEP
 *
 * Deskripsi    :
 * Interceptor anti-spam & anti-duplikat berbasis fingerprint request unik.
 * Berguna untuk:
 * ✅ Prevent brute-force & spam submit
 * ✅ Hindari double-click pada UI
 * ✅ Integrasi aman dengan CircuitBreaker
 * ✅ Mode runtime-only atau persistent tracking
 *
 * Fitur:
 * 🔒 Auto-block duplikasi dengan logging pintar
 * ⚙️ Config-aware: mengikuti WnrCoreConfig
 * 🧠 Bisa digunakan di Debug, Production, dan CI Mode
 */

 package com.wnr.core

 import okhttp3.Interceptor
 import okhttp3.Response
 import java.io.IOException
 
 class AntiDuplicateInterceptor(
     private val usePersistent: Boolean = false
 ) : Interceptor {
 
     override fun intercept(chain: Interceptor.Chain): Response {
         val request = chain.request()
         val fingerprint = RequestFingerprint.from(request)
 
         // === 1. Cek apakah fingerprint sudah pernah dikirim ===
         val isDuplicate = if (usePersistent) {
             FingerprintDatabase.exists(fingerprint)
         } else {
             RequestHistoryTracker.exists(fingerprint)
         }
 
         if (isDuplicate) {
             if (WnrCoreConfig.debugMode || WnrCoreConfig.enableLogging) {
                 Logger.log("🛑 [DUPLICATE BLOCKED] Request fingerprint sudah ada: $fingerprint")
             }
 
             throw IOException("🚫 Request diblokir (duplikat): $fingerprint")
         }
 
         // === 2. Simpan fingerprint untuk tracking selanjutnya ===
         if (usePersistent) {
             FingerprintDatabase.save(fingerprint)
         } else {
             RequestHistoryTracker.add(fingerprint)
         }
 
         if (WnrCoreConfig.debugMode) {
             Logger.log("✅ [PASSED] Request diteruskan: $fingerprint")
         }
 
         // === 3. Lanjutkan request ===
         return chain.proceed(request)
     }
 }
 