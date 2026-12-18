/**
 * Nama File    : MockEngine.kt
 * Versi        : v1.0.0 (baru di wnr-core 2.0.0)
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * Mesin mock bawaan — akhirnya `@Mockable` dan `WnrCoreConfig.enableMocking`
 * benar-benar berfungsi. Bisa dipakai untuk demo aplikasi tanpa backend,
 * screenshot test, atau pengujian manual di device.
 *
 * Contoh:
 * ```
 * WnrCoreConfig.enableMocking = true
 * MockEngine.rule(path = "/users", body = """[{"id":1,"name":"Ani"}]""")
 * MockEngine.rule(path = "/login", method = "POST", status = 401, body = """{"message":"salah"}""")
 *
 * // Semua request ke /users akan dijawab dari rule di atas (tanpa jaringan).
 * val res = api.getUsers()
 * MockEngine.takeRequests()   // untuk memeriksa request apa yang masuk
 * ```
 */

package com.wnr.core

import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.util.concurrent.atomic.AtomicInteger

/** Aturan jawaban palsu untuk satu pola URL. */
data class MockRule(
    val path: String,
    val method: String? = null,
    val status: Int = 200,
    val body: String = "{}",
    val headers: Map<String, String> = emptyMap(),
    val delayMs: Long = 0L,
    /** -1 = tanpa batas; nilai lain = berapa kali rule ini masih boleh dipakai. */
    val times: Int = -1
) {
    internal val used = AtomicInteger(0)

    internal fun isAvailable(): Boolean = times < 0 || used.get() < times

    internal fun consume() {
        used.incrementAndGet()
    }
}

object MockEngine {

    private val lock = Any()
    private val rules = mutableListOf<MockRule>()
    private val recorded = mutableListOf<RecordedCall>()

    /** Data request yang pernah masuk saat mode mock aktif (untuk assertion). */
    data class RecordedCall(
        val method: String,
        val url: String,
        val headers: Map<String, String>,
        val body: String?
    )

    /** Tambahkan aturan mock. Rule yang lebih baru diprioritaskan. */
    fun rule(
        path: String,
        method: String? = null,
        status: Int = 200,
        body: String = "{}",
        headers: Map<String, String> = emptyMap(),
        delayMs: Long = 0L,
        times: Int = -1
    ): MockRule = synchronized(lock) {
        val created = MockRule(path, method, status, body, headers, delayMs, times)
        rules.add(0, created)
        created
    }

    /** Rule sukses berisi JSON. */
    fun json(path: String, body: String, method: String? = null): MockRule =
        rule(path = path, method = method, body = body)

    /** Rule error. */
    fun error(path: String, status: Int = 500, body: String = """{"message":"error"}""", method: String? = null): MockRule =
        rule(path = path, method = method, status = status, body = body)

    /** Hapus semua rule dan rekaman request. */
    fun reset() = synchronized(lock) {
        rules.clear()
        recorded.clear()
    }

    /** Cari rule yang cocok (path dicocokkan sebagai akhiran **utuh segmen**, query diabaikan). */
    fun match(method: String, url: String): MockRule? = synchronized(lock) {
        val pathOnly = url.substringBefore('?')
        val found = rules.firstOrNull { rule ->
            rule.isAvailable() &&
                (rule.method == null || rule.method.equals(method, ignoreCase = true)) &&
                matchesPath(pathOnly, rule.path)
        }
        found?.consume()
        found
    }

    /**
     * Jawab request dari rule (dipakai WnrClient saat mocking aktif).
     * @return body & status, atau null bila tidak ada rule yang cocok
     */
    fun respond(request: Request): Pair<Int, String>? {
        val rule = match(request.method, request.url.toString()) ?: return null
        if (rule.delayMs > 0) Thread.sleep(rule.delayMs)
        record(request)
        return rule.status to rule.body
    }

    /**
     * Audit 2.3.1 (F-02): dulu hanya `endsWith(rule.path)`, sehingga rule `"/user"`
     * juga cocok untuk `"/superuser"` dan rule `"users"` cocok untuk `"/notusers"`.
     * Sekarang akhiran harus berada di batas segmen path.
     */
    internal fun matchesPath(pathOnly: String, rulePath: String): Boolean {
        if (pathOnly == rulePath) return true
        if (rulePath.isEmpty() || !pathOnly.endsWith(rulePath)) return false
        val boundary = pathOnly.length - rulePath.length
        if (boundary <= 0) return false
        // Rule yang diawali '/' sudah membawa pemisah segmen sendiri
        // (`/api/user` cocok dengan rule `/user`). Rule tanpa '/' (mis. `users`)
        // hanya cocok bila didahului '/' — bukan potongan kata (`/notusers`).
        if (rulePath.startsWith("/")) return true
        return pathOnly[boundary - 1] == '/'
    }

    /** Body mock untuk [path] tertentu (dipakai proxy `@Mockable`). */
    fun bodyFor(path: String, method: String = "GET"): String? = match(method, path)?.body

    /** Interceptor OkHttp untuk memakai mock pada client apa pun. */
    fun interceptor(): okhttp3.Interceptor = okhttp3.Interceptor { chain ->
        val request = chain.request()
        val (status, body) = respond(request) ?: (404 to """{"message":"mock tidak ditemukan"}""")
        Response.Builder()
            .request(request)
            // Audit 2.3.1 (F-28): OkHttp mewajibkan `protocol` di Response.Builder;
            // tanpa ini interceptor mock melempar IllegalStateException saat dipakai
            // dengan jar OkHttp asli (stub sandbox tidak memeriksanya).
            .protocol(okhttp3.Protocol.HTTP_1_1)
            .code(status)
            .message(if (status in 200..299) "OK (mock)" else "ERROR (mock)")
            .body(body.toResponseBody("application/json".toMediaTypeOrNull()))
            .build()
    }

    /** Daftar request yang diterima saat mode mock aktif. */
    fun takeRequests(): List<RecordedCall> = synchronized(lock) { recorded.toList() }

    /** Hapus rekaman request saja (rule tetap). */
    fun clearRequests() = synchronized(lock) { recorded.clear() }

    private fun record(request: Request) {
        val bodyText = request.body?.let { body ->
            runCatching {
                if (body.isOneShot() || body.isDuplex()) null
                else {
                    val buffer = okio.Buffer()
                    body.writeTo(buffer)
                    buffer.readUtf8()
                }
            }.getOrNull()
        }
        synchronized(lock) {
            recorded += RecordedCall(
                method = request.method,
                url = request.url.toString(),
                headers = request.headers.toMultimap().mapValues { it.value.firstOrNull() ?: "" },
                body = bodyText
            )
        }
    }
}
