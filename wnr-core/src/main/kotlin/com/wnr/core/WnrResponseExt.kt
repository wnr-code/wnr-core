/**
 * Nama File    : WnrResponseExt.kt
 * Versi        : v1.0.0-InfinityEdition
 * Dibuat Pada  : 08 April 2025
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 * Dibantu oleh : Intelligent AI Development Supreme AI-X
 *
 * Deskripsi    :
 * Ekstensi untuk parsing otomatis dari WnrResponse<String>
 * menjadi model data class Kotlin, List<T>, dengan fallback,
 * validasi aman, dan kompatibel dengan semua state (Loading, Error, Success).
 *
 * 🔄 Konversi: JSON ➜ Model | JSON ➜ List<Model> | Validasi JSON sebelum parsing
 * ✅ Kompatibel: Dengan seluruh sistem WNR Core Engine
 * ⚙️ Digunakan di: API Client, Testing, Parsing, UI Binding
 *
 * Dukungan     : https://trakteer.id/anichinapk/tip?open=true
 * Situs Utama  : https://github.com/wnr-code
 */

 package com.wnr.core

 import com.google.gson.reflect.TypeToken

 /**
  * Mengubah WnrResponse<String> menjadi WnrResponse<T>
  *
  * Memakai [WnrCoreConfig.converter] sehingga konverter kustom (Moshi/Jackson)
  * ikut dipakai — dulu fungsi ini selalu memakai Gson langsung (bug 2.1.1).
  */
 inline fun <reified T> WnrResponse<String>.parse(): WnrResponse<T> {
     return when (this) {
         is WnrResponse.Success -> {
             // Audit 2.3.1 (F-24): body kosong (204/DELETE) dulu diparse dan selalu
             // gagal. `parse<Unit>()` sekarang sukses; tipe lain dilaporkan jelas,
             // tidak diam-diam menjadi Success(null).
             if (T::class == Unit::class) {
                 WnrResponse.Success(Unit as T)
             } else if (this.data.isBlank() && T::class != String::class) {
                 WnrResponse.Error(
                     code = -2,
                     message = "Body response kosong, tidak bisa diparse menjadi ${T::class.simpleName}"
                 )
             } else {
                 try {
                     val type = object : TypeToken<T>() {}.type
                     val parsed: T = WnrCoreConfig.converter.fromJson(this.data, type)
                     WnrResponse.Success(parsed)
                 } catch (e: Exception) {
                     WnrResponse.Error(
                         code = -2,
                         message = "Gagal parsing JSON menjadi ${T::class.java.simpleName}",
                         throwable = e
                     )
                 }
             }
         }
 
         is WnrResponse.Error -> this.asError()
         is WnrResponse.Loading -> WnrResponse.Loading
     }
 }
 
 /**
  * Parsing aman ke model, jika gagal return default
  */
 inline fun <reified T> WnrResponse<String>.safeParseOr(default: T): T {
     return when (this) {
         is WnrResponse.Success -> {
             try {
                 // Audit 2.3.1 (F-24): dulu memakai Gson langsung sehingga konverter
                 // kustom (Moshi/Jackson) diabaikan — berbeda perilaku dari `parse()`.
                 WnrCoreConfig.converter.fromJson<T>(this.data, object : TypeToken<T>() {}.type)
             } catch (_: Exception) {
                 default
             }
         }
 
         else -> default
     }
 }
 
 /**
  * Parsing list JSON ke WnrResponse<List<T>>
  */
 inline fun <reified T> WnrResponse<String>.parseList(): WnrResponse<List<T>> {
     return when (this) {
         is WnrResponse.Success -> {
             try {
                 val parsed: List<T> = WnrCoreConfig.converter.fromJson(this.data, object : TypeToken<List<T>>() {}.type)
                 WnrResponse.Success(parsed)
             } catch (e: Exception) {
                 WnrResponse.Error(
                     code = -3,
                     message = "Gagal parsing List<${T::class.java.simpleName}>",
                     throwable = e
                 )
             }
         }
 
         is WnrResponse.Error -> this.asError()
         is WnrResponse.Loading -> WnrResponse.Loading
     }
 }
 
 /**
  * Parsing dengan validasi sebelum dieksekusi
  */
 inline fun <reified T> WnrResponse<String>.parseWithValidation(): WnrResponse<T> {
     return when (this) {
         is WnrResponse.Success -> {
             val isValid = JsonValidator.isValidModel<T>(this.data)
             if (isValid) parse<T>()
             else WnrResponse.Error(
                 -4,
                 "JSON tidak valid untuk model ${T::class.java.simpleName}"
             )
         }
 
         is WnrResponse.Error -> this.asError()
         is WnrResponse.Loading -> WnrResponse.Loading
     }
 }
 
/** Cast aman: `WnrResponse.Error` bersifat invariant, sehingga perlu cast eksplisit. */
@PublishedApi
@Suppress("UNCHECKED_CAST")
internal fun <T> WnrResponse<*>.asError(): WnrResponse<T> = this as WnrResponse<T>
