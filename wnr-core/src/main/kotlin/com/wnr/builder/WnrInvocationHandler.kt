/**
 * Nama File    : WnrInvocationHandler.kt
 * Versi        : v4.0.0 (wnr-core 2.0.0)
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * Engine dynamic proxy untuk interface API beranotasi.
 *
 * Anotasi yang didukung:
 * `@GET @POST @PUT @DELETE @PATCH @Headers @FormUrlEncoded @Multipart`
 * `@Query @QueryMap @Path @Header @HeaderMap @Body @Field @FieldMap @Part @Url`
 * `@RetryPolicy @Mockable`
 *
 * Baru di 2.0.0:
 * - `@Multipart` + `@Part` (File, RequestBody, ByteArray, String)
 * - `@QueryMap`, `@FieldMap`, `@HeaderMap`, `@Url`
 * - `@Mockable` benar-benar memakai MockEngine
 * - pesan error yang jelas untuk parameter tanpa anotasi
 */

package com.wnr.builder

import com.wnr.annotations.Body
import com.wnr.annotations.DELETE
import com.wnr.annotations.Field
import com.wnr.annotations.FieldMap
import com.wnr.annotations.FormUrlEncoded
import com.wnr.annotations.GET
import com.wnr.annotations.Header
import com.wnr.annotations.HeaderMap
import com.wnr.annotations.Headers
import com.wnr.annotations.Mockable
import com.wnr.annotations.Multipart
import com.wnr.annotations.PATCH
import com.wnr.annotations.POST
import com.wnr.annotations.PUT
import com.wnr.annotations.Part
import com.wnr.annotations.Path
import com.wnr.annotations.Query
import com.wnr.annotations.QueryMap
import com.wnr.annotations.RetryPolicy
import com.wnr.annotations.Streaming
import com.wnr.annotations.Url
import com.wnr.core.JsonParser
import com.wnr.core.MockEngine
import com.wnr.core.RetryManager
import com.wnr.core.StreamedResponse
import com.wnr.core.WnrCallAdapter
import com.wnr.core.WnrClient
import com.wnr.core.WnrCoreConfig
import com.wnr.core.WnrResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Type
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.resume
import kotlin.reflect.KFunction
import kotlin.reflect.KParameter
import kotlin.reflect.full.findAnnotation
import kotlin.reflect.jvm.kotlinFunction

