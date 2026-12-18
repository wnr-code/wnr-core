/**
 * Nama File    : JsonSchemaExporter.kt
 * Versi        : v2.0.0 (dilengkapi di wnr-core 2.0.0)
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * Menghasilkan **JSON Schema (draft-07)** dari data class Kotlin lewat refleksi.
 * Berguna untuk validasi response di sisi server, kontrak antar-tim, atau
 * melengkapi dokumentasi OpenAPI.
 *
 * Contoh:
 * ```kotlin
 * data class Address(val city: String, val zip: String?)
 * data class User(val id: Long, val name: String, val address: Address)
 *
 * val skema = JsonSchemaExporter.export<User>()
 * println(skema)                     // {"$schema":...,"type":"object",...}
 * println(JsonSchemaExporter.exportJson<User>())
 * ```
 */

package com.wnr.core

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import kotlin.reflect.KClass
import kotlin.reflect.KType
import kotlin.reflect.full.memberProperties
import kotlin.reflect.full.primaryConstructor

object JsonSchemaExporter {

    private const val DRAFT_07 = "http://json-schema.org/draft-07/schema#"

    /** Skema untuk class apa pun. */
    fun schemaFor(clazz: Class<*>): JsonObject = buildSchema(clazz.kotlin, depth = 0)

    /** Skema untuk tipe reified. */
    inline fun <reified T> export(): JsonObject = schemaFor(T::class.java)

    /** Skema dalam bentuk JSON string. */
    inline fun <reified T> exportJson(): String = export<T>().toString()

    // ============================ INTERNAL ============================

    private fun buildSchema(clazz: KClass<*>, depth: Int): JsonObject {
        val schema = JsonObject()
        schema.addProperty("\$schema", DRAFT_07)
        schema.addProperty("title", clazz.simpleName)
        schema.addProperty("type", "object")

        if (depth > 6) return schema

        val properties = JsonObject()
        val required = JsonArray()

        // Utamakan parameter konstruktor (urutan & nama sesuai deklarasi).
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
        val classifier = type.classifier
        val clazz = classifier as? KClass<*>

        val base: JsonObject = when {
            clazz == null -> jsonObjectOf("type" to "object")

            clazz == List::class || clazz == MutableList::class || clazz == Set::class || clazz == Collection::class -> {
                val itemType = type.arguments.firstOrNull()?.type
                JsonObject().apply {
                    addProperty("type", "array")
                    add("items", itemType?.let { typeSchema(it, depth + 1) } ?: jsonObjectOf("type" to "object"))
                }
            }

            clazz == Map::class || clazz == MutableMap::class -> {
                val valueType = type.arguments.getOrNull(1)?.type
                JsonObject().apply {
                    addProperty("type", "object")
                    add("additionalProperties", valueType?.let { typeSchema(it, depth + 1) }
                        ?: jsonObjectOf("type" to "string"))
                }
            }

            clazz == String::class -> jsonObjectOf("type" to "string")
            clazz == Int::class || clazz == Long::class || clazz == Short::class || clazz == Byte::class ->
                jsonObjectOf("type" to "integer")
            clazz == Double::class || clazz == Float::class -> jsonObjectOf("type" to "number")
            clazz == Boolean::class -> jsonObjectOf("type" to "boolean")
            clazz == Any::class -> JsonObject()
            clazz.java.isEnum -> jsonObjectOf("type" to "string")
            else -> buildSchema(clazz, depth + 1)
        }

        // Tipe nullable → JSON Schema: "type": ["string", "null"]
        if (type.isMarkedNullable) {
            val typeNode = base.get("type")
            if (typeNode != null && typeNode.isJsonPrimitive) {
                base.add("type", JsonArray().apply {
                    add(typeNode.asJsonPrimitive.asString)
                    add("null")
                })
            }
        }
        return base
    }

    private fun jsonObjectOf(vararg pairs: Pair<String, String>): JsonObject =
        JsonObject().apply { pairs.forEach { (k, v) -> addProperty(k, v) } }
}
