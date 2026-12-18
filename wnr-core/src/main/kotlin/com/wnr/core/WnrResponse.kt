/**
 * Nama File    : WnrResponse.kt
 * Versi        : v2.0.1-Stable
 * Dibuat Pada  : 08 April 2025
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 * Dibantu oleh : Intelligent AI Development Supreme AI-X
 *
 * Deskripsi    :
 * Sealed class yang mewakili state hasil API call: Success, Error, dan Loading.
 * Didesain untuk ViewModel, StateFlow, LiveData, hingga Compose UI.
 * Dilengkapi helper untuk pengecekan dan pengambilan data dengan aman.
 *
 * Situs Utama  : https://wnr.app
 */

 package com.wnr.core

 /**
  * State hasil response data dari jaringan atau proses async.
  */
 sealed class WnrResponse<out T> {
 
     /**
      * Data berhasil diterima
      */
     data class Success<T>(val data: T) : WnrResponse<T>()
 
     /**
      * Terjadi kesalahan saat mengambil data
      * @param code Kode HTTP atau lokal (-1)
      * @param message Pesan error user-friendly
      * @param throwable Optional throwable untuk debug/log
      */
     data class Error<T>(
         val code: Int,
         val message: String,
         val throwable: Throwable? = null
     ) : WnrResponse<T>()
 
     /**
      * Proses sedang berlangsung
      */
     object Loading : WnrResponse<Nothing>()
 
     /**
      * Apakah response sukses?
      */
     fun isSuccess(): Boolean = this is Success
 
     /**
      * Apakah response error?
      */
     fun isError(): Boolean = this is Error
 
     /**
      * Apakah sedang loading?
      */
     fun isLoading(): Boolean = this is Loading
 
     /**
      * Ambil data jika sukses, null jika tidak
      */
     fun getOrNull(): T? = if (this is Success) data else null
 
     /**
      * Ambil throwable jika error, null jika bukan error (dulu `getThrowable()` — bentrok JVM dengan getter `throwable`)
      */
     fun throwableOrNull(): Throwable? = if (this is Error) throwable else null
 
     /**
      * Ambil data jika sukses, lempar exception jika error
      */
     fun getOrThrow(): T {
         return when (this) {
             is Success -> data
             is Error -> throw IllegalStateException("Request error: $message", throwable)
             is Loading -> throw IllegalStateException("Masih loading, tidak bisa ambil data")
         }
     }
 }
 