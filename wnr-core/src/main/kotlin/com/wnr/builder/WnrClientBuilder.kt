/**
 * Nama File    : WnrClientBuilder.kt
 * Versi        : v2.3.1-FungsiFix
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * Builder utama untuk membuat service client dari interface beranotasi
 * (gaya Retrofit) memakai Proxy + WnrInvocationHandler.
 *
 * Catatan audit (2026-12), BUG yang diperbaiki:
 * - `public inline fun build()` memanggil `private fun validateInterface()` →
 *   dilarang Kotlin (error kompilasi "public-API inline function cannot access
 *   non-public-API function"). Sekarang validasi berada di fungsi non-inline publik.
 * - Ditambah alias `create()` agar sesuai contoh di README.
 */

package com.wnr.builder

import java.lang.reflect.Proxy
import kotlin.reflect.KClass

object WnrClientBuilder {

    /**
     * Membangun service dari interface beranotasi.
     *
     * ```kotlin
     * interface UserService {
     *     @GET("/users")
     *     suspend fun getUsers(): WnrResponse<List<User>>
     * }
     * val api = WnrClientBuilder.build<UserService>("https://api.example.com")
     * ```
     */
    inline fun <reified T : Any> build(baseUrl: String): T = createService(T::class.java, baseUrl)

    /** Alias [build] (kompatibel dengan contoh dokumentasi lama). */
    inline fun <reified T : Any> create(baseUrl: String): T = build<T>(baseUrl)

    /** Versi non-inline untuk pemakaian dari Java/refleksi. */
    fun <T : Any> createService(serviceClass: Class<T>, baseUrl: String): T {
        validateServiceClass(serviceClass)
        val handler = WnrInvocationHandler(baseUrl)
        @Suppress("UNCHECKED_CAST")
        return Proxy.newProxyInstance(serviceClass.classLoader, arrayOf(serviceClass), handler) as T
    }

    fun <T : Any> createService(serviceClass: KClass<T>, baseUrl: String): T =
        createService(serviceClass.java, baseUrl)

    /**
     * Pastikan class adalah interface yang punya minimal satu method.
     * (dibuat publik supaya bisa dipakai ulang oleh WnrServiceGenerator)
     */
    fun validateServiceClass(serviceClass: Class<*>) {
        require(serviceClass.isInterface) {
            """
            ❌ Gagal membuat service: '${serviceClass.name}' bukan interface.
            WnrClientBuilder hanya mendukung interface agar bisa di-proxy secara dinamis.

            📘 Contoh yang benar:
                interface UserService {
                    @GET("/users")
                    suspend fun getUsers(): WnrResponse<List<User>>
                }
                val api = WnrClientBuilder.build<UserService>("https://api.example.com")
            """.trimIndent()
        }
        require(serviceClass.methods.isNotEmpty()) {
            "❌ Interface '${serviceClass.name}' tidak punya method. Tambahkan minimal satu method beranotasi @GET/@POST."
        }
    }
}
