/**
 * Nama File    : RecursiveModelGenerator.kt
 * Dibuat Pada  : 08 April 2025
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 * Dibantu oleh : Intelligent AI Development
 *
 * Deskripsi    :
 * Generator otomatis untuk membuat data class Kotlin dari JSON string,
 * termasuk nested model & list. Hasil disimpan dalam beberapa file (.kt).
 * Cocok untuk keperluan rapid prototyping, CI tool, atau dev helper offline.
 *
 * Fitur:
 * ✅ Nested model dideteksi otomatis
 * ✅ Isi array diproses menjadi List<GeneratedModel>
 * ✅ Penamaan properti dan model otomatis diformat
 * ✅ Setiap model disimpan sebagai file Kotlin terpisah
 *
 * Dukungan     : https://trakteer.id/anichinapk/tip?open=true
 * Situs Utama  : https://wnr.app
 */

 package com.wnr.core

 import com.google.gson.JsonElement
 import com.google.gson.JsonObject
 import com.google.gson.JsonParser
 import java.io.File
 import java.util.Locale
 
 object RecursiveModelGenerator {
 
     private val createdModels = mutableSetOf<String>()
 
     /**
      * Fungsi utama untuk menghasilkan model dari JSON string.
      * @param json JSON string yang berisi data
      * @param rootName Nama class utama yang akan dihasilkan
      * @param outputDir Lokasi folder untuk menyimpan file model Kotlin
      */
     fun generateAll(json: String, rootName: String = "RootModel", outputDir: String) {
         createdModels.clear()
         val element = JsonParser.parseString(json)
 
         File(outputDir).apply {
             if (!exists()) mkdirs()
         }
 
         if (element.isJsonObject) {
             generateModelRecursive(element.asJsonObject, rootName, outputDir)
         }
     }
 
     /**
      * Fungsi rekursif untuk menghasilkan file model dari JsonObject
      */
     private fun generateModelRecursive(jsonObject: JsonObject, modelName: String, outputDir: String) {
         // Cek apakah model sudah dibuat
         if (createdModels.contains(modelName)) return
         createdModels.add(modelName)
 
         val builder = StringBuilder()
         builder.appendLine("data class $modelName(")
 
         val props = mutableListOf<String>()
         jsonObject.entrySet().forEach { (key, value) ->
             val safeKey = sanitizeKey(key)
             val type = inferType(value, key, outputDir)
             props.add("    val $safeKey: $type")
         }
 
         builder.appendLine(props.joinToString(",\n"))
         builder.appendLine(")")
 
         // Simpan file model yang dihasilkan
         File("$outputDir/$modelName.kt").writeText(builder.toString())
 
         // Rekursif untuk nested model
         jsonObject.entrySet().forEach { (key, value) ->
             if (value.isJsonObject) {
                 val nestedModel = key.toCamelClass()
                 generateModelRecursive(value.asJsonObject, nestedModel, outputDir)
             }
 
             if (value.isJsonArray) {
                 val array = value.asJsonArray
                 if (array.size() > 0 && array.first().isJsonObject) {
                     val itemName = key.toCamelClass(singular = true)
                     generateModelRecursive(array.first().asJsonObject, itemName, outputDir)
                 }
             }
         }
     }
 
     /**
      * Menentukan tipe data dari elemen JSON (primitive, object, array)
      * dan memicu recursive call jika ditemukan objek bersarang
      */
     private fun inferType(value: JsonElement, fieldName: String, outputDir: String): String {
         return when {
             value.isJsonPrimitive -> {
                 val p = value.asJsonPrimitive
                 when {
                     p.isBoolean -> "Boolean"
                     p.isNumber -> if (p.asString.contains(".")) "Double" else "Int"
                     p.isString -> "String"
                     else -> "String"
                 }
             }
 
             value.isJsonObject -> {
                 val nestedModel = fieldName.toCamelClass()
                 generateModelRecursive(value.asJsonObject, nestedModel, outputDir)
                 nestedModel
             }
 
             value.isJsonArray -> {
                 val array = value.asJsonArray
                 val first = array.firstOrNull()
                 if (first?.isJsonObject == true) {
                     "List<${fieldName.toCamelClass(singular = true)}}"
                 } else {
                     "List<${inferType(first ?: JsonPrimitive(""), fieldName, outputDir)}>"
                 }
             }
 
             else -> "Any"
         }
     }
 
     /**
      * Membersihkan nama properti agar valid untuk Kotlin
      */
     private fun sanitizeKey(key: String): String {
         return key.replace(" ", "_")
             .replace("-", "_")
             .replace(Regex("[^A-Za-z0-9_]"), "_")
             .let {
                 if (it.firstOrNull()?.isDigit() == true) "_$it" else it
             }
     }
 
     /**
      * Mengubah nama menjadi CamelCase untuk nama model
      * Contoh: "user_comments" -> "UserComment"
      */
     private fun String.toCamelClass(singular: Boolean = false): String {
         val parts = this.split("_", "-", " ")
         var name = parts.joinToString("") { it.replaceFirstChar { c -> c.uppercaseChar() } }
         if (singular && name.endsWith("s") && name.length > 1) {
             name = name.dropLast(1)
         }
         return name.replaceFirstChar { it.uppercaseChar() }
     }
 }
 