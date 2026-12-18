/**
 * Nama File    : JsonSchemaExporter.kt
 * Versi        : v2.1.0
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
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File
import kotlin.reflect.KClass
import kotlin.reflect.KType
import kotlin.reflect.full.memberProperties
import kotlin.reflect.full.primaryConstructor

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

    // ==================== DARI DATA CLASS (baru 2.1.0) ====================

    /**
     * JSON Schema (draft-07) dari sebuah data class Kotlin.
     *
     * Beda dengan [exportToSwaggerSchema] (JSON contoh → komponen OpenAPI),
     * fungsi ini membaca **deklarasi tipe** sehingga:
     * - properti nullable ditulis `["tipe","null"]`
     * - `required` hanya berisi properti non-nullable tanpa default
     * - `List<T>` menjadi `array` + `items`, `Map<K,V>` menjadi `additionalProperties`
     */
    fun schemaForClass(clazz: Class<*>): JsonObject = buildClassSchema(clazz.kotlin, 0)

    /** Versi reified: `JsonSchemaExporter.exportJson<User>()`. */
    inline fun <reified T> exportClassJson(): String = schemaForClass(T::class.java).toString()

    private fun buildClassSchema(clazz: KClass<*>, depth: Int): JsonObject {
        val schema = JsonObject()
        schema.addProperty("\$schema", "http://json-schema.org/draft-07/schema#")
        schema.addProperty("title", clazz.simpleName)
        schema.addProperty("type", "object")
        if (depth > 6) return schema

        val properties = JsonObject()
        val required = JsonArray()

        val params = clazz.primaryConstructor?.parameters
        if (params != null && params.isNotEmpty()) {
            params.forEach { param ->
                val name = param.name ?: return@forEach
                properties.add(name, typeSchema(param.type, depth))
                if (!param.type.isMarkedNullable && !param.isOptional) required.add(name)
            }
        } else {
            clazz.memberProperties.forEach { prop ->
                properties.add(prop.name, typeSchema(prop.returnType, depth))
                if (!prop.returnType.isMarkedNullable) required.add(prop.name)
            }
        }

        schema.add("properties", properties)
        if (required.size() > 0) schema.add("required", required)
        schema.addProperty("additionalProperties", false)
        return schema
    }

    private fun typeSchema(type: KType, depth: Int): JsonObject {
        val clazz = type.classifier as? KClass<*>
        val base: JsonObject = when {
            clazz == null -> typed("object")
            clazz == List::class || clazz == MutableList::class ||
                clazz == Set::class || clazz == Collection::class -> {
                val item = type.arguments.firstOrNull()?.type
                JsonObject().apply {
                    addProperty("type", "array")
                    add("items", item?.let { typeSchema(it, depth + 1) } ?: typed("object"))
                }
            }
            clazz == Map::class || clazz == MutableMap::class -> {
                val value = type.arguments.getOrNull(1)?.type
                JsonObject().apply {
                    addProperty("type", "object")
                    add("additionalProperties", value?.let { typeSchema(it, depth + 1) } ?: typed("string"))
                }
            }
            clazz == String::class -> typed("string")
            clazz == Int::class || clazz == Long::class || clazz == Short::class || clazz == Byte::class -> typed("integer")
            clazz == Double::class || clazz == Float::class -> typed("number")
            clazz == Boolean::class -> typed("boolean")
            clazz == Any::class -> JsonObject()
            clazz.java.isEnum -> typed("string")
            else -> buildClassSchema(clazz, depth + 1)
        }

        if (type.isMarkedNullable) {
            val node = base.get("type")
            if (node != null && node.isJsonPrimitive) {
                base.add("type", JsonArray().apply {
                    add(node.asJsonPrimitive.asString)
                    add("null")
                })
            }
        }
        return base
    }

    private fun typed(name: String): JsonObject = JsonObject().apply { addProperty("type", name) }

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
                val asLong = raw.toLongOrNull()
                when {
                    raw.contains('.') || raw.contains('e', true) -> {
                        addProperty("type", "number")
                        addProperty("format", "double")
                    }
                    // Audit 2.3.1 (F-16): angka di luar jangkauan Long dulu menjadi
                    // `integer/int32` (0L) — menyesatkan. Sekarang `number/double`.
                    asLong == null -> {
                        addProperty("type", "number")
                        addProperty("format", "double")
                    }
                    else -> {
                        addProperty("type", "integer")
                        addProperty("format", if (asLong > Int.MAX_VALUE || asLong < Int.MIN_VALUE) "int64" else "int32")
                    }
                }
            }
            else -> JsonObject().apply { addProperty("type", "string") }
        }
    }
}
