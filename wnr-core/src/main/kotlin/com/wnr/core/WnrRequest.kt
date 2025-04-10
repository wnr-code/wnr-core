/**
 * Nama File    : WnrRequest.kt
 * Versi        : v2.1.0-AI-Supreme
 * Dibuat Pada  : 08 April 2025
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 * Dibantu oleh : Intelligent AI Development Supreme AI-Supreme
 *
 * Deskripsi    :
 * Builder modular untuk membuat permintaan HTTP secara fleksibel di Kotlin.
 * Cocok untuk project Android modern yang butuh fleksibilitas tinggi dalam 
 * membangun GET, POST, PUT, DELETE, PATCH tanpa boilerplate.
 *
 * Fitur:
 * ✅ Mendukung semua method HTTP utama
 * ✅ Penambahan header lokal dan global secara otomatis
 * ✅ Parsing query ke URL secara aman (encoded)
 * ✅ Kompatibel dengan: WnrClient, Annotation Engine, DSL style chaining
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
     // Header khusus yang hanya berlaku untuk request ini
     private val headers = mutableMapOf<String, String>()
 
     // Parameter query yang akan dimasukkan ke URL
     private val queries = mutableMapOf<String, String>()
 
     // Body JSON yang akan dikirim (hanya untuk POST, PUT, PATCH)
     private var jsonBody: String? = null
 
     /**
      * Enum method HTTP yang didukung
      */
     enum class Method {
         GET, POST, PUT, DELETE, PATCH
     }
 
     companion object {
         /**
          * Membuat request dengan method GET
          */
         fun get(endpoint: String, baseUrl: String) = WnrRequest(Method.GET, endpoint, baseUrl)
 
         /**
          * Membuat request dengan method POST
          */
         fun post(endpoint: String, baseUrl: String) = WnrRequest(Method.POST, endpoint, baseUrl)
 
         /**
          * Membuat request dengan method PUT
          */
         fun put(endpoint: String, baseUrl: String) = WnrRequest(Method.PUT, endpoint, baseUrl)
 
         /**
          * Membuat request dengan method DELETE
          */
         fun delete(endpoint: String, baseUrl: String) = WnrRequest(Method.DELETE, endpoint, baseUrl)
 
         /**
          * Membuat request dengan method PATCH
          */
         fun patch(endpoint: String, baseUrl: String) = WnrRequest(Method.PATCH, endpoint, baseUrl)
     }
 
     /**
      * Menambahkan header custom ke request
      */
     fun addHeader(key: String, value: String): WnrRequest {
         headers[key] = value
         return this
     }
 
     /**
      * Menambahkan query string (akan otomatis di-encode)
      */
     fun addQuery(key: String, value: String): WnrRequest {
         queries[key] = value
         return this
     }
 
     /**
      * Menyisipkan isi JSON ke dalam body request
      */
     fun body(json: String): WnrRequest {
         this.jsonBody = json
         return this
     }
 
     /**
      * Membangun objek OkHttp Request akhir
      */
     fun build(): Request {
         val urlWithQuery = buildUrlWithQuery()
         val builder = Request.Builder().url(urlWithQuery)
 
         // Tambahkan header dari konfigurasi global
         WnrCoreConfig.defaultHeaders.forEach { (key, value) ->
             builder.addHeader(key, value)
         }
 
         // Tambahkan header lokal yang spesifik untuk request ini
         headers.forEach { (key, value) ->
             builder.addHeader(key, value)
         }
 
         // Buat body request jika perlu
         val body: RequestBody? = jsonBody?.toRequestBody("application/json".toMediaTypeOrNull())
 
         when (method) {
             Method.GET -> builder.get()
             Method.POST -> builder.post(body ?: emptyBody())
             Method.PUT -> builder.put(body ?: emptyBody())
             Method.DELETE -> if (body != null) builder.delete(body) else builder.delete()
             Method.PATCH -> builder.patch(body ?: emptyBody())
         }
 
         return builder.build()
     }
 
     /**
      * Menyusun URL lengkap dengan parameter query yang di-encode
      */
     private fun buildUrlWithQuery(): String {
         if (queries.isEmpty()) return baseUrl + endpoint
 
         val encoded = queries.entries.joinToString("&") { (key, value) ->
             "${URLEncoder.encode(key, "UTF-8")}=${URLEncoder.encode(value, "UTF-8")}"
         }
 
         val separator = if (endpoint.contains("?")) "&" else "?"
         return baseUrl + endpoint + separator + encoded
     }
 
     /**
      * Body kosong default jika tidak ada payload
      */
     private fun emptyBody(): RequestBody {
         return "{}".toRequestBody("application/json".toMediaTypeOrNull())
     }
 }
 