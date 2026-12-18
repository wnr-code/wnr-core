/**
 * Nama File    : KotlinxJsonParser.kt
 * Versi        : v4.1.0-AuditFix
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 * Pengembang   : AEP
 *
 * Deskripsi    :
 * Parser JSON berbasis kotlinx.serialization (alternatif Gson).
 *
 * Catatan audit (2026-12):
 * - `private val json` dipakai dari `public inline fun` → error kompilasi.
 *   Sekarang `@PublishedApi internal`.
 * - Implementasi diringkas memakai `decodeFromString<T>()` / `encodeToString<T>()`
 *   yang resmi, sehingga tidak lagi bergantung pada `serializersModule.serializer()`.
 */

package com.wnr.core

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

object KotlinxJsonParser {

    @PublishedApi
    internal val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        explicitNulls = false
    }

    /** Parse JSON → model. */
    inline fun <reified T> fromJson(jsonString: String): T = json.decodeFromString<T>(jsonString)

    /** Parse JSON aman (null bila gagal). */
    inline fun <reified T> fromJsonSafe(jsonString: String): T? = try {
        fromJson<T>(jsonString)
    } catch (e: Exception) {
        if (WnrCoreConfig.debugMode) e.printStackTrace()
        null
    }

    /** Model → JSON. */
    inline fun <reified T> toJson(data: T): String = try {
        json.encodeToString(data)
    } catch (e: Exception) {
        if (WnrCoreConfig.debugMode) e.printStackTrace()
        "{}"
    }

    fun isValidJson(jsonStr: String): Boolean = try {
        json.parseToJsonElement(jsonStr)
        true
    } catch (_: Exception) {
        false
    }

    inline fun <reified T> isValidModel(jsonStr: String): Boolean = fromJsonSafe<T>(jsonStr) != null

    /** JSON array → List<T>. */
    inline fun <reified T> toList(jsonStr: String): List<T> =
        json.decodeFromString(ListSerializer(serializerOf<T>()), jsonStr)

    /** List<T> → JSON array. */
    inline fun <reified T> fromList(list: List<T>): String =
        json.encodeToString(ListSerializer(serializerOf<T>()), list)

    /** JSON object → Map<String, JsonElement>. */
    fun toMap(jsonStr: String): Map<String, JsonElement> = try {
        json.parseToJsonElement(jsonStr).jsonObject
    } catch (e: Exception) {
        if (WnrCoreConfig.debugMode) e.printStackTrace()
        emptyMap()
    }

    fun toJsonObject(jsonStr: String): JsonObject? = try {
        json.parseToJsonElement(jsonStr).jsonObject
    } catch (e: Exception) {
        if (WnrCoreConfig.debugMode) e.printStackTrace()
        null
    }

    fun toJsonArray(jsonStr: String): JsonArray? = try {
        json.parseToJsonElement(jsonStr).jsonArray
    } catch (e: Exception) {
        if (WnrCoreConfig.debugMode) e.printStackTrace()
        null
    }

    /** Serializer untuk tipe T (butuh plugin kotlinx.serialization di modul pemakai). */
    inline fun <reified T> serializerOf() = kotlinx.serialization.serializer<T>()
}
