/**
 * Nama File    : WnrInvocationHandler.kt
 * Versi        : v3.2.0-AnnoEngineX-RetryAware
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 * Dibantu oleh : Intelligent AI Development Supreme AI-X
 *
 * Deskripsi    :
 * Handler dinamis untuk memproses method interface yang diberi anotasi seperti @GET, @POST, dll.
 * Kini mendukung parsing anotasi @RetryPolicy untuk mengatur percobaan ulang otomatis.
 */

 package com.wnr.builder

 import com.wnr.annotations.*
 import com.wnr.core.*
 import kotlinx.coroutines.runBlocking
 import java.lang.reflect.InvocationHandler
 import java.lang.reflect.Method
 import kotlin.reflect.KClass
 import kotlin.reflect.full.findAnnotation
 import kotlin.reflect.jvm.kotlinFunction
 
 class WnrInvocationHandler(
     private val baseUrl: String
 ) : InvocationHandler {
 
     override fun invoke(proxy: Any, method: Method, args: Array<out Any>?): Any? {
         if (method.declaringClass == Any::class.java) {
             return method.invoke(this, *(args ?: emptyArray()))
         }
 
         val kotlinMethod = method.kotlinFunction
             ?: error("Fungsi tidak dikenali sebagai Kotlin function: ${method.name}")
 
         // Deteksi anotasi HTTP
         val httpMethodAnnotation = listOfNotNull(
             kotlinMethod.findAnnotation<GET>()?.let { "GET" to it.path },
             kotlinMethod.findAnnotation<POST>()?.let { "POST" to it.path },
             kotlinMethod.findAnnotation<PUT>()?.let { "PUT" to it.path },
             kotlinMethod.findAnnotation<DELETE>()?.let { "DELETE" to it.path },
             kotlinMethod.findAnnotation<PATCH>()?.let { "PATCH" to it.path }
         ).firstOrNull() ?: error("Tidak ada anotasi HTTP (GET/POST/...) di '${method.name}'")
 
         val builder = when (httpMethodAnnotation.first) {
             "GET" -> WnrRequest.get(httpMethodAnnotation.second, baseUrl)
             "POST" -> WnrRequest.post(httpMethodAnnotation.second, baseUrl)
             "PUT" -> WnrRequest.put(httpMethodAnnotation.second, baseUrl)
             "DELETE" -> WnrRequest.delete(httpMethodAnnotation.second, baseUrl)
             "PATCH" -> WnrRequest.patch(httpMethodAnnotation.second, baseUrl)
             else -> error("Metode HTTP tidak dikenali: ${httpMethodAnnotation.first}")
         }
 
         args?.forEachIndexed { index, value ->
             val param = kotlinMethod.parameters.getOrNull(index + 1) ?: return@forEachIndexed
             param.findAnnotation<Query>()?.let { builder.addQuery(it.name, value.toString()) }
             param.findAnnotation<Header>()?.let { builder.addHeader(it.name, value.toString()) }
             param.findAnnotation<Body>()?.let { builder.body(value.toString()) }
         }
 
         val request = builder.build()
         val returnType: KClass<*> = method.returnType.kotlin
 
         return WnrCallAdapter.adaptCall(returnType) {
             val retryConfig = kotlinMethod.findAnnotation<RetryPolicy>()
             executeWithRetryPolicy(request, retryConfig)
         }
     }
 
     /**
      * Eksekusi HTTP dengan dukungan CircuitBreaker + RetryPolicy dinamis
      */
     private suspend fun executeWithRetryPolicy(
         request: okhttp3.Request,
         policy: RetryPolicy?
     ): WnrResponse<String> {
         val retryManager = if (policy != null) {
             RetryManager(
                 maxRetry = policy.attempts,
                 initialDelay = policy.delayMs,
                 backoffMultiplier = if (policy.backoff) 2.0 else 1.0
             )
         } else {
             RetryManager() // default config
         }
 
         return CircuitBreaker.run {
             retryManager.executeWithRetry {
                 val client = WnrClient.Builder()
                     .baseUrl(baseUrl)
                     .enableLogging(WnrCoreConfig.enableLogging)
                     .build()
 
                 val response = client.requestRaw(request)
                 val body = response.body?.string() ?: ""
 
                 if (response.isSuccessful) WnResponse.Success(body)
                 else WnResponse.Error(response.code, body)
             }
         }
     }
 }
 