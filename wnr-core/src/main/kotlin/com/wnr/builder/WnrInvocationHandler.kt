/**
 * Nama File    : WnrInvocationHandler.kt
 * Versi        : v3.3.0-AuditFix
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 *
 * Deskripsi    :
 * Engine dynamic proxy untuk interface API beranotasi (@GET/@POST/@Query/@Path/
 * @Header/@Body/@Field/@Headers/@RetryPolicy).
 *
 * Catatan audit (2026-12), BUG yang diperbaiki:
 * 1. Typo `WnResponse` (harus `WnrResponse`) dan pemanggilan `client.requestRaw()`
 *    yang tidak pernah ada → library tidak bisa dikompilasi sama sekali.
 * 2. `suspend fun` sebelumnya SELALU gagal: tipe return JVM-nya `Object` sehingga
 *    adapter melempar "Return type tidak didukung". Sekarang suspend benar-benar
 *    didukung (resume Continuation, tanpa memblokir thread pemanggil).
 * 3. `@Path` dan `@Headers` sebelumnya diabaikan; `@Body` mengirim `toString()`
 *    (bukan JSON). Sekarang semuanya berfungsi, termasuk `@Field` + `@FormUrlEncoded`.
 * 4. Response kini otomatis diparse ke tipe generik yang diminta.
 * 5. Klien dibuat sekali per service (dulu: satu OkHttpClient baru untuk setiap request).
 */

package com.wnr.builder

import com.wnr.annotations.Body
import com.wnr.annotations.DELETE
import com.wnr.annotations.Field
import com.wnr.annotations.FormUrlEncoded
import com.wnr.annotations.GET
import com.wnr.annotations.Header
import com.wnr.annotations.Headers
import com.wnr.annotations.Multipart
import com.wnr.annotations.PATCH
import com.wnr.annotations.POST
import com.wnr.annotations.PUT
import com.wnr.annotations.Part
import com.wnr.annotations.Path
import com.wnr.annotations.Query
import com.wnr.annotations.RetryPolicy
import com.wnr.core.JsonParser
import com.wnr.core.RetryManager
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
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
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

        val retryManager = spec.retryPolicy?.let { policy ->
            RetryManager(
                maxRetry = policy.attempts,
                initialDelay = policy.delayMs,
                backoffMultiplier = if (policy.backoff) 2.0 else 1.0,
                sourceTag = "${serviceName(method)}.${method.name}"
            )
        }

        return when {
            // ---- suspend fun ----
            continuation != null -> {
                scope.launch {
                    val typed = executeTyped(request, payloadType, retryManager)
                    runCatching { continuation.resume(typed) }
                }
                COROUTINE_SUSPENDED
            }

            // ---- fun ...: Flow<...> ----
            rawClass != null && Flow::class.java.isAssignableFrom(rawClass) -> flow {
                emit(executeTyped(request, payloadType, retryManager))
            }

            // ---- fun ...: WnrResponse<T> / String (blocking) ----
            else -> WnrCallAdapter.blockOn { executeTyped(request, payloadType, retryManager) }
        }
    }

    private suspend fun executeTyped(
        request: Request,
        payloadType: Type?,
        retryManager: RetryManager?
    ): WnrResponse<Any?> {
        val result = client.execute(request, retryManager)
        return WnrCallAdapter.toTypedResponse(result, payloadType)
    }

    // ============================ REQUEST BUILDER ============================

    private fun buildRequest(spec: HttpSpec, function: KFunction<*>, args: List<Any?>): Request {
        if (function.findAnnotation<Multipart>() != null ||
            function.parameters.any { it.findAnnotation<Part>() != null }
        ) {
            throw UnsupportedOperationException(
                "@Multipart/@Part belum didukung. Gunakan WnrClient.uploadFile() untuk upload file."
            )
        }

        var endpoint = spec.path
        val queries = mutableListOf<Pair<String, String>>()
        val headers = mutableListOf<Pair<String, String>>().apply { addAll(spec.headers) }
        val pathParams = mutableListOf<Pair<String, String>>()
        val fields = mutableListOf<Pair<String, String>>()
        var bodyJson: String? = null

        val valueParams = function.parameters.filter { it.kind == KParameter.Kind.VALUE }
        valueParams.forEachIndexed { index, param ->
            val value = args.getOrNull(index) ?: return@forEachIndexed
            val key = param.name ?: "param$index"

            when {
                param.findAnnotation<Query>() != null ->
                    queries += (param.findAnnotation<Query>()!!.name.ifBlank { key }) to value.toString()

                param.findAnnotation<Path>() != null ->
                    pathParams += (param.findAnnotation<Path>()!!.name.ifBlank { key }) to value.toString()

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

                else -> throw IllegalStateException(
                    "Parameter '${param.name}' pada ${function.name}() tidak diberi anotasi. " +
                        "Tambahkan @Query, @Path, @Header, @Body, atau @Field."
                )
            }
        }

        pathParams.forEach { (name, value) -> endpoint = endpoint.replace("{$name}", value) }
        val url = buildUrl(endpoint, queries)

        val builder = Request.Builder().url(url)
        headers.forEach { (name, value) -> builder.header(name, value) }

        val body: RequestBody? = when {
            spec.formUrlEncoded -> {
                val form = FormBody.Builder()
                fields.forEach { (name, value) -> form.add(name, value) }
                form.build()
            }
            bodyJson != null -> bodyJson!!.toRequestBody(JSON)
            spec.method in METHODS_REQUIRING_BODY && spec.method != "GET" -> "{}".toRequestBody(JSON)
            else -> null
        }

        return builder.method(spec.method, body).build()
    }

    private fun buildUrl(endpoint: String, queries: List<Pair<String, String>>): String {
        val base = when {
            endpoint.startsWith("http://") || endpoint.startsWith("https://") -> endpoint
            endpoint.isEmpty() -> baseUrl.trimEnd('/')
            else -> baseUrl.trimEnd('/') + "/" + endpoint.trimStart('/')
        }
        if (queries.isEmpty()) return base

        val encoded = queries.joinToString("&") { (key, value) ->
            "${java.net.URLEncoder.encode(key, "UTF-8")}=${java.net.URLEncoder.encode(value, "UTF-8")}"
        }
        val separator = if (base.contains('?')) "&" else "?"
        return base + separator + encoded
    }

    private fun serviceName(method: Method): String =
        method.declaringClass.simpleName.ifBlank { "WnrService" }

    // ============================ HTTP SPEC ============================

    private data class HttpSpec(
        val method: String,
        val path: String,
        val headers: List<Pair<String, String>>,
        val formUrlEncoded: Boolean,
        val retryPolicy: RetryPolicy?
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
                    retryPolicy = function.findAnnotation<RetryPolicy>()
                )
            }
        }
    }

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaTypeOrNull()
        val METHODS_REQUIRING_BODY = setOf("POST", "PUT", "PATCH")
    }
}
