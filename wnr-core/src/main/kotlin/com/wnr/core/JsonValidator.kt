/**
 * Nama File    : JsonValidator.kt
 * Versi        : v2.1.1-AuditFix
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

            // Validasi nested object / list / map.
            // Audit 2.3.0 (D-04): dulu elemen `List<*>` / `List<Any>` / `Map<String, …>`
            // bisa diperlakukan sebagai model → muncul error palsu ("harus JSON object"),
            // sementara tipe elemen primitif tidak pernah dicek (false negative).
            val classifier = param.type.classifier as? KClass<*>
            if (value.isJsonObject && classifier != null &&
                classifier != Map::class && classifier != Any::class &&
                !isPrimitive(classifier) && classifier.primaryConstructor != null
            ) {
                validateElement(classifier, value, "$path.$jsonName", errors)
            }
            if (value.isJsonObject && classifier == Map::class) {
                validateMapValues(param.type, value.asJsonObject, "$path.$jsonName", errors)
            }
            if (value.isJsonArray) {
                validateArrayElements(param.type, value.asJsonArray, "$path.$jsonName", errors)
            }
        }
    }

    /** Validasi elemen array terhadap tipe generik (List<T>/Set<T>/Collection<T>). */
    private fun validateArrayElements(
        declared: KType,
        array: com.google.gson.JsonArray,
        path: String,
        errors: MutableList<String>
    ) {
        // `Array<T>` memakai argumen generik yang sama seperti List<T>.
        val elementType = declared.arguments.firstOrNull()?.type ?: return   // List<*> → dilewati
        val elementClass = elementType.classifier as? KClass<*> ?: return
        if (elementClass == Any::class || elementClass == Map::class ||
            elementClass == List::class || elementClass == Set::class
        ) return

        array.forEachIndexed { index, child ->
            if (elementType.isMarkedNullable && child.isJsonNull) return@forEachIndexed
            if (isPrimitive(elementClass)) {
                val message = checkType(elementType, child, "$path[$index]")
                if (message != null) errors.add(message)
            } else if (elementClass.primaryConstructor != null) {
                if (child.isJsonObject) {
                    validateElement(elementClass, child, "$path[$index]", errors)
                } else {
                    // Audit 2.3.0: elemen list yang bukan object dulu dilewati diam-diam.
                    errors.add("❌ $path[$index]: harus JSON object untuk ${elementClass.simpleName}")
                }
            }
        }
    }

    /** Validasi nilai Map<String, T> bila tipe nilainya diketahui. */
    private fun validateMapValues(
        declared: KType,
        obj: com.google.gson.JsonObject,
        path: String,
        errors: MutableList<String>
    ) {
        val valueType = declared.arguments.getOrNull(1)?.type ?: return
        val valueClass = valueType.classifier as? KClass<*> ?: return
        if (valueClass == Any::class) return

        obj.entrySet().forEach { (key, child) ->
            if (valueType.isMarkedNullable && child.isJsonNull) return@forEach
            if (isPrimitive(valueClass) && valueClass != Any::class) {
                val message = checkType(valueType, child, "$path.$key")
                if (message != null) errors.add(message)
            } else if (child.isJsonObject && valueClass.primaryConstructor != null) {
                validateElement(valueClass, child, "$path.$key", errors)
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

        // Audit 2.3.1 (F-13): `Array<T>` dulu dilaporkan salah ("JSON array tidak cocok
        // untuk Array"), sedangkan `List<T>` yang menerima object justru lolos tanpa error.
        val isCollectionLike = clazz == List::class || clazz == Set::class ||
            clazz == Collection::class || clazz == Iterable::class || clazz.java.isArray

        if (value.isJsonArray) {
            return if (isCollectionLike) null
            else "❌ $path: JSON array tidak cocok untuk ${clazz.simpleName}"
        }
        if (value.isJsonObject) {
            return when {
                isCollectionLike -> "❌ $path: harus JSON array untuk ${clazz.simpleName}"
                clazz == Map::class || clazz == Any::class || (!isPrimitive(clazz)) -> null
                else -> "❌ $path: JSON object tidak cocok untuk ${clazz.simpleName}"
            }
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
