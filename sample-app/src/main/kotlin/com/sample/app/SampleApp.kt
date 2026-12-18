/**
 * Nama File    : SampleApp.kt
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Contoh pemakaian `wnr-core` yang benar-benar bisa dijalankan:
 *
 * ```
 * ./gradlew :sample-app:run
 * # atau dengan base URL sungguhan:
 * ./gradlew :sample-app:run --args="https://httpbin.org"
 * ```
 *
 * Catatan audit: file `MainActivity.kt` sebelumnya 0 byte (kosong) sehingga
 * modul sample tidak pernah bisa dikompilasi. Versi ini adalah aplikasi JVM
 * sederhana (tanpa Android SDK) supaya mudah diverifikasi siapa pun.
 */

package com.sample.app

import com.wnr.annotations.GET
import com.wnr.annotations.Query
import com.wnr.builder.WnrClientBuilder
import com.wnr.core.JsonQuery
import com.wnr.core.JsonValidator
import com.wnr.core.MockEngine
import com.wnr.core.Page
import com.wnr.core.Pager
import com.wnr.core.RecordingConverter
import com.wnr.core.RetryManager
import com.wnr.core.WnrCoreConfig
import com.wnr.core.WnrBanner
import com.wnr.core.WnrMetrics
import com.wnr.core.WnrResponse
import com.wnr.core.fold
import com.wnr.core.map
import com.wnr.core.parse
import com.wnr.tools.AutoModelGenerator
import com.wnr.tools.OpenApiGenerator

// ---------------------------------------------------------------------------
// 1) Model contoh
// ---------------------------------------------------------------------------
data class User(
    val id: Int,
    val name: String,
    val email: String? = null
)

// ---------------------------------------------------------------------------
// 2) Interface API beranotasi (gaya Retrofit)
// ---------------------------------------------------------------------------
interface UserService {

    @GET("/users")
    suspend fun getUsers(@Query("page") page: Int): WnrResponse<List<User>>

    @GET("/users/{id}") // placeholder bisa dipakai dengan @Path
    suspend fun getUser(@com.wnr.annotations.Path("id") id: Int): WnrResponse<User>
}

object SampleApp {

    private val sampleJson = """
        {
            "id": 7,
            "name": "Ani",
            "email": "ani@example.com",
            "address": { "city": "Tasikmalaya", "zip": "46111" },
            "tags": ["android", "kotlin"],
            "score": 98.5,
            "is_active": true
        }
    """.trimIndent()

    @JvmStatic
    fun main(args: Array<String>) {
        WnrBanner.printPoweredByBanner()

        demoModelGenerator()
        demoValidator()
        demoResponse()
        demoRetryConfig()
        demoJsonQuery()
        demoPagination()
        demoMockEngine()
        demoOpenApi()
        demoMetrics()
        demoResilience()

        val baseUrl = args.firstOrNull()
        if (baseUrl != null) {
            demoRealRequest(baseUrl)
        } else {
            println()
            println("ℹ️  Lewati demo HTTP. Jalankan dengan argumen base URL untuk mencoba:")
            println("   ./gradlew :sample-app:run --args=\"https://httpbin.org\"")
        }
    }

    /** JSON ➜ data class Kotlin. */
    private fun demoModelGenerator() {
        section("1. Generator model dari JSON")
        val generated = AutoModelGenerator.generateModel(sampleJson, "UserPayload", "com.sample.models")
        println(generated.lines().take(24).joinToString("\n"))
        println("... (dipotong)")
    }

    /** Validasi JSON terhadap model. */
    private fun demoValidator() {
        section("2. Validasi JSON")
        val valid = JsonValidator.isValidModel<User>(sampleJson)
        println("JSON cocok dengan User? $valid  (harus false: field 'id' & 'name' ada, email ada → true bila strukturnya pas)")

        val report = JsonValidator.validateWithReport<User>("""{ "id": "bukan-angka" }""")
        println("Laporan untuk JSON salah:")
        report.forEach { println("   $it") }
    }

    /** Helper fungsional WnrResponse. */
    private fun demoResponse() {
        section("3. WnrResponse: map / parse / fold")

        val success: WnrResponse<String> = WnrResponse.Success("""{"id":1,"name":"Budi"}""")
        val parsed = success.parse<User>()
        println("parse()      → $parsed")

        val mapped = parsed.map { it.name.uppercase() }
        println("map()        → $mapped")

        val folded = mapped.fold(
            onSuccess = { "sukses: $it" },
            onError = { code, message -> "gagal $code: $message" },
            onLoading = { "loading..." }
        )
        println("fold()       → $folded")

        val error: WnrResponse<User> = WnrResponse.Error(404, "User tidak ditemukan")
        println("error.map()  → ${error.map { it.name }}")
    }

