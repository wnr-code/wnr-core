/**
 * Nama File    : WnrResponse.kt
 * Versi        : v3.0.0 (wnr-core 2.0.0)
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * Sealed class hasil pemanggilan API: Success, Error, Loading.
 * Didesain untuk ViewModel, StateFlow, LiveData, dan Compose UI.
 *
 * Baru di 2.0.0: `flatMap`, `recover`, `getOrElse`, `peek`, `toResult`.
 */

package com.wnr.core

/**
 * State hasil response data dari jaringan atau proses async.
 */
sealed class WnrResponse<out T> {

    /** Data berhasil diterima. */
    data class Success<T>(val data: T) : WnrResponse<T>()

    /**
     * Terjadi kesalahan saat mengambil data.
     * @param code kode HTTP atau kode lokal (-1 koneksi, -2 parsing, -999 circuit breaker)
     * @param message pesan siap tampil
     * @param throwable opsional, untuk debug/log
     */
    data class Error<T>(
        val code: Int,
        val message: String,
        val throwable: Throwable? = null,
        /**
         * Saran jeda dari server (header `Retry-After`) dalam milidetik.
         * Dipakai [RetryManager] agar retry mengikuti kemauan server.
         */
        val retryAfterMs: Long? = null
    ) : WnrResponse<T>()

    /** Proses sedang berlangsung. */
    object Loading : WnrResponse<Nothing>()

    // ============================ STATUS ============================

    fun isSuccess(): Boolean = this is Success

    fun isError(): Boolean = this is Error

    fun isLoading(): Boolean = this is Loading

    /** Ambil data bila sukses, null bila tidak. */
    fun getOrNull(): T? = if (this is Success) data else null

    /**
     * Ambil throwable bila error, null bila bukan error.
     * (Dulu `getThrowable()` — bentrok JVM dengan getter `throwable`.)
     */
    fun throwableOrNull(): Throwable? = if (this is Error) throwable else null

    /** Ambil data bila sukses, atau [default] bila error/loading. */
    fun getOrElse(default: @UnsafeVariance T): T = when (this) {
        is Success -> data
        else -> default
    }

    /** Ambil data atau melempar exception. */
    fun getOrThrow(): T = when (this) {
        is Success -> data
        is Error -> throw IllegalStateException("Request error: $message", throwable)
        is Loading -> throw IllegalStateException("Masih loading, tidak bisa ambil data")
    }

    /** Ubah menjadi [Result] Kotlin standar agar mudah dipakai di pipeline lain. */
    fun toResult(): Result<T> = when (this) {
        is Success -> Result.success(data)
        is Error -> Result.failure(throwable ?: IllegalStateException("Request error ($code): $message"))
        is Loading -> Result.failure(IllegalStateException("Masih loading"))
    }

    // ============================ TRANSFORMASI ============================

    /** Transformasi isi Success. */
    inline fun <R> map(transform: (T) -> R): WnrResponse<R> = when (this) {
        is Success -> Success(transform(data))
        is Error -> Error(code, message, throwable, retryAfterMs)
        is Loading -> Loading
    }

    /** Transformasi yang juga mengembalikan [WnrResponse] (rantai request). */
    inline fun <R> flatMap(transform: (T) -> WnrResponse<R>): WnrResponse<R> = when (this) {
        is Success -> transform(data)
        is Error -> Error(code, message, throwable, retryAfterMs)
        is Loading -> Loading
    }

    /** Sediakan nilai pengganti saat error (Loading tetap Loading). */
    inline fun recover(handler: (code: Int, message: String) -> @UnsafeVariance T): WnrResponse<T> = when (this) {
        is Success -> this
        is Error -> Success(handler(code, message))
        is Loading -> Loading
    }

    /** Ubah pesan/kode error tanpa menyentuh data sukses. */
    inline fun mapError(transform: (code: Int, message: String) -> Pair<Int, String>): WnrResponse<T> =
        when (this) {
            is Success -> this
            is Error -> {
                val (newCode, newMessage) = transform(code, message)
                Error(newCode, newMessage, throwable, retryAfterMs)
            }
            is Loading -> Loading
        }

    /** Efek samping pada data tanpa mengubah state (untuk log/analytics). */
    inline fun peek(action: (T) -> Unit): WnrResponse<T> {
        if (this is Success) action(data)
        return this
    }

    /** Gabungkan dua hasil; sukses hanya jika keduanya sukses. */
    fun <R> zip(other: WnrResponse<R>): WnrResponse<Pair<T, R>> = when {
        this is Success && other is Success -> Success(data to other.data)
        // Audit 2.3.1 (F-25): `retryAfterMs` dulu hilang saat digabung.
        this is Error && other is Error -> Error(code, message, throwable, retryAfterMs ?: other.retryAfterMs)
        this is Error -> Error(code, message, throwable, retryAfterMs)
        other is Error -> Error(other.code, other.message, other.throwable, other.retryAfterMs)
        else -> Loading
    }
}
