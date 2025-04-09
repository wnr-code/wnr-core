/**
 * Nama File    : RequestFingerprint.kt
 * Versi        : v2.0.0-FingerprintXtreme
 * Dibuat Pada  : 10 April 2025
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 * Pengembang   : AEP
 * Engine AI    : wnr-intelli-AEP
 *
 * Deskripsi    :
 * Pembuat fingerprint unik dari HTTP request secara cerdas dan fleksibel.
 * Gunakan untuk:
 * ✅ Deteksi duplikasi request
 * ✅ Audit / log permintaan sensitif
 * ✅ Proteksi replay & blind retry
 *
 * Fitur:
 * 🔐 Dukungan hash SHA-256 & HMAC (dengan kunci)
 * 🧠 Filter header yang akan diproses
 * 📦 Simpan fingerprint ke file log
 * ⚙️ Cocok untuk interceptor, circuit breaker, dan validator
 */

 package com.wnr.core

 import okhttp3.Request
 import okio.Buffer
 import java.io.File
 import java.security.MessageDigest
 import javax.crypto.Mac
 import javax.crypto.spec.SecretKeySpec
 
 object RequestFingerprint {
 
     /**
      * Generate fingerprint dari HTTP Request
      *
      * @param request Request yang ingin di-hash
      * @param includeHeaders Set header yang ingin disertakan (null = semua)
      * @param hmacKey Kunci HMAC opsional (gunakan untuk keamanan lebih tinggi)
      * @return String fingerprint unik
      */
     fun from(
         request: Request,
         includeHeaders: Set<String>? = null,
         hmacKey: String? = null
     ): String {
         val raw = buildRawData(request, includeHeaders)
         return if (hmacKey != null) hmacSha256(raw, hmacKey) else sha256(raw)
     }
 
     /**
      * Cek apakah dua request identik berdasarkan fingerprint
      */
     fun isSameRequest(
         req1: Request,
         req2: Request,
         includeHeaders: Set<String>? = null
     ): Boolean {
         return from(req1, includeHeaders) == from(req2, includeHeaders)
     }
 
     /**
      * Simpan fingerprint ke file log (untuk debug/audit)
      */
     fun saveFingerprintToLog(
         fingerprint: String,
         tag: String = "REQUEST",
         fileName: String = System.getProperty("user.home") + "/wnr_fingerprint.log"
     ) {
         val log = "[${tag.uppercase()}] 🧬 $fingerprint\n"
         File(fileName).appendText(log)
     }
 
     /**
      * Internal: menyusun string mentah dari request
      */
     private fun buildRawData(
         request: Request,
         includeHeaders: Set<String>? = null
     ): String {
         return buildString {
             append("URL:${request.url}\n")
             append("METHOD:${request.method}\n")
 
             request.headers.forEach { (key, value) ->
                 if (includeHeaders == null || key in includeHeaders) {
                     append("HEADER:$key:$value\n")
                 }
             }
 
             request.body?.let {
                 try {
                     val buffer = Buffer()
                     it.writeTo(buffer)
                     append("BODY:${buffer.readUtf8()}")
                 } catch (_: Exception) {
                     append("BODY:<unreadable>")
                 }
             }
         }
     }
 
     /**
      * SHA-256 hash (tanpa kunci)
      */
     private fun sha256(input: String): String {
         return MessageDigest.getInstance("SHA-256")
             .digest(input.toByteArray())
             .joinToString("") { "%02x".format(it) }
     }
 
     /**
      * HMAC-SHA256 hash (dengan kunci rahasia)
      */
     private fun hmacSha256(input: String, key: String): String {
         val secret = SecretKeySpec(key.toByteArray(), "HmacSHA256")
         val mac = Mac.getInstance("HmacSHA256")
         mac.init(secret)
         return mac.doFinal(input.toByteArray())
             .joinToString("") { "%02x".format(it) }
     }
 }
 