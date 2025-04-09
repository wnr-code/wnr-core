/**
 * Nama File    : WnrClientBuilder.kt
 * Versi        : v2.1.0-ServiceForge∞
 * Dibuat Pada  : 08 April 2025
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 * Dibantu oleh : Intelligent AI Development Supreme AI-Supreme
 *
 * Deskripsi    :
 * Builder utama untuk menghasilkan service client berbasis anotasi runtime.
 * Menggunakan Proxy + WnrInvocationHandler untuk memproses anotasi secara dinamis
 * seperti @GET, @POST, @Mockable, dan lainnya.
 *
 * Fitur Utama:
 * ✅ Mendukung dynamic injection (logging, fallback, mock)
 * ✅ Tanpa boilerplate – cukup dengan interface beranotasi
 * ✅ Terintegrasi penuh dengan WNR Core (interceptor, validator, parser)
 *
 * 🔧 Cocok untuk sistem modular, arsitektur clean, dan testable
 * 📡 Siap pakai untuk aplikasi Kotlin modern berbasis coroutine + flow
 */

 package com.wnr.builder

 import java.lang.reflect.Proxy
 import kotlin.reflect.KClass
 
 object WnrClientBuilder {
 
     /**
      * Membangun service dari interface yang sudah beranotasi.
      *
      * @param T Interface service dengan anotasi seperti @GET, @POST
      * @param baseUrl Base URL yang akan digunakan semua endpoint
      * @return Instance proxy yang otomatis mengeksekusi request saat method dipanggil
      */
     inline fun <reified T : Any> build(baseUrl: String): T {
         val serviceClass = T::class
         validateInterface(serviceClass)
 
         return Proxy.newProxyInstance(
             serviceClass.java.classLoader,
             arrayOf(serviceClass.java),
             WnrInvocationHandler(baseUrl)
         ) as T
     }
 
     /**
      * Memastikan bahwa class yang dibuild adalah interface, bukan class biasa.
      *
      * Jika bukan interface, akan menampilkan pesan error dan contoh penggunaan.
      */
     private fun validateInterface(clazz: KClass<*>) {
         if (!clazz.java.isInterface) {
             val sample = """
                 ⚠️ Contoh interface yang benar:
                 
                 interface UserService {
                     @GET("/users")
                     suspend fun getUsers(): WnrResponse<List<User>>
                 }
                 
                 // Cara pakai:
                 val api = WnrClientBuilder.build<UserService>("https://api.example.com")
             """.trimIndent()
 
             error("""
                 ❌ Gagal membuat service: '${clazz.qualifiedName}' bukan interface.
                 WnrClientBuilder hanya mendukung interface agar bisa di-proxy secara dinamis.
 
                 📘 Perbaikan:
                 - Jadikan class kamu sebuah interface tanpa implementasi langsung.
                 - Jangan gunakan class data atau class biasa.
 
                 $sample
             """.trimIndent())
         }
     }
 }
 