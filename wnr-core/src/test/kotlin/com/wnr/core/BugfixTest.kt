/**
 * Nama File    : BugfixTest.kt
 * Versi        : v1.0.0
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    : Regression test untuk bug yang ditemukan pada audit 2.1.1.
 *                Setiap test menunjuk nomor temuan di docs/AUDIT-2.1.1.md.
 */

package com.wnr.core

import com.wnr.annotations.Body
import com.wnr.annotations.Field
import com.wnr.annotations.FormUrlEncoded
import com.wnr.annotations.GET
import com.wnr.annotations.POST
import com.wnr.annotations.Path
import com.wnr.annotations.QueryMap
import com.wnr.builder.WnrClientBuilder
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Test
import java.io.File
import java.lang.reflect.Type
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// ==================== INTERFACE UJI ====================

data class BugUser(val id: Int, val name: String)

interface TypedApi {
    @GET("/user")
    suspend fun user(): WnrResponse<BugUser>

    @GET("/users")
    suspend fun users(): WnrResponse<List<BugUser>>

    @GET("/blocking-user")
    fun userBlocking(): WnrResponse<BugUser>
}

interface BugfixApi {
    /** B-15: fungsi mengembalikan String mentah (bukan WnrResponse<String>). */
    @GET("/raw")
    suspend fun rawBody(): String

    /** B-16: path parameter berisi spasi. */
    @GET("/users/{name}")
    suspend fun byName(@Path("name") name: String): String

    /** B-17: QueryMap dengan nilai null. */
    @GET("/search")
    suspend fun search(@QueryMap params: Map<String, String?>): String

    /** B-18a: @Field tanpa @FormUrlEncoded. */
    @POST("/form")
    suspend fun fieldTanpaForm(@Field("a") a: String): String

    /** B-18b: @Body pada GET. */
    @GET("/body-on-get")
    suspend fun bodyOnGet(@Body body: String): String

    /** B-18c: @Field dengan @FormUrlEncoded (valid). */
    @POST("/form-ok")
    @FormUrlEncoded
    suspend fun fieldDenganForm(@Field("a") a: String): String
}

class BugfixTest {

    private class FakeConverter : WnrConverter {
        @Suppress("UNCHECKED_CAST")
        override fun <T> fromJson(json: String, type: Type): T = "dikonversi:$json" as T
        override fun toJson(value: Any): String = "{}"
    }

    // ==================== B-02: circuit breaker ====================

    @Test
    fun circuitBreaker_tidakTerbukaKarenaErrorKlien(): Unit = runBlocking {
        val enabled = WnrCoreConfig.circuitBreakerEnabled
        val threshold = WnrCoreConfig.circuitBreakerThreshold
        WnrCoreConfig.circuitBreakerEnabled = true
        WnrCoreConfig.circuitBreakerThreshold = 3
        CircuitBreaker.forceReset()
        try {
            repeat(6) {
                CircuitBreaker.run<Any> { WnrResponse.Error(404, "tidak ditemukan") }
            }
            assertFalse(CircuitBreaker.isOpen(), "404 (kesalahan pemanggil) tidak boleh membuka breaker")
            assertEquals(0, CircuitBreaker.failureCount())

            repeat(3) {
                CircuitBreaker.run<Any> { WnrResponse.Error(503, "server down") }
            }
            assertTrue(CircuitBreaker.isOpen(), "5xx berulang harus membuka breaker")
        } finally {
            CircuitBreaker.forceReset()
            WnrCoreConfig.circuitBreakerEnabled = enabled
            WnrCoreConfig.circuitBreakerThreshold = threshold
        }
    }

    // ==================== B-01: logger ====================

    @Test
    fun logger_aktifSaatDebugMode() {
        val logging = WnrCoreConfig.enableLogging
        val debug = WnrCoreConfig.debugMode
        val silent = WnrCoreConfig.silentMode
        try {
            WnrCoreConfig.enableLogging = false
            WnrCoreConfig.debugMode = true
            WnrCoreConfig.silentMode = false
            assertTrue(Logger.isEnabled(), "debugMode harus ikut mengaktifkan log")

            WnrCoreConfig.debugMode = false
            assertFalse(Logger.isEnabled(), "tanpa enableLogging/debugMode log mati")

            WnrCoreConfig.silentMode = true
            WnrCoreConfig.enableLogging = true
            assertFalse(Logger.isEnabled(), "silentMode selalu mematikan log")
        } finally {
            WnrCoreConfig.enableLogging = logging
            WnrCoreConfig.debugMode = debug
            WnrCoreConfig.silentMode = silent
        }
    }

    // ==================== B-04: encoding WnrRequest ====================

