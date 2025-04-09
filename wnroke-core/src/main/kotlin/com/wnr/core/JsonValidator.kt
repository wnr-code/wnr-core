/**
 * Nama File    : JsonValidator.kt
 * Versi        : v2.0.0-ValidatorSupreme-AEP
 * Dibuat Pada  : 10 April 2025
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 * Pengembang   : AEP
 * Engine AI    : wnr-intelli-AEP
 *
 * Deskripsi    :
 * Utilitas validasi JSON ke model Kotlin berbasis Gson.
 * Dirancang untuk:
 * ✅ Validasi struktur model saat runtime
 * ✅ Debug error parsing dengan laporan lengkap
 * ✅ Integrasi CI/CD, unit test, dan backend sanity check
 *
 * 📦 Dapat dipakai di backend, CLI tool, SDK, atau aplikasi mobile Android.
 */

 package com.wnr.core

 import com.google.gson.Gson
 import com.google.gson.JsonSyntaxException
 
 object JsonValidator {
 
     private val gson = Gson()
 
     /**
      * Mengecek apakah string adalah JSON valid secara umum.
      */
     fun isValidJson(json: String): Boolean {
         return try {
             gson.fromJson(json, Any::class.java)
             true
         } catch (_: Exception) {
             false
         }
     }
 
     /**
      * Mengecek apakah JSON cocok dengan model data class T.
      */
     inline fun <reified T> isValidModel(json: String): Boolean {
         return try {
             gson.fromJson(json, T::class.java)
             true
         } catch (_: Exception) {
             false
         }
     }
 
     /**
      * Validasi + laporan error (untuk debug / unit test)
      */
     inline fun <reified T> validateWithReport(json: String): List<String> {
         return try {
             gson.fromJson(json, T::class.java)
             emptyList()
         } catch (e: Exception) {
             listOf(
                 "❌ JSON tidak cocok dengan model: ${T::class.java.simpleName}",
                 "📄 Error: ${e.localizedMessage}"
             )
         }
     }
 
     /**
      * Validasi cepat + debug log otomatis jika mode debug aktif
      */
     inline fun <reified T> safeValidate(json: String): Boolean {
         return try {
             gson.fromJson(json, T::class.java)
             true
         } catch (e: Exception) {
             if (WnrCoreConfig.debugMode) {
                 println("⚠️ [JsonValidator] ${e.localizedMessage}")
             }
             false
         }
     }
 }
 