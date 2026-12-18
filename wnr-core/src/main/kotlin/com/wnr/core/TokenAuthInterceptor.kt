/**
 * Nama File    : TokenAuthInterceptor.kt
 * Versi        : v2.1.1-AuditFix
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * Interceptor OkHttp untuk menambahkan header `Authorization: Bearer <token>`.
 *
 * Catatan audit (2026-12):
 * - Memakai `header()` (bukan `addHeader()`), jadi header tidak terduplikasi
 *   ketika request melalui beberapa interceptor / di-retry.
 * - Token dengan prefix `Bearer ` otomatis dinormalisasi.
 */

package com.wnr.core

import okhttp3.Interceptor
import okhttp3.Response

/** Interceptor penyisip Bearer token. */
class TokenAuthInterceptor : Interceptor {

    companion object {
        @Volatile
        private var token: String? = null

        /** Atur token (biasanya setelah login). */
        fun setToken(newToken: String) {
            token = newToken.trim()
            if (WnrCoreConfig.debugMode) {
                Logger.log("🔑 TokenAuthInterceptor: Token updated.")
            }
        }

        /** Hapus token (logout). */
        fun clearToken() {
            token = null
            if (WnrCoreConfig.debugMode) {
                Logger.log("🔑 TokenAuthInterceptor: Token cleared.")
            }
        }

        /** Token yang sedang aktif. */
        fun getToken(): String? = token

        internal fun authorizationValue(raw: String): String =
            if (raw.startsWith("Bearer ", ignoreCase = true)) raw else "Bearer $raw"
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()

        val current = token
        if (current.isNullOrBlank()) return chain.proceed(request)

        val authorization = authorizationValue(current)
        // Jangan timpa header Authorization yang sudah di-set manual oleh pemanggil.
        if (request.header("Authorization") != null) return chain.proceed(request)

        val modified = request.newBuilder()
            .header("Authorization", authorization)
            .build()

        if (WnrCoreConfig.debugMode) {
            Logger.log("🔑 TokenAuthInterceptor: Authorization header added.")
        }

        return chain.proceed(modified)
    }
}
