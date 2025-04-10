/**
 * Nama File    : JsonSchemaExporter.kt
 * Versi        : v2.0.0-SwaggerCompliant
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 * Dibantu oleh : Intelligent AI Development Supreme AI-X
 *
 * Deskripsi    :
 * Utilitas untuk mengonversi JSON menjadi schema OpenAPI 3.0 (Swagger).
 * Berguna untuk dokumentasi otomatis, validasi, dan CI tool.
 *
 * Dukungan     : https://trakteer.id/anichinapk/tip?open=true
 * Situs Utama  : https://wnr.app
 */

 package com.wnr.tools

 import com.google.gson.*
 import java.io.File
 
 object JsonSchemaExporter {
 
     /**
      * Export JSON ke schema Swagger/OpenAPI 3
      * @param jsonString data JSON mentah (response dari API)
      * @param outputFilePath file hasil .json schema
      * @param title judul dokumentasi (optional)
      * @param version versi schema (optional)
      */
     fun exportToSwaggerSchema(
         jsonString: String,
         outputFilePath: String,
         title: String = "Auto Generated Schema",
         version: String = "1.0.0"
     ): Boolean {
         return try {
             val element = JsonParser.parseString(jsonString)
             val schemaObject = generateSchemaFromJson(element)
 
             val root = JsonObject().apply {
                 addProperty("openapi", "3.0.0")
                 add("info", JsonObject().apply {
                     addProperty("title", title)
                     addProperty("version", version)
                 })
                 add("components", JsonObject().apply {
                     add("schemas", JsonObject().apply {
                         add("GeneratedModel", schemaObject)
                     })
                 })
             }
 
             File(outputFilePath).writeText(
                 GsonBuilder().setPrettyPrinting().create().toJson(root)
             )
             true
         } catch (e: Exception) {
             println("❌ Gagal generate schema: ${e.message}")
             false
         }
     }
 
     /**
      * Deteksi struktur schema dari JsonObject/Array
      */
     private fun generateSchemaFromJson(element: JsonElement): JsonObject {
         return when {
             element.isJsonObject -> {
                 val schema = JsonObject()
                 schema.addProperty("type", "object")
                 val properties = JsonObject()
 
                 element.asJsonObject.entrySet().forEach { (key, value) ->
                     properties.add(key, inferSwaggerType(value))
                 }
 
                 schema.add("properties", properties)
                 schema
             }
 
             element.isJsonArray -> {
                 val schema = JsonObject()
                 schema.addProperty("type", "array")
                 val first = element.asJsonArray.firstOrNull()
                 schema.add("items", inferSwaggerType(first))
                 schema
             }
 
             else -> inferSwaggerType(element)
         }
     }
 
     /**
      * Pemetaan otomatis ke Swagger type
      */
     private fun inferSwaggerType(value: JsonElement?): JsonObject {
         return when {
             value == null || value.isJsonNull -> JsonObject().apply { addProperty("type", "string") }
 
             value.isJsonPrimitive -> {
                 val primitive = value.asJsonPrimitive
                 when {
                     primitive.isBoolean -> JsonObject().apply { addProperty("type", "boolean") }
                     primitive.isNumber -> JsonObject().apply {
                         addProperty("type", if (primitive.asString.contains(".")) "number" else "integer")
                     }
                     primitive.isString -> JsonObject().apply { addProperty("type", "string") }
                     else -> JsonObject().apply { addProperty("type", "string") }
                 }
             }
 
             value.isJsonArray -> generateSchemaFromJson(value)
             value.isJsonObject -> generateSchemaFromJson(value)
             else -> JsonObject().apply { addProperty("type", "string") }
         }
     }
 }
 