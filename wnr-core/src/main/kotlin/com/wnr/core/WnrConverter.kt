/**
 * Nama File    : WnrConverter.kt
 * Versi        : v1.0.0 (baru di wnr-core 2.1.0)
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * Titik ekstensi (SPI) untuk mengubah JSON ⇄ objek. Default memakai Gson,
 * tetapi anda bisa memasang Moshi, kotlinx.serialization, Jackson, atau
 * konverter khusus (misal yang menambahkan logging) tanpa mengubah library.
 *
 * Contoh:
 * ```kotlin
 * object MoshiConverter : WnrConverter {
 *     private val moshi = Moshi.Builder().build()
 *     override fun <T> fromJson(json: String, type: Type): T =
 *         moshi.adapter<T>(type).fromJson(json) as T
 *     override fun toJson(value: Any): String =
 *         moshi.adapter(value::class.java).toJson(value)
 * }
 *
 * WnrCoreConfig.converter = MoshiConverter
 * ```
 */

package com.wnr.core

import java.lang.reflect.Type

interface WnrConverter {

    /** Parse [json] menjadi objek bertipe [type]. */
    fun <T> fromJson(json: String, type: Type): T

    /** Serialisasi [value] menjadi JSON. */
    fun toJson(value: Any): String
}

/** Implementasi default berbasis Gson (dipakai bila tidak ada konverter lain). */
object GsonConverter : WnrConverter {
    @Suppress("UNCHECKED_CAST")
    override fun <T> fromJson(json: String, type: Type): T = JsonParser.fromJson(json, type) as T

    override fun toJson(value: Any): String = JsonParser.toJson(value)
}

/**
 * Konverter sederhana untuk pengujian: mencatat setiap pemanggilan.
 * Berguna untuk memastikan konverter kustom dipakai oleh proxy anotasi.
 */
class RecordingConverter(
    private val delegate: WnrConverter = GsonConverter
) : WnrConverter {

    val parsedTypes = mutableListOf<Type>()
    val encodedValues = mutableListOf<Any>()

    override fun <T> fromJson(json: String, type: Type): T {
        parsedTypes += type
        return delegate.fromJson(json, type)
    }

    override fun toJson(value: Any): String {
        encodedValues += value
        return delegate.toJson(value)
    }
}
