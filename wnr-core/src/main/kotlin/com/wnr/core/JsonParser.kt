/**
 * Nama File    : JsonParser.kt
 * Versi        : v3.0.0-GsonSupreme-AEP
 * Dibuat Pada  : 10 April 2025
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 * Pengembang   : AEP
 * Engine AI    : wnr-intelli-AEP
 *
 * Deskripsi    :
 * Utilitas JSON berbasis Gson modern dan lengkap.
 * - Support full: Model, List<T>, Map<String, Any>, dynamic binding
 * - Aman digunakan di semua layer (ViewModel, API, CLI)
 * - Termasuk safe mode, throw mode, dan cross-type conversion
 *
 * 📦 Kompatibel untuk:
 * Android Jetpack, Compose, CLI tools, plugin, hingga backend/CI pipeline.
 */

 package com.wnr.core

 import com.google.gson.Gson
 import com.google.gson.JsonSyntaxException
 import com.google.gson.reflect.TypeToken
 
 object JsonParser {
 
     private val gson = Gson()
 
     /**
      * Konversi dari JSON ke model Kotlin (versi throw)
      */
     inline fun <reified T> fromJson(json: String): T {
         return gson.fromJson(json, object : TypeToken<T>() {}.type)
     }
 
     /**
      * Parsing aman dari JSON ke model (null jika gagal)
      */
     inline fun <reified T> fromJsonSafe(json: String): T? {
         return try {
             fromJson<T>(json)
         } catch (e: Exception) {
             if (WnrCoreConfig.debugMode) e.printStackTrace()
             null
         }
     }
 
     /**
      * Konversi langsung dari Map → Model
      */
     inline fun <reified T> fromMap(map: Map<String, Any?>): T {
         return fromJson(toJson(map))
     }
 
     /**
      * Serialize objek Kotlin ke JSON string
      */
     fun toJson(data: Any?): String {
         return try {
             gson.toJson(data)
         } catch (e: Exception) {
             if (WnrCoreConfig.debugMode) e.printStackTrace()
             "{}"
         }
     }
 
     /**
      * Cek validitas JSON string (tanpa throw)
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
      * Validasi apakah JSON cocok untuk model T
      */
     inline fun <reified T> isValidModel(json: String): Boolean {
         return fromJsonSafe<T>(json) != null
     }
 
     /**
      * Parsing JSON ke List<T>
      */
     inline fun <reified T> toList(json: String): List<T> {
         return gson.fromJson(json, object : TypeToken<List<T>>() {}.type)
     }
 
     /**
      * Parsing JSON ke Map<String, Any>
      */
     fun toMap(json: String): Map<String, Any> {
         return try {
             gson.fromJson(json, object : TypeToken<Map<String, Any>>() {}.type)
         } catch (e: Exception) {
             if (WnrCoreConfig.debugMode) e.printStackTrace()
             emptyMap()
         }
     }
 
     /**
      * Serialize ulang List<Map> menjadi List<Model>
      */
     inline fun <reified T> fromList(list: List<Any?>): List<T> {
         return try {
             toList(toJson(list))
         } catch (e: Exception) {
             if (WnrCoreConfig.debugMode) e.printStackTrace()
             emptyList()
         }
     }
 
     /**
      * Konversi Map<String, Any> ke JSON string
      */
     fun fromMapToJson(map: Map<String, Any>): String {
         return toJson(map)
     }
 
     /**
      * Ubah object ke Map<String, Any> lewat serialize-then-deserialize
      */
     fun toMapFromModel(model: Any): Map<String, Any> {
         return toMap(toJson(model))
     }
 }
 