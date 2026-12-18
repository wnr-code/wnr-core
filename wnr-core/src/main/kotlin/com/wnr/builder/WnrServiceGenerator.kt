/**
 * Nama File    : WnrServiceGenerator.kt
 * Versi        : v3.1.0-AuditFix
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * Alias resmi untuk pembuatan service client dari interface beranotasi.
 *
 * Catatan audit (2026-12):
 * - File dulu berada di folder `core/` padahal package-nya `com.wnr.builder`
 *   (menyesatkan dan menyulitkan tooling). Sudah dipindahkan.
 * - Duplikasi logika proxy dihapus: sekarang mendelegasikan ke [WnrClientBuilder].
 */

package com.wnr.builder

import kotlin.reflect.KClass

object WnrServiceGenerator {

    /** Buat instance service dari interface beranotasi. */
    inline fun <reified T : Any> create(baseUrl: String): T = WnrClientBuilder.build<T>(baseUrl)

    /** Buat instance dari KClass (pemakaian dari Java/refleksi). */
    fun <T : Any> createService(serviceClass: KClass<T>, baseUrl: String): T =
        WnrClientBuilder.createService(serviceClass, baseUrl)

    /** Buat instance dari Class. */
    fun <T : Any> createService(serviceClass: Class<T>, baseUrl: String): T =
        WnrClientBuilder.createService(serviceClass, baseUrl)
}
