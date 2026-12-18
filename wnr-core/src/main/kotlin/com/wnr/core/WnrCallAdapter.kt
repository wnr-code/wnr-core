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
import java.lang.reflect.TypeVariable
import java.lang.reflect.WildcardType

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

    /**
     * Tipe payload di dalam `WnrResponse<T>` / `Flow<WnrResponse<T>>`.
     *
     * BUG 2.1.1: untuk fungsi `suspend`, JVM menghasilkan `Continuation<? super T>`,
     * sehingga tipenya berupa [WildcardType]. Dulu `payloadTypeOf` mengembalikan
     * `null` → body SELALU dikembalikan sebagai String mentah, bukan model.
     */
    fun payloadTypeOf(type: Type): Type? {
        val raw = rawClassOf(type) ?: return null
        val normalized = unwrap(type)
        if (raw == WnrResponse::class.java) {
            return (normalized as? ParameterizedType)?.actualTypeArguments?.firstOrNull()?.let { unwrap(it) }
        }
        if (Flow::class.java.isAssignableFrom(raw)) {
            val inner = (normalized as? ParameterizedType)?.actualTypeArguments?.firstOrNull() ?: return null
            return payloadTypeOf(inner)
        }
        return null
    }

    /**
     * Lepaskan `? extends T`, `? super T`, dan type variable menjadi tipe nyata.
     *
     * Penting: `Continuation<? super T>` menghasilkan wildcard **contravariant**
     * yang tipe sebenarnya ada di `lowerBounds`, bukan `upperBounds` (yang hanya
     * `Object`). Mengabaikan hal ini membuat payload type selalu `null`.
     */
    internal fun unwrap(type: Type): Type = when (type) {
        is WildcardType -> {
            val lower = type.lowerBounds.firstOrNull()
            val upper = type.upperBounds.firstOrNull()
            when {
                lower != null && lower != Any::class.java -> unwrap(lower)
                upper != null && upper != Any::class.java -> unwrap(upper)
                else -> type
            }
        }
        is TypeVariable<*> -> type.bounds.firstOrNull()?.let { unwrap(it) } ?: type
        else -> type
    }

    /** Ubah hasil mentah (String) menjadi `WnrResponse<Any?>` dengan payload terparse. */
    fun toTypedResponse(result: WnrResponse<String>, payloadType: Type?): WnrResponse<Any?> {
        return when (result) {
            is WnrResponse.Success -> when {
                // Tanpa payload / payload mentah → kirim apa adanya.
                payloadType == null || payloadType == String::class.java || payloadType == Any::class.java ->
                    WnrResponse.Success(result.data)

                // Audit 2.3.1 (F-09): `WnrResponse<Unit>` (umum untuk DELETE/204 tanpa
                // body) dulu dicoba diparse → selalu Error(-2). Sekarang dianggap sukses.
                payloadType == Unit::class.java || payloadType == java.lang.Void::class.java ->
                    WnrResponse.Success(Unit)

                // Body kosong untuk payload non-String: jangan kembalikan `Success(null)`
                // (melanggar tipe non-null); laporkan error yang jelas.
                result.data.isBlank() -> WnrResponse.Error(
                    -2,
                    "Body response kosong, tidak bisa diparse ke ${readableName(payloadType)}"
                )

                else -> try {
                    WnrResponse.Success(WnrCoreConfig.converter.fromJson<Any>(result.data, payloadType))
                } catch (e: Exception) {
                    WnrResponse.Error(-2, "Gagal mem-parse response ke ${readableName(payloadType)}", e)
                }
            }
            is WnrResponse.Error -> WnrResponse.Error(result.code, result.message, result.throwable, result.retryAfterMs)
            WnrResponse.Loading -> WnrResponse.Loading
        }
    }

    private suspend fun runCatchingSuspend(executor: suspend () -> WnrResponse<String>): WnrResponse<String> =
        try {
            executor()
        } catch (e: kotlinx.coroutines.CancellationException) {
            // Audit 2.3.1 (F-08): pembatalan coroutine harus tetap menjadi pembatalan,
            // bukan berubah menjadi WnrResponse.Error (structured concurrency rusak).
            throw e
        } catch (e: Exception) {
            WnrResponse.Error(-1, e.message ?: "Terjadi kesalahan", e)
        }

    internal fun rawClassOf(type: Type): Class<*>? = when (val t = unwrap(type)) {
        is Class<*> -> t
        is ParameterizedType -> t.rawType as? Class<*>
        else -> null
    }

    internal fun readableName(type: Type): String = when (val t = unwrap(type)) {
        is Class<*> -> t.simpleName
        is ParameterizedType ->
            "${(t.rawType as? Class<*>)?.simpleName}<${t.actualTypeArguments.joinToString(", ") { readableName(it) }}>"
        else -> t.typeName
    }

    /** Versi blocking untuk method non-suspend (jangan dipanggil di main thread Android). */
    internal fun <T> blockOn(block: suspend () -> T): T = runBlocking { block() }
}
