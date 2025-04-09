/**
 * Nama File    : AiEnhancedProcessor.kt
 * Versi        : v2.0.0-AEP-ScannerX
 * Dibuat Pada  : 10 April 2025
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 * Pengembang   : AEP (https://wnr.app)
 * Engine AI    : wnr-intelli-AEP
 *
 * Deskripsi    :
 * Alat pemindai @AiEnhanced generasi baru dengan tiga mode pemrosesan:
 * - Mode Basic     : Menampilkan nama fungsi dan model AI
 * - Mode Detailed  : Menampilkan class, signature, dan deskripsi AI
 * - Mode Advanced  : Output JSON lengkap untuk CI/CD atau dashboard monitoring
 *
 * Cocok untuk integrasi pipeline test, dokumentasi, atau sistem AI tracing modern.
 */

 package com.wnr.tools

 import com.wnr.annotations.AiEnhanced
 import org.json.JSONArray
 import org.json.JSONObject
 import kotlin.reflect.full.findAnnotation
 import kotlin.reflect.jvm.kotlinFunction
 
 object AiEnhancedProcessor {
 
     enum class ScanMode { BASIC, DETAILED, ADVANCED }
 
     /**
      * Fungsi utama untuk menjalankan pemindaian.
      */
     fun scan(
         daftarClass: List<Class<*>>,
         mode: ScanMode = ScanMode.BASIC
     ) {
         println("🤖 Memulai scan anotasi @AiEnhanced dalam mode: $mode...\n")
 
         val hasilJson = JSONArray()
 
         daftarClass.forEach { cls ->
             val ditemukan = scanClass(cls)
             if (ditemukan.isNotEmpty()) {
                 when (mode) {
                     ScanMode.BASIC -> {
                         println("📦 Class: ${cls.name}")
                         ditemukan.forEach {
                             println("   🔹 Fungsi: ${it.methodName}() → Model: ${it.model}")
                         }
                     }
 
                     ScanMode.DETAILED -> {
                         println("📦 Class: ${cls.name}")
                         ditemukan.forEach {
                             println("   🔸 Nama Fungsi : ${it.methodName}")
                             println("   🔸 Model AI    : ${it.model}")
                             println("   🔸 Signature   : ${it.signature}")
                             println("   -----------------------------------")
                         }
                     }
 
                     ScanMode.ADVANCED -> {
                         val obj = JSONObject()
                         obj.put("class", cls.name)
                         obj.put("aiFunctions", JSONArray().apply {
                             ditemukan.forEach {
                                 put(
                                     JSONObject().apply {
                                         put("method", it.methodName)
                                         put("model", it.model)
                                         put("signature", it.signature)
                                     }
                                 )
                             }
                         })
                         hasilJson.put(obj)
                     }
                 }
             }
         }
 
         if (mode == ScanMode.ADVANCED) {
             println("📤 JSON Output:")
             println(hasilJson.toString(4))
         }
         
         com.wnr.core.WnrBanner.printPoweredByBanner()
         println("\n✅ Scan selesai.")
     }
 
     /**
      * Memindai class dan mengembalikan semua fungsi yang mengandung anotasi @AiEnhanced
      */
     private fun scanClass(cls: Class<*>): List<AiFunctionInfo> {
         val result = mutableListOf<AiFunctionInfo>()
 
         cls.methods.forEach { method ->
             val kotlinFunc = method.kotlinFunction
             val annotation = kotlinFunc?.findAnnotation<AiEnhanced>()
             if (annotation != null) {
                 result.add(
                     AiFunctionInfo(
                         methodName = method.name,
                         model = annotation.model,
                         signature = method.toGenericString()
                     )
                 )
             }
         }
 
         return result
     }
 
     data class AiFunctionInfo(
         val methodName: String,
         val model: String,
         val signature: String
     )
 }
 