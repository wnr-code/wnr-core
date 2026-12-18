/**
 * Nama File    : JsonQuery.kt
 * Versi        : v1.0.0 (baru di wnr-core 2.0.0)
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * Mengambil nilai dari JSON memakai "path" ringkas, tanpa harus membuat model.
 * Cocok untuk response yang bentuknya dinamis atau untuk eksperimen cepat.
 *
 * Sintaks path:
 * - `data.user.name`
 * - `data.items[0].id`
 * - `items[2].tags[1]`
 *
 * Contoh:
 * ```
 * val json = """{"data":{"items":[{"id":7,"name":"Ani"}]}}"""
 * JsonQuery.int(json, "data.items[0].id")        // 7
 * JsonQuery.string(json, "data.items[0].name")   // "Ani"
 * JsonQuery.exists(json, "data.items[5]")        // false
 * ```
 */

package com.wnr.core

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser

object JsonQuery {

    /** Ambil elemen mentah; null bila path tidak ada. */
    fun get(json: String, path: String): JsonElement? = try {
        get(JsonParser.parseString(json.trim()), path)
    } catch (_: Exception) {
        null
    }

    /** Ambil elemen mentah dari [JsonElement] yang sudah diparse. */
    fun get(element: JsonElement, path: String): JsonElement? {
        if (path.isBlank()) return element
        var current: JsonElement = element

        // Audit 2.3.1 (F-03): path rusak (mis. `items[0`) dulu dipotong diam-diam lalu
        // mengembalikan elemen induk — `exists()` jadi true dan pemanggil membaca
        // struktur yang salah. Sekarang path tidak valid → null.
        for (segment in (tokenizeOrNull(path) ?: return null)) {
            when {
                segment.isIndex -> {
                    if (!current.isJsonArray) return null
                    val array = current.asJsonArray
                    if (segment.index < 0 || segment.index >= array.size()) return null
                    current = array[segment.index]
                }
                else -> {
                    if (!current.isJsonObject) return null
                    current = (current as JsonObject).get(segment.name) ?: return null
                }
            }
        }
        return current
    }

    fun exists(json: String, path: String): Boolean = get(json, path) != null

    fun string(json: String, path: String): String? =
        get(json, path)?.takeIf { it.isJsonPrimitive }?.let {
            if (it.asJsonPrimitive.isString) it.asJsonPrimitive.asString
            else it.asJsonPrimitive.asString
        }

    fun int(json: String, path: String): Int? =
        get(json, path)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asJsonPrimitive?.asInt

    fun long(json: String, path: String): Long? =
        get(json, path)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asJsonPrimitive?.asLong

    fun double(json: String, path: String): Double? =
        get(json, path)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asJsonPrimitive?.asDouble

    fun boolean(json: String, path: String): Boolean? =
        get(json, path)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }?.asJsonPrimitive?.asBoolean

    fun arraySize(json: String, path: String): Int? =
        get(json, path)?.takeIf { it.isJsonArray }?.asJsonArray?.size()

    fun keys(json: String, path: String): Set<String>? =
        get(json, path)?.takeIf { it.isJsonObject }?.asJsonObject?.keySet()

    /** Baca nilai apa pun sebagai teks (berguna untuk logging/telemetry). */
    fun asText(json: String, path: String): String? = get(json, path)?.let {
        if (it.isJsonPrimitive) it.asJsonPrimitive.asString else it.toString()
    }

    // ------------------------------------------------------------------

    internal data class Segment(val name: String = "", val index: Int = -1, val isIndex: Boolean = false)

    /** Seperti [tokenize], tetapi `null` bila sintaksis path tidak valid. */
    internal fun tokenizeOrNull(path: String): List<Segment>? {
        val result = tokenize(path) ?: return null
        return result
    }

    /** Ubah "a.b[0].c" → [a][b][0][c]; `null` bila tanda `[` tidak ditutup. */
    internal fun tokenize(path: String): List<Segment>? {
        val segments = mutableListOf<Segment>()
        val buffer = StringBuilder()

        fun flushName() {
            if (buffer.isNotEmpty()) {
                segments += Segment(name = buffer.toString())
                buffer.clear()
            }
        }

        var i = 0
        while (i < path.length) {
            when (val c = path[i]) {
                '.' -> { flushName(); i++ }
                '[' -> {
                    flushName()
                    val end = path.indexOf(']', i)
                    if (end < 0) return null // path tidak valid
                    val raw = path.substring(i + 1, end).trim().removeSurrounding("\"")
                    val asIndex = raw.toIntOrNull()
                    if (asIndex != null) {
                        segments += Segment(index = asIndex, isIndex = true)
                    } else if (raw.isNotEmpty()) {
                        segments += Segment(name = raw) // ["key"] juga didukung
                    }
                    i = end + 1
                }
                else -> { buffer.append(c); i++ }
            }
        }
        flushName()
        return segments
    }
}
