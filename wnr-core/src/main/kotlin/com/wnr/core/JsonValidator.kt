/**
 * Nama File    : JsonValidator.kt
 * Versi        : v2.1.0-AuditFix
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 * Pengembang   : AEP
 *
 * Deskripsi    :
 * Validasi JSON terhadap model Kotlin.
 *
 * Catatan audit (2026-12), BUG yang diperbaiki:
 * 1. `private val gson` dipakai dari `public inline fun` → error kompilasi.
 * 2. Validator lama hanya mencoba `gson.fromJson`; Gson sangat toleran sehingga
 *    JSON `{}` dianggap "valid" untuk data class wajib apa pun. Sekarang field
 *    non-null tanpa nilai default benar-benar dicek keberadaannya (pakai refleksi),
 *    termasuk tipe primitif yang tidak cocok.
 */

package com.wnr.core

import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.annotations.SerializedName
import kotlin.reflect.KClass
import kotlin.reflect.KParameter
import kotlin.reflect.KType
import kotlin.reflect.full.findAnnotation
import kotlin.reflect.full.memberProperties
import kotlin.reflect.full.primaryConstructor
import kotlin.reflect.jvm.isAccessible

object JsonValidator {

    @PublishedApi
    internal val gson: Gson = Gson()

    /** Validasi JSON secara umum (ketat). */
    fun isValidJson(json: String): Boolean = JsonParser.isValidJson(json)

    /** Apakah JSON cocok dengan model T (struktur + tipe dasar). */
    inline fun <reified T> isValidModel(json: String): Boolean =
        validateWithReport<T>(json).isEmpty()

    /**
     * Validasi lengkap dengan laporan error.
     * @return daftar pesan masalah; kosong berarti valid
     */
    inline fun <reified T> validateWithReport(json: String): List<String> =
        validate(T::class, json)

    /** Validasi cepat + log saat debug. */
    inline fun <reified T> safeValidate(json: String): Boolean {
        val report = validateWithReport<T>(json)
        if (report.isNotEmpty() && WnrCoreConfig.debugMode) {
            println("⚠️ [JsonValidator] ${report.joinToString("; ")}")
        }
        return report.isEmpty()
    }

    /** Implementasi validasi berbasis refleksi (dipakai fungsi inline). */
    @PublishedApi
    internal fun validate(clazz: KClass<*>, json: String): List<String> {
        if (!isValidJson(json)) return listOf("❌ JSON tidak valid (syntax error)")

        val root = try {
            com.google.gson.JsonParser.parseString(json.trim())
        } catch (e: Exception) {
            return listOf("❌ JSON tidak bisa dibaca: ${e.localizedMessage}")
        }

        val errors = mutableListOf<String>()
        validateElement(clazz, root, "root", errors)
        return errors
    }

    private fun validateElement(clazz: KClass<*>, element: JsonElement, path: String, errors: MutableList<String>) {
        if (!element.isJsonObject) {
            errors.add("❌ $path: harus JSON object untuk ${clazz.simpleName}")
            return
        }
        val obj = element.asJsonObject
        val constructor = clazz.primaryConstructor ?: return // tidak bisa divalidasi
        val properties = clazz.memberProperties.associateBy { it.name }

        constructor.parameters.forEach { param ->
            val property = properties[param.name]
            property?.isAccessible = true
            val jsonName = property?.findAnnotation<SerializedName>()?.value ?: param.name ?: return@forEach

            val value = obj.get(jsonName)
            if (value == null) {
                if (isRequired(param)) {
                    errors.add("❌ $path.$jsonName: field wajib tidak ada di JSON")
                }
                return@forEach
            }

            if (value.isJsonNull) {
                if (isRequired(param) && !param.type.isMarkedNullable) {
                    errors.add("❌ $path.$jsonName: null padahal tidak nullable")
                }
                return@forEach
            }

            val message = checkType(param.type, value, "$path.$jsonName")
            if (message != null) {
                errors.add(message)
                return@forEach
            }

            // Validasi nested object / list of object
            val nestedClass = (param.type.classifier as? KClass<*>)?.takeIf { it.primaryConstructor != null }
            if (nestedClass != null && value.isJsonObject && !isPrimitive(nestedClass)) {
                validateElement(nestedClass, value, "$path.$jsonName", errors)
            }
            if (value.isJsonArray) {
                val listClass = param.type.arguments.firstOrNull()?.type?.classifier as? KClass<*>
                if (listClass != null && listClass.primaryConstructor != null && !isPrimitive(listClass)) {
                    value.asJsonArray.forEachIndexed { index, child ->
                        validateElement(listClass, child, "$path.$jsonName[$index]", errors)
                    }
                }
            }
        }
    }

    private fun isRequired(param: KParameter): Boolean = !param.isOptional && !param.type.isMarkedNullable

    private fun isPrimitive(clazz: KClass<*>): Boolean = clazz in setOf(
        String::class, Int::class, Long::class, Double::class, Float::class,
        Boolean::class, Short::class, Byte::class, Char::class, Number::class, Any::class
    )

    private fun checkType(type: KType, value: JsonElement, path: String): String? {
        val clazz = type.classifier as? KClass<*> ?: return null
        if (type.isMarkedNullable && value.isJsonNull) return null

        if (value.isJsonArray) {
            return if (clazz == List::class || clazz == Set::class || clazz == Collection::class) null
            else "❌ $path: JSON array tidak cocok untuk ${clazz.simpleName}"
        }
        if (value.isJsonObject) {
            return if (clazz == Map::class || clazz == Any::class || (!isPrimitive(clazz))) null
            else "❌ $path: JSON object tidak cocok untuk ${clazz.simpleName}"
        }

        val primitive = value.asJsonPrimitive
        return when (clazz) {
            String::class -> if (primitive.isString) null else "❌ $path: harus String"
            Int::class, Long::class, Short::class, Byte::class ->
                if (primitive.isNumber) null else "❌ $path: harus angka"
            Double::class, Float::class ->
                if (primitive.isNumber) null else "❌ $path: harus angka"
            Boolean::class -> if (primitive.isBoolean) null else "❌ $path: harus Boolean"
            else -> null
        }
    }
}
