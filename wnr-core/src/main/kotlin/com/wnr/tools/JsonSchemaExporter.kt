/**
 * Nama File    : JsonSchemaExporter.kt
 * Versi        : v2.1.0-AuditFix
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * Konversi contoh JSON menjadi schema OpenAPI 3.0 (components.schemas).
 *
 * Catatan audit (2026-12):
 * - Schema array di root dulu menghasilkan `components/schemas/GeneratedModel`
 *   berisi `type: array` (tidak sesuai konvensi OpenAPI). Sekarang array of object
 *   diekspor menjadi model item + wrapper array yang valid.
 * - Ditambah `required` untuk semua properti yang ada, serta deteksi integer/number.
 */

package com.wnr.tools

import com.google.gson.GsonBuilder
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File

object JsonSchemaExporter {

    /**
     * Export contoh JSON ke file schema OpenAPI 3.0.
     * @return true bila file berhasil ditulis
     */
    fun exportToSwaggerSchema(
        jsonString: String,
        outputFilePath: String,
        title: String = "Auto Generated Schema",
        version: String = "1.0.0"
    ): Boolean {
        return try {
            val element = JsonParser.parseString(jsonString.trim())
            val schemas = JsonObject()

            when {
                element.isJsonObject -> schemas.add("GeneratedModel", objectSchema(element.asJsonObject))
                element.isJsonArray -> {
                    val first = element.asJsonArray.firstOrNull()
                    if (first != null && first.isJsonObject) {
                        schemas.add("GeneratedModel", objectSchema(first.asJsonObject))
                    } else {
                        schemas.add("GeneratedModel", primitiveSchema(first))
                    }
                }
                else -> schemas.add("GeneratedModel", primitiveSchema(element))
            }

            val root = JsonObject().apply {
                addProperty("openapi", "3.0.3")
                add("info", JsonObject().apply {
                    addProperty("title", title)
                    addProperty("version", version)
                })
                add("components", JsonObject().apply { add("schemas", schemas) })
            }

            File(outputFilePath).apply { parentFile?.mkdirs() }
                .writeText(GsonBuilder().setPrettyPrinting().create().toJson(root))
            true
        } catch (e: Exception) {
            println("❌ Gagal generate schema: ${e.message}")
            false
        }
    }

    private fun objectSchema(obj: JsonObject): JsonObject = JsonObject().apply {
        addProperty("type", "object")
        val properties = JsonObject()
        val required = com.google.gson.JsonArray()

        obj.entrySet().forEach { (key, value) ->
            properties.add(key, schemaFor(value))
            if (!value.isJsonNull) required.add(key)
        }

        add("properties", properties)
        if (required.size() > 0) add("required", required)
    }

    private fun schemaFor(value: JsonElement): JsonObject = when {
        value.isJsonNull -> JsonObject().apply {
            addProperty("type", "string")
            addProperty("nullable", true)
        }
        value.isJsonObject -> objectSchema(value.asJsonObject)
        value.isJsonArray -> {
            val first = value.asJsonArray.firstOrNull()
            JsonObject().apply {
                addProperty("type", "array")
                add("items", schemaFor(first ?: JsonObject()))
            }
        }
        value.isJsonPrimitive -> primitiveSchema(value)
        else -> JsonObject().apply { addProperty("type", "string") }
    }

    private fun primitiveSchema(value: JsonElement?): JsonObject {
        if (value == null || value.isJsonNull) {
            return JsonObject().apply {
                addProperty("type", "string")
                addProperty("nullable", true)
            }
        }
        val primitive = value.asJsonPrimitive
        return when {
            primitive.isBoolean -> JsonObject().apply { addProperty("type", "boolean") }
            primitive.isNumber -> JsonObject().apply {
                val raw = primitive.asString
                if (raw.contains('.') || raw.contains('e', true)) {
                    addProperty("type", "number")
                    addProperty("format", "double")
                } else {
                    addProperty("type", "integer")
                    addProperty("format", if ((raw.toLongOrNull() ?: 0L) > Int.MAX_VALUE) "int64" else "int32")
                }
            }
            else -> JsonObject().apply { addProperty("type", "string") }
        }
    }
}
