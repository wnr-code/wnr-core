/**
 * Nama File    : WnrCallAdapter.kt
 * Versi        : v3.0.0-CoroutineAdapterX
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 * Dibantu oleh : Intelligent AI Development Supreme AI-X
 *
 * Deskripsi    :
 * Adapter panggilan dinamis untuk mendukung berbagai return type:
 * - suspend fun ... : WnResponse<T>
 * - fun ... : Flow<WnResponse<T>>
 * - fun ... : WnResponse<T>
 *
 * 📡 Mirip konsep CallAdapterFactory Retrofit, tapi ringan & native.
 */

 package com.wnr.core

 import kotlinx.coroutines.flow.Flow
 import kotlinx.coroutines.flow.flow
 import kotlin.reflect.KClass
 import kotlin.reflect.full.isSubclassOf
 
 object WnrCallAdapter {
 
     /**
      * Adaptasikan eksekusi request menjadi return type yang sesuai
      */
     fun adaptCall(
         returnType: KClass<*>,
         executor: suspend () -> WnResponse<String>
     ): Any {
         return when {
             returnType.isSubclassOf(Flow::class) -> {
                 flow {
                     val result = executor()
                     emit(result)
                 }
             }
 
             returnType == WnResponse::class -> {
                 runBlockingWrapper { executor() }
             }
 
             else -> {
                 throw IllegalArgumentException("Return type tidak didukung: ${returnType.simpleName}")
             }
         }
     }
 
     /**
      * Wrapper coroutine blocking hanya saat dibutuhkan
      */
     private fun <T> runBlockingWrapper(block: suspend () -> T): T {
         return kotlinx.coroutines.runBlocking { block() }
     }
 }
 