    @Test
    fun wnrRequest_spasiDiQueryMenjadiPersen20() {
        val url = WnrRequest.get("/search", "https://api.example.com")
            .addQuery("q", "ani budi")
            .addQuery("kota", "Tasikmalaya")
            .buildUrl()

        assertEquals("https://api.example.com/search?q=ani%20budi&kota=Tasikmalaya", url)
        assertFalse(url.contains("+"), "tidak boleh memakai '+' untuk spasi")
    }

    // ==================== B-08: parse() memakai konverter ====================

    @Test
    fun parse_memakaiKonverterKustom() {
        val original = WnrCoreConfig.converter
        WnrCoreConfig.converter = FakeConverter()
        try {
            val hasil = WnrResponse.Success("""{"a":1}""").parse<String>()
            assertTrue(hasil is WnrResponse.Success)
            assertEquals("dikonversi:{\"a\":1}", (hasil as WnrResponse.Success).data)
        } finally {
            WnrCoreConfig.converter = original
        }
    }

    // ==================== B-15..B-18: proxy anotasi ====================

    private fun <T : Any> denganMock(api: Class<T>, blok: (T) -> Unit) {
        val mocking = WnrCoreConfig.enableMocking
        val fallback = WnrCoreConfig.mockFallbackToNetwork
        WnrCoreConfig.enableMocking = true
        WnrCoreConfig.mockFallbackToNetwork = true
        try {
            val service = WnrClientBuilder.createService(api, "https://api.example.com")
            blok(service)
        } finally {
            WnrCoreConfig.enableMocking = mocking
            WnrCoreConfig.mockFallbackToNetwork = fallback
            MockEngine.reset()
        }
    }

    @Test
    fun proxy_fungsiMengembalikanStringMentah() {
        MockEngine.json("/raw", """{"halo":"dunia"}""")
        denganMock(BugfixApi::class.java) { api ->
            val body = runBlocking { api.rawBody() }
            assertEquals("""{"halo":"dunia"}""", body, "String harus dikembalikan apa adanya")
        }
    }

    @Test
    fun proxy_pathParameterDiEncode() {
        // Path yang diharapkan setelah encoding: /users/ani%20budi
        MockEngine.json("/users/ani%20budi", "ok")
        denganMock(BugfixApi::class.java) { api ->
            runBlocking { api.byName("ani budi") }
            val url = MockEngine.takeRequests().firstOrNull()?.url ?: ""
            assertTrue(
                url.contains("ani%20budi"),
                "path harus ter-encode, URL tercatat: $url"
            )
        }
    }

    @Test
    fun proxy_queryMapMengabaikanNilaiNull() {
        MockEngine.json("/search", "ok")
        denganMock(BugfixApi::class.java) { api ->
            runBlocking {
                api.search(mapOf("q" to "kotlin", "kosong" to null, "page" to "1"))
            }
            val url = MockEngine.takeRequests().firstOrNull()?.url ?: ""
            assertTrue(url.contains("q=kotlin"), "nilai ada harus terkirim: $url")
            assertTrue(url.contains("page=1"))
            assertFalse(url.contains("kosong"), "nilai null tidak boleh menjadi string 'null': $url")
        }
    }

    @Test
    fun proxy_fieldTanpaFormUrlEncodedMemberiErrorJelas() {
        denganMock(BugfixApi::class.java) { api ->
            val error = runCatching { runBlocking { api.fieldTanpaForm("x") } }.exceptionOrNull()
            val message = generateSequence(error) { it.cause }.mapNotNull { it.message }.joinToString(" | ")
            assertTrue(
                message.contains("FormUrlEncoded") || message.contains("@Field"),
                "pesan error harus menjelaskan kebutuhan @FormUrlEncoded, didapat: $message"
            )
        }
    }

    @Test
    fun proxy_bodyPadaGetMemberiErrorJelas() {
        denganMock(BugfixApi::class.java) { api ->
            val error = runCatching { runBlocking { api.bodyOnGet("""{"a":1}""") } }.exceptionOrNull()
            val message = generateSequence(error) { it.cause }.mapNotNull { it.message }.joinToString(" | ")
            assertTrue(
                message.contains("@Body") || message.contains("GET"),
                "pesan error harus menjelaskan @Body pada GET, didapat: $message"
            )
        }
    }

    @Test
    fun proxy_fieldDenganFormUrlEncodedBekerja() {
        MockEngine.json("/form-ok", "ok")
        denganMock(BugfixApi::class.java) { api ->
            val hasil = runBlocking { api.fieldDenganForm("nilai") }
            assertEquals("ok", hasil)
            val request = MockEngine.takeRequests().firstOrNull()
            assertEquals("POST", request?.method)
        }
    }

