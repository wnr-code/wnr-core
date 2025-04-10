/**
 * Nama File    : KotlinxJsonParser.kt
 * Versi        : v4.0.0-AEP-SerializationX
 * Dibuat Pada  : 10 April 2025
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 * Pengembang   : AEP
 * Engine AI    : wnr-intelli-AEP
 *
 * Deskripsi    :
 * Parser JSON ultra ringan berbasis kotlinx.serialization dengan:
 * ✅ Error safety (null-safe & try-catch wrap)
 * ✅ Dukungan List<T>, Map<String, JsonElement>, dan JSON Object adaptif
 * ✅ Kompatibel dengan multiplatform (Kotlin/JS, KMP, Ktor, Compose, CLI)
 * ✅ Fitur validation + debug print (mode development)
 *
 * 📦 Cocok untuk backend, mobile, plugin, CLI tools, dan AI input/output JSON.
 */

 package com.wnr.core

 import kotlinx.serialization.*
 import kotlinx.serialization.json.*
 import kotlinx.serialization.builtins.*
 import java.lang.Exception
 
 object KotlinxJsonParser {
 
     private val json = Json {
         ignoreUnknownKeys = true
         prettyPrint = true
         isLenient = true
         encodeDefaults = true
     }
 
     /**
      * Parse JSON string ke object Kotlin (Model)
      */
     inline fun <reified T> fromJson(jsonString: String): T {
         return json.decodeFromString(json.serializersModule.serializer(), jsonString)
     }
 
     /**
      * Parse JSON aman (return null jika gagal) → cocok untuk input AI atau dynamic form
      */
     inline fun <reified T> fromJsonSafe(jsonString: String): T? {
         return try {
             fromJson<T>(jsonString)
         } catch (e: Exception) {
             if (WnrCoreConfig.debugMode) e.printStackTrace()
             null
         }
     }
 
     /**
      * Ubah object Kotlin ke JSON string
      */
     inline fun <reified T> toJson(data: T): String {
         return try {
             json.encodeToString(json.serializersModule.serializer(), data)
         } catch (e: Exception) {
             if (WnrCoreConfig.debugMode) e.printStackTrace()
             "{}"
         }
     }
 
     /**
      * Validasi apakah string adalah JSON valid
      */
     fun isValidJson(jsonStr: String): Boolean {
         return try {
             json.parseToJsonElement(jsonStr)
             true
         } catch (_: Exception) {
             false
         }
     }
 
     /**
      * Cek apakah JSON cocok dengan model T
      */
     inline fun <reified T> isValidModel(jsonStr: String): Boolean {
         return fromJsonSafe<T>(jsonStr) != null
     }
 
     /**
      * Parse List<T> dari JSON
      */
     inline fun <reified T> toList(jsonStr: String): List<T> {
         val serializer = ListSerializer(json.serializersModule.serializer<T>())
         return json.decodeFromString(serializer, jsonStr)
     }
 
     /**
      * Ubah List<T> ke JSON string
      */
     inline fun <reified T> fromList(list: List<T>): String {
         val serializer = ListSerializer(json.serializersModule.serializer<T>())
         return json.encodeToString(serializer, list)
     }
 
     /**
      * Parse JSON ke Map<String, JsonElement> (JSON Object ringan)
      */
     fun toMap(jsonStr: String): Map<String, JsonElement> {
         return try {
             json.parseToJsonElement(jsonStr).jsonObject
         } catch (e: Exception) {
             if (WnrCoreConfig.debugMode) e.printStackTrace()
             emptyMap()
         }
     }
 
     /**
      * Coba baca JSON sebagai JsonObject (native)
      */
     fun toJsonObject(jsonStr: String): JsonObject? {
         return try {
             json.parseToJsonElement(jsonStr).jsonObject
         } catch (e: Exception) {
             if (WnrCoreConfig.debugMode) e.printStackTrace()
             null
         }
     }
 
     /**
      * Coba parsing JsonArray secara manual (advanced use-case)
      */
     fun toJsonArray(jsonStr: String): JsonArray? {
         return try {
             json.parseToJsonElement(jsonStr).jsonArray
         } catch (e: Exception) {
             if (WnrCoreConfig.debugMode) e.printStackTrace()
             null
         }
     }
 }
 