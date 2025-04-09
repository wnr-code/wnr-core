/**
 * Nama File    : TokenAuthInterceptor.kt
 * Dibuat Pada  : 08 April 2025
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 * Dibantu oleh : Intelligent AI Development
 *
 * Deskripsi    :
 * Interceptor untuk menambahkan header Authorization (Bearer Token)
 * secara otomatis ke setiap request menggunakan OkHttp.
 * Token bisa diatur atau diupdate dari luar (misal setelah login).
 *
 * Dukungan     : https://trakteer.id/anichinapk/tip?open=true
 * Situs Utama  : https://wnr.app
 */

 package com.wnr.core

 import okhttp3.Interceptor
 import okhttp3.Response
 
 /**
  * Interceptor OkHttp untuk menyisipkan Authorization header (Bearer token)
  * Token dapat diatur atau dihapus secara global lewat fungsi companion object.
  */
 class TokenAuthInterceptor : Interceptor {
 
     companion object {
         @Volatile
         private var token: String? = null
 
         /**
          * Mengatur token yang akan digunakan untuk Authorization header.
          * Biasanya dipanggil setelah login berhasil.
          */
         fun setToken(newToken: String) {
             token = newToken
             if (WnrCoreConfig.debugMode) {
                 Logger.log("🔑 TokenAuthInterceptor: Token updated.")
             }
         }
 
         /**
          * Menghapus token (biasanya saat logout).
          */
         fun clearToken() {
             token = null
             if (WnrCoreConfig.debugMode) {
                 Logger.log("🔑 TokenAuthInterceptor: Token cleared.")
             }
         }
 
         /**
          * Mendapatkan token yang sedang digunakan untuk Authorization header.
          * Berguna untuk verifikasi atau debug.
          */
         fun getToken(): String? {
             return token
         }
     }
 
     /**
      * Menyisipkan Authorization header jika token tersedia
      */
     override fun intercept(chain: Interceptor.Chain): Response {
         val originalRequest = chain.request()
         val requestBuilder = originalRequest.newBuilder()
 
         token?.let {
             requestBuilder.addHeader("Authorization", "Bearer $it")
             if (WnrCoreConfig.debugMode) {
                 Logger.log("🔑 TokenAuthInterceptor: Authorization header added.")
             }
         }
 
         // Proses request dengan header yang telah dimodifikasi
         return chain.proceed(requestBuilder.build())
     }
 }
 