/**
 * Nama File    : WnrRequest.kt
 * Versi        : v2.3.1-FungsiFix
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * Builder modular untuk membuat permintaan HTTP secara fleksibel.
 *
 * Catatan audit (2026-12):
 * - Query di-encode dengan `%20` → `+` tidak lagi merusak nilai (memakai URLEncoder
 *   standar tapi hanya untuk komponen query).
 * - `build()` tidak lagi menyisipkan header default duplikat (header default
 *   ditangani WnrClient lewat interceptor).
 * - Mendukung `PATCH`/`DELETE` dengan body.
 */

package com.wnr.core

import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder

class WnrRequest private constructor(
    private val method: Method,
    private val endpoint: String,
    private val baseUrl: String
) {
    /** Header khusus request ini. */
    private val headers = mutableMapOf<String, String>()

    /** Query parameter. */
    private val queries = mutableMapOf<String, String>()

    /** Path parameter untuk placeholder `{name}`. */
    private val pathParams = mutableMapOf<String, String>()

    /** Body JSON (POST/PUT/PATCH/DELETE). */
    private var jsonBody: String? = null

    enum class Method { GET, POST, PUT, DELETE, PATCH }

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaTypeOrNull()
        private val EMPTY_JSON: RequestBody = "{}".toRequestBody(JSON)

        fun get(endpoint: String, baseUrl: String) = WnrRequest(Method.GET, endpoint, baseUrl)
        fun post(endpoint: String, baseUrl: String) = WnrRequest(Method.POST, endpoint, baseUrl)
        fun put(endpoint: String, baseUrl: String) = WnrRequest(Method.PUT, endpoint, baseUrl)
        fun delete(endpoint: String, baseUrl: String) = WnrRequest(Method.DELETE, endpoint, baseUrl)
        fun patch(endpoint: String, baseUrl: String) = WnrRequest(Method.PATCH, endpoint, baseUrl)
    }

    fun addHeader(key: String, value: String): WnrRequest = apply { headers[key] = value }

    fun addQuery(key: String, value: String): WnrRequest = apply { queries[key] = value }

    fun addPathParam(name: String, value: String): WnrRequest = apply { pathParams[name] = value }

    fun body(json: String): WnrRequest = apply { this.jsonBody = json }

    /** Bangun objek OkHttp Request. */
    fun build(): Request {
        val url = buildUrl()
        val builder = Request.Builder().url(url)

        headers.forEach { (key, value) -> builder.header(key, value) }

        val body: RequestBody? = jsonBody?.toRequestBody(JSON)

        when (method) {
            Method.GET -> builder.get()
            Method.POST -> builder.post(body ?: EMPTY_JSON)
            Method.PUT -> builder.put(body ?: EMPTY_JSON)
            Method.DELETE -> if (body != null) builder.delete(body) else builder.delete()
            Method.PATCH -> builder.patch(body ?: EMPTY_JSON)
        }

        return builder.build()
    }

    /** Susun URL: path parameter → query ter-encode. */
    internal fun buildUrl(): String {
        var path = endpoint
        // Audit 2.3.1 (F-26): nilai path dulu ditempel mentah, sehingga `id = "a/b"`
        // atau spasi merusak struktur URL. Sekarang di-encode per komponen.
        pathParams.forEach { (name, value) -> path = path.replace("{$name}", encodeComponent(value)) }

        val placeholderTersisa = Regex("\\{[A-Za-z0-9_]+}").find(path)?.value
        require(placeholderTersisa == null) {
            "Path parameter $placeholderTersisa tidak diisi (endpoint '$endpoint')."
        }

        val base = when {
            path.startsWith("http://") || path.startsWith("https://") -> path
            path.isEmpty() -> baseUrl.trimEnd('/')
            else -> baseUrl.trimEnd('/') + "/" + path.trimStart('/')
        }

        if (queries.isEmpty()) return base

        // BUG 2.1.1: URLEncoder menghasilkan '+' untuk spasi (form encoding),
        // padahal di query string harus '%20' (RFC 3986).
        fun enc(raw: String): String = encodeComponent(raw)

        val encoded = queries.entries.joinToString("&") { (key, value) ->
            "${enc(key)}=${enc(value)}"
        }
        val separator = if (base.contains('?')) "&" else "?"
        return base + separator + encoded
    }

    private fun encodeComponent(raw: String): String =
        URLEncoder.encode(raw, "UTF-8").replace("+", "%20")
}
