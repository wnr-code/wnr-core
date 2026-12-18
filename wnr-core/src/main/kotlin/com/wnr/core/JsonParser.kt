/**
 * Nama File    : JsonParser.kt
 * Versi        : v3.1.0-AuditFix
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 * Pengembang   : AEP
 *
 * Deskripsi    :
 * Utilitas JSON berbasis Gson: model, List<T>, Map, validasi ringan.
 *
 * Catatan audit (2026-12), BUG yang diperbaiki:
 * 1. `private val gson` diakses dari `public inline fun` → pelanggaran aturan
 *    inline Kotlin (error kompilasi). Sekarang memakai `@PublishedApi internal`.
 * 2. `isValidJson("")` dulu mengembalikan TRUE (Gson menganggap string kosong
 *    sebagai null tanpa error). Sekarang validasi ketat: harus benar-benar JSON.
 */

package com.wnr.core

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.lang.reflect.Type

object JsonParser {

    @PublishedApi
    internal val gson: Gson = Gson()

    /** Konversi JSON → model (melempar exception bila gagal). */
    inline fun <reified T> fromJson(json: String): T =
        gson.fromJson(json, object : TypeToken<T>() {}.type)

    /** Konversi JSON → model dengan [Type] hasil refleksi (dipakai internal). */
    fun fromJson(json: String, type: Type): Any? = gson.fromJson(json, type)

    /** Parsing aman; null bila gagal. */
    inline fun <reified T> fromJsonSafe(json: String): T? = try {
        fromJson<T>(json)
    } catch (e: Exception) {
        if (WnrCoreConfig.debugMode) e.printStackTrace()
        null
    }

    /** Map → model. */
    inline fun <reified T> fromMap(map: Map<String, Any?>): T = fromJson(toJson(map))

    /** Model → JSON string. */
    fun toJson(data: Any?): String = try {
        gson.toJson(data)
    } catch (e: Exception) {
        if (WnrCoreConfig.debugMode) e.printStackTrace()
        "{}"
    }

    /**
     * Validasi JSON secara ketat (string kosong = tidak valid).
     *
     * Audit 2.3.0 (D-03): dulu memakai `Gson.JsonParser.parseString` yang lenient,
     * sehingga `{nama:"Ani"}`, `{'a':1}`, `01`, dan `{"a":1} xyz` dianggap valid.
     * Sekarang memakai [JsonSyntax] (RFC 8259, tanpa Gson).
     */
    fun isValidJson(json: String): Boolean = JsonSyntax.isValid(json.trim())

    /** Apakah JSON bisa dipetakan ke model T. */
    inline fun <reified T> isValidModel(json: String): Boolean =
        isValidJson(json) && fromJsonSafe<T>(json) != null

    /** JSON array → List<T>. */
    inline fun <reified T> toList(json: String): List<T> =
        gson.fromJson(json, object : TypeToken<List<T>>() {}.type)

    /** JSON object → Map (kosong bila gagal). */
    fun toMap(json: String): Map<String, Any> = try {
        gson.fromJson<Map<String, Any>>(json, object : TypeToken<Map<String, Any>>() {}.type) ?: emptyMap()
    } catch (e: Exception) {
        if (WnrCoreConfig.debugMode) e.printStackTrace()
        emptyMap()
    }

    /** List<Any?> → List<T>. */
    inline fun <reified T> fromList(list: List<Any?>): List<T> = try {
        toList<T>(toJson(list))
    } catch (e: Exception) {
        if (WnrCoreConfig.debugMode) e.printStackTrace()
        emptyList()
    }

    fun fromMapToJson(map: Map<String, Any>): String = toJson(map)

    fun toMapFromModel(model: Any): Map<String, Any> = toMap(toJson(model))
}
