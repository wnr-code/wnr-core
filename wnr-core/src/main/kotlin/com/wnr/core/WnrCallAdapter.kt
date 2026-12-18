/**
 * Nama File    : WnrCallAdapter.kt
 * Versi        : v3.1.0-AuditFix
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * Utilitas untuk menyesuaikan hasil HTTP dengan tipe kembalian method interface:
 * - `suspend fun ...: WnrResponse<T>`  (ditangani WnrInvocationHandler)
 * - `fun ...: WnrResponse<T>`          (blocking)
 * - `fun ...: Flow<WnrResponse<T>>`    (reaktif)
 *
 * Catatan audit (2026-12), BUG yang diperbaiki:
 * 1. Dulu hanya membandingkan `KClass` sehingga `WnrResponse<List<User>>` tidak
 *    pernah dikenali pada method `suspend` (tipe JVM-nya `Object`) → selalu
 *    melempar "Return type tidak didukung". Sekarang memakai `java.lang.reflect.Type`
 *    sehingga tipe generik benar-benar terbaca.
 * 2. Body response sekarang otomatis diparse ke model (sebelumnya selalu String).
 */

package com.wnr.core

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Type

object WnrCallAdapter {

    /**
     * Adaptasi eksekusi ke tipe kembalian method.
     * @param returnType tipe kembalian efektif (untuk `suspend fun`, gunakan tipe
     *        argumen `Continuation`, lihat [WnrInvocationHandler])
     */
    suspend fun adaptCall(returnType: Type, executor: suspend () -> WnrResponse<String>): Any {
        val raw = rawClassOf(returnType)

        return when {
            raw != null && Flow::class.java.isAssignableFrom(raw) -> {
                val payload = payloadTypeOf(returnType)
                flow {
                    emit(toTypedResponse(runCatchingSuspend(executor), payload))
                }
            }

            raw == WnrResponse::class.java -> {
                val payload = payloadTypeOf(returnType)
                toTypedResponse(runCatchingSuspend(executor), payload)
            }

            raw == String::class.java -> runCatchingSuspend(executor).let {
                if (it is WnrResponse.Success) it.data else throw IllegalStateException("Request gagal: ${(it as? WnrResponse.Error)?.message}")
            }

            else -> throw IllegalArgumentException(
                "Return type tidak didukung: ${raw?.simpleName}. " +
                    "Gunakan WnrResponse<T>, Flow<WnrResponse<T>>, atau String."
            )
        }
    }

    /** Tipe payload di dalam `WnrResponse<T>` / `Flow<WnrResponse<T>>`. */
    fun payloadTypeOf(type: Type): Type? {
        val raw = rawClassOf(type) ?: return null
        if (raw == WnrResponse::class.java) {
            return (type as? ParameterizedType)?.actualTypeArguments?.firstOrNull()
        }
        if (Flow::class.java.isAssignableFrom(raw)) {
            val inner = (type as? ParameterizedType)?.actualTypeArguments?.firstOrNull() ?: return null
            return payloadTypeOf(inner)
        }
        return null
    }

    /** Ubah hasil mentah (String) menjadi `WnrResponse<Any?>` dengan payload terparse. */
    fun toTypedResponse(result: WnrResponse<String>, payloadType: Type?): WnrResponse<Any?> {
        return when (result) {
            is WnrResponse.Success -> {
                if (payloadType == null || payloadType == String::class.java || payloadType == Any::class.java) {
                    WnrResponse.Success(result.data)
                } else {
                    try {
                        WnrResponse.Success(WnrCoreConfig.converter.fromJson<Any>(result.data, payloadType))
                    } catch (e: Exception) {
                        WnrResponse.Error(-2, "Gagal mem-parse response ke ${readableName(payloadType)}", e)
                    }
                }
            }
            is WnrResponse.Error -> WnrResponse.Error(result.code, result.message, result.throwable, result.retryAfterMs)
            WnrResponse.Loading -> WnrResponse.Loading
        }
    }

    private suspend fun runCatchingSuspend(executor: suspend () -> WnrResponse<String>): WnrResponse<String> =
        try {
            executor()
        } catch (e: Exception) {
            WnrResponse.Error(-1, e.message ?: "Terjadi kesalahan", e)
        }

    internal fun rawClassOf(type: Type): Class<*>? = when (type) {
        is Class<*> -> type
        is ParameterizedType -> type.rawType as? Class<*>
        else -> null
    }

    internal fun readableName(type: Type): String = when (type) {
        is Class<*> -> type.simpleName
        is ParameterizedType -> "${(type.rawType as? Class<*>)?.simpleName}<${type.actualTypeArguments.joinToString(", ") { readableName(it) }}>"
        else -> type.typeName
    }

    /** Versi blocking untuk method non-suspend (jangan dipanggil di main thread Android). */
    internal fun <T> blockOn(block: suspend () -> T): T = runBlocking { block() }
}