    /** Konfigurasi retry & circuit breaker. */
    private fun demoRetryConfig() {
        section("4. Konfigurasi global")
        WnrCoreConfig.enableLogging = true
        WnrCoreConfig.maxRetryCount = 2
        WnrCoreConfig.circuitBreakerThreshold = 3
        println("Logging=${WnrCoreConfig.enableLogging}, maxRetry=${WnrCoreConfig.maxRetryCount}, " +
            "breakerThreshold=${WnrCoreConfig.circuitBreakerThreshold}, timeout=${WnrCoreConfig.connectTimeoutSeconds}s")
    }

    /** Ambil nilai JSON tanpa membuat model (fitur 2.0.0+). */
    private fun demoJsonQuery() {
        section("5. JsonQuery: ambil nilai tanpa model")
        println("id      → ${JsonQuery.int(sampleJson, "id")}")
        println("city    → ${JsonQuery.string(sampleJson, "address.city")}")
        println("tags[1] → ${JsonQuery.string(sampleJson, "tags[1]")}")
        println("ada?    → ${JsonQuery.exists(sampleJson, "tidak_ada")}")
    }

    /** Paginasi otomatis (fitur 2.0.0+). */
    private fun demoPagination() {
        section("6. Pager: kumpulkan semua halaman")
        val pager = Pager<Int>(pageSize = 3) { page, size ->
            val from = (page - 1) * size
            Page(
                items = (from until from + size).map { it + 1 },
                page = page,
                size = size,
                hasMore = page < 3
            )
        }
        val semua = kotlinx.coroutines.runBlocking { pager.all() }
        println("total item: ${semua.size} → $semua")
    }

    /** Mock engine: aplikasi jalan tanpa backend (fitur 2.0.0+). */
    private fun demoMockEngine() {
        section("7. MockEngine: response palsu tanpa jaringan")
        MockEngine.reset()
        MockEngine.json("/users/1", "{\"id\":1,\"name\":\"Ani\",\"email\":null}")
        println("body mock /users/1 → ${MockEngine.bodyFor("/users/1")}")
        println("request tercatat   → ${MockEngine.takeRequests().size}")
        MockEngine.reset()
    }

    /** OpenAPI 3 dari interface beranotasi (fitur 2.0.0+). */
    private fun demoOpenApi() {
        section("8. OpenAPI generator")
        val spec = OpenApiGenerator.generate(
            services = listOf(UserService::class.java),
            options = OpenApiGenerator.Options(
                title = "Sample API",
                version = WnrCoreConfig.VERSION,
                serverUrl = "https://api.example.com"
            )
        )
        println("panjang spec JSON: ${spec.length} karakter")
        println(spec.take(220) + " ...")
    }

    /** Metrik runtime (fitur 2.0.0+). */
    private fun demoMetrics() {
        section("9. Metrik runtime")
        WnrMetrics.enabled = true
        WnrMetrics.record("GET", "/users/12", 200, 120)
        WnrMetrics.record("GET", "/users/13", 500, 480, attempts = 3)
        println(WnrMetrics.summary())
        WnrMetrics.enabled = false
        WnrMetrics.reset()
    }

    /** Retry-After + konverter kustom (fitur 2.1.0). */
    private fun demoResilience() {
        section("10. Retry-After & konverter kustom")

        println("Retry-After \"120\"          → ${RetryManager.parseRetryAfter("120")} ms")
        println("Retry-After tanggal lampau → ${RetryManager.parseRetryAfter("Thu, 01 Jan 2020 00:00:00 GMT")} ms")
        println("Retry-After tidak valid    → ${RetryManager.parseRetryAfter("besok")}")

        println("konverter aktif            → ${WnrCoreConfig.converter::class.simpleName}")
        val asli = WnrCoreConfig.converter
        WnrCoreConfig.converter = RecordingConverter(asli)
        println("konverter pengganti       → ${WnrCoreConfig.converter::class.simpleName}")
        WnrCoreConfig.converter = asli
    }

    /** Panggilan HTTP sungguhan lewat proxy anotasi. */
    private fun demoRealRequest(baseUrl: String) {
        section("11. Request HTTP sungguhan ke $baseUrl")
        WnrCoreConfig.enableLogging = false

        val service = WnrClientBuilder.build<UserService>(baseUrl)
        val result = kotlinx.coroutines.runBlocking {
            // httpbin.org tidak punya /users; contoh ini hanya menunjukkan alurnya.
            service.getUser(1)
        }

        when (result) {
            is WnrResponse.Success -> println("✅ ${result.data}")
            is WnrResponse.Error -> println("❌ [${result.code}] ${result.message}")
            WnrResponse.Loading -> println("⏳ loading")
        }
    }

    private fun section(title: String) {
        println()
        println("─".repeat(60))
        println(title)
        println("─".repeat(60))
    }
}