class WnrInvocationHandler(
    private val baseUrl: String
) : InvocationHandler {

    private val client: WnrClient by lazy {
        WnrClient.Builder().baseUrl(baseUrl).build()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun invoke(proxy: Any, method: Method, args: Array<out Any?>?): Any? {
        if (method.declaringClass == Any::class.java) {
            return when (method.name) {
                "toString" -> "WnrService(${method.declaringClass.simpleName} → $baseUrl)"
                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === args?.firstOrNull()
                else -> null
            }
        }

        val function = method.kotlinFunction
            ?: error("Method '${method.name}' bukan fungsi Kotlin. Gunakan interface Kotlin beranotasi.")

        val isSuspend = function.isSuspend || method.parameterTypes.lastOrNull() == Continuation::class.java
        val allArgs = args?.toList().orEmpty()
        val continuation = if (isSuspend) allArgs.lastOrNull() as? Continuation<Any?> else null
        val valueArgs = if (isSuspend) allArgs.dropLast(1) else allArgs

        val spec = HttpSpec.resolve(function)
        val request = buildRequest(spec, function, valueArgs)

        val responseType: Type? = if (isSuspend) {
            (method.genericParameterTypes.lastOrNull() as? ParameterizedType)?.actualTypeArguments?.firstOrNull()
        } else {
            method.genericReturnType
        }
        val payloadType = responseType?.let { WnrCallAdapter.payloadTypeOf(it) }
        val rawClass = responseType?.let { WnrCallAdapter.rawClassOf(it) }

        // BUG 2.1.1: fungsi yang mengembalikan `String` (bukan WnrResponse<String>)
        // dulu tetap diberi WnrResponse → ClassCastException di pemanggil.
        val returnsRawString = rawClass == String::class.java && payloadType == null

        val retryManager = spec.retryPolicy?.let { policy ->
            RetryManager(
                maxRetry = policy.attempts,
                initialDelay = policy.delayMs,
                backoffMultiplier = if (policy.backoff) 2.0 else 1.0,
                sourceTag = "${method.declaringClass.simpleName}.${method.name}"
            )
        }

        val streaming = function.findAnnotation<Streaming>() != null

        val mockBody = if (WnrCoreConfig.enableMocking && spec.mockable) {
            MockEngine.bodyFor(spec.path.ifBlank { "/" }, spec.method)
        } else {
            null
        }

        return when {
            // ---- suspend fun ----
            continuation != null -> {
                scope.launch {
                    val typed = executeTyped(request, payloadType, retryManager, mockBody, streaming)
                    val value: Any? = if (returnsRawString) unwrapString(typed) else typed
                    runCatching { continuation.resume(value) }
                }
                COROUTINE_SUSPENDED
            }

            // ---- fun ...: Flow<...> ----
            rawClass != null && Flow::class.java.isAssignableFrom(rawClass) -> flow {
                emit(executeTyped(request, payloadType, retryManager, mockBody, streaming))
            }

            // ---- fun ...: WnrResponse<T> / String (blocking) ----
            else -> WnrCallAdapter.blockOn {
                val typed = executeTyped(request, payloadType, retryManager, mockBody, streaming)
                if (returnsRawString) unwrapString(typed) else typed
            }
        }
    }

    /** Ambil body mentah untuk fungsi yang bertipe `String`. */
    private fun unwrapString(response: WnrResponse<Any?>): String = when (response) {
        is WnrResponse.Success -> response.data as? String ?: response.data.toString()
        is WnrResponse.Error -> throw IllegalStateException(
            "Request gagal (${response.code}): ${response.message}",
            response.throwable
        )
        WnrResponse.Loading -> throw IllegalStateException("Request masih berjalan (Loading).")
    }

    private suspend fun executeTyped(
        request: Request,
        payloadType: Type?,
        retryManager: RetryManager?,
        mockBody: String? = null,
        streaming: Boolean = false
    ): WnrResponse<Any?> {
        // ---- mode streaming (@Streaming) ----
        if (streaming) {
            if (payloadType != null &&
                payloadType != StreamedResponse::class.java &&
                payloadType != Any::class.java
            ) {
                return WnrResponse.Error(
                    -2,
                    "@Streaming memerlukan WnrResponse<StreamedResponse>, ditemukan ${WnrCallAdapter.readableName(payloadType)}."
                )
            }
            return when (val res = client.executeStreaming(request)) {
                is WnrResponse.Success -> WnrResponse.Success(res.data)
                is WnrResponse.Error -> WnrResponse.Error(res.code, res.message, res.throwable, res.retryAfterMs)
                WnrResponse.Loading -> WnrResponse.Loading
            }
        }

        if (mockBody != null) {
            if (payloadType == null || payloadType == String::class.java || payloadType == Any::class.java) {
                return WnrResponse.Success(mockBody)
            }
            return try {
                WnrResponse.Success(WnrCoreConfig.converter.fromJson<Any>(mockBody, payloadType))
            } catch (e: Exception) {
                // Audit 2.3.1: dulu payload mentah dikembalikan sebagai Success(String)
                // → ClassCastException di pemanggil. Sekarang error yang jelas.
                WnrResponse.Error(-2, "Gagal mem-parse mock ke ${WnrCallAdapter.readableName(payloadType)}", e)
            }
        }
        val result = client.execute(request, retryManager)
        return WnrCallAdapter.toTypedResponse(result, payloadType)
    }

    // ============================ REQUEST BUILDER ============================

    /**
     * Seam uji (internal, bukan API publik): bangun `Request` tanpa mengirim.
     * Dipakai test audit untuk membuktikan bentuk body yang benar-benar terkirim.
     */
    internal fun requestFor(function: KFunction<*>, args: List<Any?>): Request =
        buildRequest(HttpSpec.resolve(function), function, args)

    private fun buildRequest(spec: HttpSpec, function: KFunction<*>, args: List<Any?>): Request {
        val isMultipart = function.findAnnotation<Multipart>() != null

        var endpoint = spec.path
        var urlOverride: String? = null
        val queries = mutableListOf<Pair<String, String>>()
        val headers = mutableListOf<Pair<String, String>>().apply { addAll(spec.headers) }
        val pathParams = mutableListOf<Pair<String, String>>()
        val fields = mutableListOf<Pair<String, String>>()
        val parts = mutableListOf<Triple<String, String?, RequestBody>>()
        // Audit 2.3.1 (F-22): `MultipartBody.Part` (pola Retrofit paling umum) dulu
        // di-serialisasi menjadi JSON — bukan bagian multipart yang benar.
        val explicitParts = mutableListOf<MultipartBody.Part>()
        var bodyJson: String? = null

        val valueParams = function.parameters.filter { it.kind == KParameter.Kind.VALUE }
        valueParams.forEachIndexed { index, param ->
            val value = args.getOrNull(index)
            val key = param.name ?: "param$index"
            // Audit 2.3.1 (F-15 lanjutan): dulu SEMUA argumen null dilewati lebih awal,
            // sehingga @Path(null) / @Url(null) tidak pernah sampai ke validasi dan
            // placeholder `{id}` ikut terkirim. Sekarang null hanya dilewati untuk
            // anotasi yang memang boleh kosong (Query/Body/Field/Part ala Retrofit).
            val wajibTerisi = param.findAnnotation<Path>() != null || param.findAnnotation<Url>() != null
            if (value == null && !wajibTerisi) return@forEachIndexed

            when {
                // Audit 2.3.1 (F-15): nilai null pada @Url/@Path dulu menghasilkan URL
                // aneh (placeholder `{id}` ikut terkirim) dan pesan error yang membingungkan.
                param.findAnnotation<Url>() != null -> {
                    requireNotNull(value) {
                        "@Url pada parameter '$key' tidak boleh null (fungsi '${function.name}')."
                    }
                    urlOverride = value.toString()
                }

                param.findAnnotation<QueryMap>() != null ->
                    asStringMap(value!!, "@QueryMap", key).forEach { (k, v) -> queries += k to v.toString() }

                param.findAnnotation<FieldMap>() != null ->
                    asStringMap(value!!, "@FieldMap", key).forEach { (k, v) -> fields += k to v.toString() }

                param.findAnnotation<HeaderMap>() != null ->
                    asStringMap(value!!, "@HeaderMap", key).forEach { (k, v) -> headers += k to v.toString() }

                param.findAnnotation<Query>() != null ->
                    queries += (param.findAnnotation<Query>()!!.name.ifBlank { key }) to value.toString()

                // BUG 2.1.1: nilai @Path tidak di-encode (spasi/slash merusak URL)
                param.findAnnotation<Path>() != null -> {
                    requireNotNull(value) {
                        "@Path '$key' pada '${function.name}' tidak boleh null — placeholder di URL akan tersisa."
                    }
                    val placeholder = param.findAnnotation<Path>()!!.name.ifBlank { key }
                    require("{$placeholder}" in endpoint) {
                        "Placeholder {$placeholder} tidak ada di path '${spec.path}' (fungsi '${function.name}')."
                    }
                    pathParams += placeholder to encode(value.toString())
                }

                param.findAnnotation<Header>() != null ->
                    headers += (param.findAnnotation<Header>()!!.name.ifBlank { key }) to value.toString()

                param.findAnnotation<Body>() != null ->
                    bodyJson = when (value) {
                        is String -> value
                        is com.google.gson.JsonElement -> value.toString()
                        else -> JsonParser.toJson(value)
                    }

                param.findAnnotation<Field>() != null ->
                    fields += (param.findAnnotation<Field>()!!.name.ifBlank { key }) to value.toString()

                param.findAnnotation<Part>() != null -> {
                    require(isMultipart) {
                        "@Part hanya boleh dipakai bersama @Multipart (fungsi '${function.name}')."
                    }
                    if (value is MultipartBody.Part) {
                        explicitParts += value
                    } else {
                        val name = param.findAnnotation<Part>()!!.name.ifBlank { key }
                        parts += toPart(name, value!!)
                    }
                }

                else -> throw IllegalStateException(
                    "Parameter '${param.name}' pada ${function.name}() tidak diberi anotasi. " +
                        "Tambahkan @Query/@QueryMap/@Path/@Header/@HeaderMap/@Body/@Field/@Part/@Url."
                )
            }
        }

        // BUG 2.1.1: @Field tanpa @FormUrlEncoded dulu diabaikan diam-diam.
        if (fields.isNotEmpty() && !spec.formUrlEncoded) {
            throw IllegalStateException(
                "@Field/@FieldMap pada '${function.name}' memerlukan @FormUrlEncoded."
            )
        }

        // BUG 2.1.1: @Body pada GET/HEAD dulu baru gagal di OkHttp dengan pesan teknis.
        if (bodyJson != null && spec.method in METHODS_WITHOUT_BODY) {
            throw IllegalStateException(
                "@Body tidak didukung untuk ${spec.method} pada '${function.name}'."
            )
        }

        pathParams.forEach { (name, value) -> endpoint = endpoint.replace("{$name}", value) }
        val finalPath = urlOverride ?: endpoint
        val url = buildUrl(finalPath, queries)

        val builder = Request.Builder().url(url)
        headers.forEach { (name, value) -> builder.header(name, value) }

        val body: RequestBody? = when {
            isMultipart -> {
                val multipart = MultipartBody.Builder().setType(MultipartBody.FORM)
                explicitParts.forEach { multipart.addPart(it) }
                parts.forEach { (name, fileName, partBody) ->
                    multipart.addFormDataPart(name, fileName, partBody)
                }
                multipart.build()
            }
            spec.formUrlEncoded -> {
                val form = FormBody.Builder()
                fields.forEach { (name, value) -> form.add(name, value) }
                form.build()
            }
            bodyJson != null -> bodyJson!!.toRequestBody(JSON)
            spec.method in METHODS_REQUIRING_BODY -> "{}".toRequestBody(JSON)
            else -> null
        }

        return builder.method(spec.method, body).build()
    }

    /** Ubah nilai parameter @Part apa pun menjadi RequestBody. */
    private fun toPart(name: String, value: Any): Triple<String, String?, RequestBody> = when (value) {
        is RequestBody -> Triple(name, null, value)
        is File -> Triple(name, value.name, value.asRequestBody(mimeOf(value)))
        is ByteArray -> Triple(name, "$name.bin", value.toRequestBody("application/octet-stream".toMediaTypeOrNull()))
        is String -> Triple(name, null, value.toRequestBody("text/plain; charset=utf-8".toMediaTypeOrNull()))
        else -> Triple(
            name,
            null,
            JsonParser.toJson(value).toRequestBody(JSON)
        )
    }

    private fun mimeOf(file: File): okhttp3.MediaType? = when (file.extension.lowercase()) {
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "pdf" -> "application/pdf"
        "json" -> "application/json"
        "mp4" -> "video/mp4"
        "zip" -> "application/zip"
        else -> "application/octet-stream"
    }.toMediaTypeOrNull()

    @Suppress("UNCHECKED_CAST")
    private fun asStringMap(value: Any, annotation: String, paramName: String): Map<String, Any?> {
        require(value is Map<*, *>) {
            "$annotation pada parameter '$paramName' harus bertipe Map<String, *> (ditemukan: ${value::class.simpleName})."
        }
        // BUG 2.1.1: nilai null dulu menjadi string "null" di query/header/form.
        return (value as Map<*, *>).entries
            .filter { it.value != null }
            .associate { it.key.toString() to it.value }
    }

    private fun buildUrl(endpoint: String, queries: List<Pair<String, String>>): String {
        val base = when {
            endpoint.startsWith("http://") || endpoint.startsWith("https://") -> endpoint
            endpoint.isEmpty() -> baseUrl.trimEnd('/')
            else -> baseUrl.trimEnd('/') + "/" + endpoint.trimStart('/')
        }
        if (queries.isEmpty()) return base

        val encoded = queries.joinToString("&") { (key, value) ->
            "${encode(key)}=${encode(value)}"
        }
        val separator = if (base.contains('?')) "&" else "?"
        return base + separator + encoded
    }

    private fun encode(value: String): String =
        java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    // ============================ HTTP SPEC ============================

    private data class HttpSpec(
        val method: String,
        val path: String,
        val headers: List<Pair<String, String>>,
        val formUrlEncoded: Boolean,
        val retryPolicy: RetryPolicy?,
        val mockable: Boolean
    ) {
        companion object {
            fun resolve(function: KFunction<*>): HttpSpec {
                val candidates = listOfNotNull(
                    function.findAnnotation<GET>()?.let { "GET" to it.path },
                    function.findAnnotation<POST>()?.let { "POST" to it.path },
                    function.findAnnotation<PUT>()?.let { "PUT" to it.path },
                    function.findAnnotation<DELETE>()?.let { "DELETE" to it.path },
                    function.findAnnotation<PATCH>()?.let { "PATCH" to it.path }
                )

                require(candidates.isNotEmpty()) {
                    "Tidak ada anotasi HTTP (@GET/@POST/...) pada '${function.name}'."
                }
                require(candidates.size == 1) {
                    "Lebih dari satu anotasi HTTP pada '${function.name}': ${candidates.map { it.first }}."
                }

                val headers = function.findAnnotation<Headers>()?.value
                    ?.mapNotNull { raw ->
                        val parts = raw.split(":", limit = 2)
                        if (parts.size == 2) parts[0].trim() to parts[1].trim() else null
                    }
                    .orEmpty()

                return HttpSpec(
                    method = candidates.first().first,
                    path = candidates.first().second,
                    headers = headers,
                    formUrlEncoded = function.findAnnotation<FormUrlEncoded>() != null,
                    retryPolicy = function.findAnnotation<RetryPolicy>(),
                    mockable = function.findAnnotation<Mockable>() != null
                )
            }
        }
    }

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaTypeOrNull()
        val METHODS_REQUIRING_BODY = setOf("POST", "PUT", "PATCH")
        val METHODS_WITHOUT_BODY = setOf("GET", "HEAD", "DELETE")
    }
}
