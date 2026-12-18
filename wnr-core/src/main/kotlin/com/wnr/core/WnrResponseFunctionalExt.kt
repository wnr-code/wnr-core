/**
 * Nama File    : WnrResponseFunctionalExt.kt
 * Versi        : v2.1.0-DewaFlow
 * Dibuat Pada  : 08 April 2025
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 * Dibantu oleh : Intelligent AI Development Supreme AI-X
 *
 * Deskripsi    :
 * Fungsi ekstensi fungsional untuk WnrResponse<T>.
 * Mendukung transformasi, callback chain, collect coroutine flow,
 * dan validasi sukses/error secara elegan.
 *
 * Fitur Tambahan:
 * - isSuccess(), isError() checker
 * - Flow collector bawaan
 * - Kompatibel Jetpack Compose & StateFlow
 */

 @file:JvmName("WnrResponseFunctionalExt")

 package com.wnr.core
 
 import kotlinx.coroutines.flow.Flow
 import kotlinx.coroutines.flow.collect
 import kotlinx.coroutines.flow.flow
 
 /**
  * Mengubah isi data WnrResponse.Success<T> menjadi tipe lain
  */
 inline fun <T, R> WnrResponse<T>.map(transform: (T) -> R): WnrResponse<R> {
     return when (this) {
         is WnrResponse.Success -> WnrResponse.Success(transform(this.data))
         is WnrResponse.Error -> WnrResponse.Error(this.code, this.message, this.throwable)
         is WnrResponse.Loading -> WnrResponse.Loading
     }
 }
 
 /**
  * Memetakan WnrResponse menjadi nilai akhir R tergantung state-nya
  */
 inline fun <T, R> WnrResponse<T>.fold(
     onSuccess: (T) -> R,
     onError: (code: Int, message: String) -> R,
     onLoading: () -> R
 ): R {
     return when (this) {
         is WnrResponse.Success -> onSuccess(data)
         is WnrResponse.Error -> onError(code, message)
         is WnrResponse.Loading -> onLoading()
     }
 }
 
 /**
  * Callback saat state Success
  */
 inline fun <T> WnrResponse<T>.onSuccess(block: (T) -> Unit): WnrResponse<T> {
     if (this is WnrResponse.Success) block(data)
     return this
 }
 
 /**
  * Callback saat state Error
  */
 inline fun <T> WnrResponse<T>.onError(block: (Int, String) -> Unit): WnrResponse<T> {
     if (this is WnrResponse.Error) block(code, message)
     return this
 }
 
 /**
  * Callback saat state Loading
  */
 inline fun <T> WnrResponse<T>.onLoading(block: () -> Unit): WnrResponse<T> {
     if (this is WnrResponse.Loading) block()
     return this
 }
 
 /**
  * Mengonversi response menjadi flow untuk konsumsi reaktif
  */
 fun <T> WnrResponse<T>.asFlow(): Flow<WnrResponse<T>> = flow {
     emit(this@asFlow)
 }
 
 /**
  * Koleksi response dalam Flow dengan handler pre-defined
  */
 suspend inline fun <T> Flow<WnrResponse<T>>.collectWithWnrResponse(
     crossinline onSuccess: (T) -> Unit,
     crossinline onError: (code: Int, message: String) -> Unit,
     crossinline onLoading: () -> Unit = {}
 ) {
     collect { response ->
         when (response) {
             is WnrResponse.Success -> onSuccess(response.data)
             is WnrResponse.Error -> onError(response.code, response.message)
             is WnrResponse.Loading -> onLoading()
         }
     }
 }
 
 /**
  * Cek jika response berhasil
  */
 fun <T> WnrResponse<T>.isSuccess(): Boolean = this is WnrResponse.Success
 
 /**
  * Cek jika response error
  */
 fun <T> WnrResponse<T>.isError(): Boolean = this is WnrResponse.Error
 