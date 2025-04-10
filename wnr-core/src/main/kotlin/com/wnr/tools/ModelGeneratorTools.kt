/**
 * Nama File    : ModelGeneratorTools.kt
 * Versi        : v2.0.0-MultiFileEngine
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 * Dibantu oleh : Intelligent AI Development Supreme AI-X
 *
 * Deskripsi    :
 * Tools untuk menghasilkan banyak file Kotlin model dari JSON string.
 * Digunakan oleh CLI tools seperti ModelGenCli.kt.
 *
 * Fitur:
 * - Support JSON object & array
 * - Nested class otomatis
 * - Safe nama class & field
 * - Output dalam bentuk Map<filename, content>
 */

 package com.wnr.tools

 import com.google.gson.*
 import java.util.Locale
 
 object ModelGeneratorTools {
 
     private val createdModels = mutableSetOf<String>()
 
     /**
      * Fungsi utama: mengubah JSON menjadi Map<Filename, Content>
      */
     fun generateModelFiles(json: String, rootName: String): Map<String, String> {
         createdModels.clear()
         val element = JsonParser.parseString(json)
 
         val result = mutableMapOf<String, String>()
 
         if (element.isJsonObject) {
             val obj = element.asJsonObject
             result.putAll(generateRecursive(obj, rootName))
         }
 
         return result
     }
 
     /**
      * Fungsi rekursif: generate file model dari JsonObject
      */
     private fun generateRecursive(json: JsonObject, className: String): Map<String, String> {
         if (createdModels.contains(className)) return emptyMap()
         createdModels.add(className)
 
         val map = mutableMapOf<String, String>()
         val builder = StringBuilder()
 
         builder.appendLine("data class $className(")
 
         val props = mutableListOf<String>()
 
         json.entrySet().forEach { (key, value) ->
             val safeKey = sanitizeKey(key)
             val inferred = inferType(value, key)
 
             props.add("    val $safeKey: $inferred")
         }
 
         builder.appendLine(props.joinToString(",\n"))
         builder.appendLine(")")
 
         map[className] = builder.toString()
 
         // Lanjutkan nested model
         json.entrySet().forEach { (key, value) ->
             if (value.isJsonObject) {
                 val nestedName = key.toCamelClass()
                 map.putAll(generateRecursive(value.asJsonObject, nestedName))
             }
 
             if (value.isJsonArray) {
                 val array = value.asJsonArray
                 if (array.firstOrNull()?.isJsonObject == true) {
                     val nestedName = key.toCamelClass(singular = true)
                     map.putAll(generateRecursive(array.first().asJsonObject, nestedName))
                 }
             }
         }
 
         return map
     }
 
     /**
      * Menebak tipe data dari JSON Element
      */
     private fun inferType(value: JsonElement, key: String): String {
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
 
             value.isJsonObject -> key.toCamelClass()
             value.isJsonArray -> {
                 val array = value.asJsonArray
                 val first = array.firstOrNull()
                 if (first?.isJsonObject == true) {
                     "List<${key.toCamelClass(singular = true)}>"
                 } else {
                     "List<${inferType(first ?: JsonPrimitive(""), key)}>"
                 }
             }
 
             else -> "Any"
         }
     }
 
     /**
      * Membersihkan nama properti agar valid di Kotlin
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
      * Mengubah nama jadi CamelCase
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
 