    // ==================== B-23: payload type untuk suspend fun ====================

    private class DtoConverter : WnrConverter {
        var lastType: Type? = null

        @Suppress("UNCHECKED_CAST")
        override fun <T> fromJson(json: String, type: Type): T {
            lastType = type
            return when {
                type == BugUser::class.java -> BugUser(7, "Ani") as T
                type.toString().contains("List") -> listOf(BugUser(1, "Satu"), BugUser(2, "Dua")) as T
                else -> json as T
            }
        }

        override fun toJson(value: Any): String = "{}"
    }

    @Test
    fun proxy_suspendDiparseKeModelBukanStringMentah() {
        val original = WnrCoreConfig.converter
        val converter = DtoConverter()
        WnrCoreConfig.converter = converter
        MockEngine.json("/user", """{"id":7,"name":"Ani"}""")
        try {
            denganMock(TypedApi::class.java) { api ->
                val hasil = runBlocking { api.user() }
                assertTrue(hasil is WnrResponse.Success, "harus sukses, didapat: $hasil")
                val data = (hasil as WnrResponse.Success).data
                assertTrue(data is BugUser, "data harus BugUser, bukan ${data::class.simpleName}")
                assertEquals(7, (data as BugUser).id)
                assertEquals(BugUser::class.java, converter.lastType, "tipe payload harus terbaca dari Continuation")
            }
        } finally {
            WnrCoreConfig.converter = original
        }
    }

    @Test
    fun proxy_suspendListDiparseKeListModel() {
        val original = WnrCoreConfig.converter
        WnrCoreConfig.converter = DtoConverter()
        MockEngine.json("/users", "[]")
        try {
            denganMock(TypedApi::class.java) { api ->
                val hasil = runBlocking { api.users() }
                assertTrue(hasil is WnrResponse.Success)
                val data = (hasil as WnrResponse.Success).data
                assertTrue(data is List<*>, "harus List, didapat ${data::class.simpleName}")
                assertEquals(2, data.size)
                assertTrue(data.first() is BugUser)
            }
        } finally {
            WnrCoreConfig.converter = original
        }
    }

    @Test
    fun proxy_blockingDiparseKeModel() {
        val original = WnrCoreConfig.converter
        WnrCoreConfig.converter = DtoConverter()
        MockEngine.json("/blocking-user", """{"id":1}""")
        try {
            denganMock(TypedApi::class.java) { api ->
                val hasil = api.userBlocking()
                assertTrue(hasil is WnrResponse.Success)
                assertTrue((hasil as WnrResponse.Success).data is BugUser)
            }
        } finally {
            WnrCoreConfig.converter = original
        }
    }

    // ==================== B-19: Downloader tidak mengklaim checksum palsu ====================

    @Test
    fun downloader_overwriteFalseTetapVerifikasiChecksum(): Unit = runBlocking {
        val file = File.createTempFile("wnr-download", ".bin")
        file.writeText("halo")
        try {
            val gagal = Downloader.download(
                client = OkHttpClient(),
                url = "https://example.com/file.bin",
                target = file,
                options = DownloadOptions(
                    resume = false,
                    overwrite = false,
                    expectedSha256 = "0000000000000000000000000000000000000000000000000000000000000000"
                )
            )
            assertTrue(gagal is DownloadResult.Failure, "checksum salah harus Failure, bukan Success")

            val benar = Downloader.download(
                client = OkHttpClient(),
                url = "https://example.com/file.bin",
                target = file,
                options = DownloadOptions(
                    resume = false,
                    overwrite = false,
                    expectedSha256 = Downloader.sha256(file)
                )
            )
            assertTrue(benar is DownloadResult.Success)
            assertEquals(Downloader.sha256(file), (benar as DownloadResult.Success).sha256)
        } finally {
            file.delete()
        }
    }

    // ==================== B-21: fallback mock bisa dimatikan ====================

    @Test
    fun mock_tanpaRuleBisaGagalCepat(): Unit = runBlocking {
        val mocking = WnrCoreConfig.enableMocking
        val fallback = WnrCoreConfig.mockFallbackToNetwork
        WnrCoreConfig.enableMocking = true
        WnrCoreConfig.mockFallbackToNetwork = false
        try {
            val client = WnrClient.Builder().baseUrl("https://api.example.com").build()
            val hasil = client.get("/tidak-ada-rule")
            assertTrue(hasil is WnrResponse.Error)
            assertEquals(404, (hasil as WnrResponse.Error).code)
            client.close()
        } finally {
            WnrCoreConfig.enableMocking = mocking
            WnrCoreConfig.mockFallbackToNetwork = fallback
        }
    }
}
