/**
 * Nama File    : V2FeaturesTest.kt
 * Versi        : v1.0.0
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    : Test untuk fitur baru wnr-core 2.0.0.
 */

package com.wnr.core

import com.wnr.annotations.Body
import com.wnr.annotations.GET
import com.wnr.annotations.POST
import com.wnr.annotations.Path
import com.wnr.annotations.Query
import com.wnr.tools.ModelGeneratorTools
import com.wnr.tools.OpenApiGenerator
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// ==================== FIXTURE UNTUK OPENAPI ====================

data class DemoUser(val id: Long, val name: String?, val aktif: Boolean)

interface DemoApi {
    @GET("/users/{id}")
    suspend fun getUser(@Path("id") id: Long): WnrResponse<DemoUser>

    @GET("/users")
    suspend fun listUsers(@Query("page") page: Int, @Query("size") size: Int): WnrResponse<List<DemoUser>>

    @POST("/users")
    suspend fun createUser(@Body body: DemoUser): WnrResponse<DemoUser>
}

class V2FeaturesTest {

    // ==================== 1. TOKEN BUCKET ====================

    @Test
    fun tokenBucket_burstDanRefill() {
        var now = 0L
        val bucket = TokenBucket(capacity = 2, refillPerSecond = 1.0) { now }

        assertTrue(bucket.tryAcquire(), "token 1 harus tersedia")
        assertTrue(bucket.tryAcquire(), "token 2 harus tersedia")
        assertFalse(bucket.tryAcquire(), "token ke-3 harus habis")

        // 1 detik kemudian → 1 token terisi
        now = 1_000L
        assertTrue(bucket.tryAcquire(), "setelah refill harus tersedia lagi")
        assertFalse(bucket.tryAcquire(), "hanya 1 token yang terisi")
    }

    @Test
    fun tokenBucket_millisUntilAvailableMemberiPerkiraan() {
        var now = 0L
        val bucket = TokenBucket(capacity = 1, refillPerSecond = 2.0) { now }
        assertTrue(bucket.tryAcquire())

        // Refill 2 token/detik → 1 token butuh 500ms
        val wait = bucket.millisUntilAvailable()
        assertEquals(500L, wait, "perlu ~500ms untuk 1 token pada 2 token/detik")

        now = 500L
        assertTrue(bucket.tryAcquire(), "setelah 500ms token harus tersedia")
    }

    // ==================== 2. COALESCING ====================

    @Test
    fun coalescer_menggabungkanRequestBersamaan() = runBlocking {
        val coalescer = RequestCoalescer()
        var eksekusi = 0

        val hasil = (1..5).map {
            async {
                coalescer.execute("GET /profile") {
                    eksekusi++
                    delay(50)
                    WnrResponse.Success("""{"nama":"Ani"}""")
                }
            }
        }.awaitAll()

        assertEquals(1, eksekusi, "hanya satu eksekusi jaringan")
        assertTrue(hasil.all { it is WnrResponse.Success })
        assertEquals(4L, coalescer.joinedRequests(), "4 pemanggil menumpang")
    }

    // ==================== 3. PAGINATION ====================

    @Test
    fun pager_mengambilSemuaHalaman() = runBlocking {
        val total = 25
        val pager = Pager<Int>(pageSize = 10) { page, size ->
            val from = (page - 1) * size
            val to = minOf(from + size, total)
            val items = if (from >= total) emptyList() else (from until to).map { it + 1 }
            Page(items = items, page = page, size = size, hasMore = to < total)
        }

        val semua = pager.all()
        assertEquals(25, semua.size)
        assertEquals(1, semua.first())
        assertEquals(25, semua.last())
    }

    @Test
    fun pager_flowBerhentiSaatHasilKosong() = runBlocking {
        val pager = Pager<String>(pageSize = 2) { page, _ ->
            Page(
                items = if (page == 1) listOf("a", "b") else emptyList(),
                page = page,
                size = 2,
                hasMore = true // server tetap bilang ada, tapi kosong → berhenti
            )
        }
        val halaman = mutableListOf<Page<String>>()
        pager.pages().collect { halaman.add(it) }
        assertEquals(2, halaman.size)
    }

    // ==================== 4. JSON QUERY ====================

    @Test
    fun jsonQuery_mengaksesNestedDanArray() {
        val json = """{"data":{"items":[{"id":7,"nama":"Ani"},{"id":9}],"total":2},"ok":true}"""

        assertEquals(7, JsonQuery.int(json, "data.items[0].id"))
        assertEquals("Ani", JsonQuery.string(json, "data.items[0].nama"))
        assertEquals(9, JsonQuery.int(json, "data.items[1].id"))
        assertEquals(2, JsonQuery.int(json, "data.total"))
        assertEquals(2, JsonQuery.arraySize(json, "data.items"))
        assertEquals(true, JsonQuery.boolean(json, "ok"))
        assertNull(JsonQuery.int(json, "data.items[5].id"))
        assertFalse(JsonQuery.exists(json, "data.tidakAda"))
        assertTrue(JsonQuery.exists(json, "data.items[1]"))
    }

    // ==================== 5. RESPONSE HELPERS ====================

    @Test
    fun response_mapFlatMapRecoverZip() {
        val sukses: WnrResponse<Int> = WnrResponse.Success(10)
        val gagal: WnrResponse<Int> = WnrResponse.Error(500, "server down")

        assertEquals(WnrResponse.Success(20), sukses.map { it * 2 })
        assertEquals(WnrResponse.Success("10!"), sukses.flatMap { WnrResponse.Success("$it!") })

        val dipulihkan = gagal.recover { _, _ -> 0 }
        assertEquals(WnrResponse.Success(0), dipulihkan)

        assertEquals(WnrResponse.Success(10 to "x"), sukses.zip(WnrResponse.Success("x")))
        assertTrue(sukses.zip(gagal) is WnrResponse.Error)

        assertEquals(5, gagal.getOrElse(5))
        assertEquals(10, sukses.getOrElse(5))
        assertEquals(10, sukses.getOrNull())
        assertNull(gagal.getOrNull())
        assertTrue(sukses.toResult().isSuccess)
        assertTrue(gagal.toResult().isFailure)
        val loading: WnrResponse<Int> = WnrResponse.Loading
        assertTrue(loading.map { it * 2 }.isLoading())
    }

    // ==================== 6. METRICS ====================

    @Test
    fun metrics_mencatatDanMenormalisasiPath() {
        WnrMetrics.reset()
        WnrMetrics.enabled = true

        WnrMetrics.record("GET", "/users/123", 200, 100, attempts = 1)
        WnrMetrics.record("GET", "/users/456", 500, 300, attempts = 3)
        WnrMetrics.record("POST", "/users/", 201, 200, attempts = 1)

        val snapshot = WnrMetrics.snapshot()
        assertEquals(3L, snapshot.totalRequests)
        assertEquals(2L, snapshot.success)
        assertEquals(1L, snapshot.failure)
        assertEquals(2L, snapshot.retries, "2 percobaan tambahan dari request yang retry")
        assertEquals(1L, snapshot.statusCodes[200], "hanya satu request dengan status 200")
        assertEquals(1L, snapshot.statusCodes[201])
        assertEquals(1L, snapshot.statusCodes[500])

        assertTrue(snapshot.endpoints.containsKey("GET /users/{id}"), "path dengan ID harus dinormalisasi")
        val stats = snapshot.endpoints["GET /users/{id}"]
        assertNotNull(stats)
        assertEquals(2L, stats.count)
        assertEquals(1L, stats.failure)
        assertEquals(300L, stats.maxMs)

        val summary = WnrMetrics.summary()
        assertTrue(summary.contains("total=3"))
        WnrMetrics.enabled = false
        WnrMetrics.reset()
    }

    // ==================== 7. MOCK ENGINE ====================

    @Test
    fun mockEngine_mencariRuleDanMenghitungPemakaian() {
        MockEngine.reset()
        MockEngine.json("/users", """[{"id":1}]""")
        MockEngine.error("/login", status = 401, body = """{"message":"salah"}""", method = "POST")

        val rule = MockEngine.match("GET", "https://api.example.com/users?page=1")
        assertNotNull(rule)
        assertEquals(200, rule.status)
        assertEquals("""[{"id":1}]""", MockEngine.bodyFor("/users"))

        val login = MockEngine.match("POST", "https://api.example.com/login")
        assertNotNull(login)
        assertEquals(401, login.status)
        assertNull(MockEngine.match("GET", "/login"), "method berbeda tidak boleh cocok")

        MockEngine.rule(path = "/sekali", body = """{"x":1}""", times = 1)
        assertNotNull(MockEngine.match("GET", "/sekali"))
        assertNull(MockEngine.match("GET", "/sekali"), "rule dengan times=1 hanya sekali")

        MockEngine.reset()
        assertNull(MockEngine.match("GET", "/users"))
    }

    // ==================== 8. URL BUILDER CLIENT ====================

    @Test
    fun client_membangunUrlDenganQuery() {
        val client = WnrClient.Builder().baseUrl("https://api.example.com/v1/").build()

        assertEquals("https://api.example.com/v1/users", client.urlFor("/users"))
        assertEquals("https://api.example.com/v1/users", client.urlFor("users"))
        assertEquals(
            "https://api.example.com/v1/users?page=1&q=ani%20budi",
            client.urlFor("users", mapOf("page" to "1", "q" to "ani budi"))
        )
        assertEquals("https://cdn.example.com/file.apk", client.urlFor("https://cdn.example.com/file.apk"))
        client.close()
    }

    // ==================== 9. MODEL GENERATOR (UNION ARRAY) ====================

    @Test
    fun modelGenerator_menggabungkanElemenArrayBerbeda() {
        val json = """[{"id":1},{"id":2,"nama":"Ani"},{"id":3,"email":"a@b.c"}]"""
        val files = ModelGeneratorTools.generate(
            json,
            ModelGeneratorTools.Options(rootName = "User", serialization = ModelGeneratorTools.SerializationMode.GSON)
        )

        val model = files.entries.firstOrNull { it.key != "User" }?.value
            ?: files.values.first()
        assertTrue(model.contains("id"), "harus punya id")
        assertTrue(model.contains("nama"), "harus punya nama dari elemen kedua")
        assertTrue(model.contains("email"), "harus punya email dari elemen ketiga")
        assertTrue(model.contains("nama: String?"), "nama harus nullable karena tidak selalu ada")
    }

    // ==================== 10. OPENAPI ====================

    @Test
    fun openApi_menghasilkanSpesifikasiDariInterface() {
        val json = OpenApiGenerator.generate(
            services = listOf(DemoApi::class.java),
            options = OpenApiGenerator.Options(
                title = "Demo API",
                version = "9.9.9",
                serverUrl = "https://api.demo.com"
            )
        )

        assertTrue(json.contains("\"openapi\":\"3.0.3\""))
        assertTrue(json.contains("\"title\":\"Demo API\""))
        assertTrue(json.contains("\"version\":\"9.9.9\""))
        assertTrue(json.contains("/users/{id}"))
        assertTrue(json.contains("\"get\""))
        assertTrue(json.contains("\"post\""))
        assertTrue(json.contains("DemoApi"))

        val md = OpenApiGenerator.markdown(listOf(DemoApi::class.java), OpenApiGenerator.Options(title = "Demo API"))
        assertTrue(md.contains("# Demo API"))
        assertTrue(md.contains("`/users/{id}`"))
        assertTrue(md.contains("Daftar Endpoint (3)"))
    }

    // ==================== 11. DOWNLOADER CHECKSUM ====================

    @Test
    fun downloader_sha256DariByteDanFile() {
        val bytes = "wnr-core".toByteArray()
        val file = java.io.File.createTempFile("wnr-sha", ".txt")
        try {
            file.writeBytes(bytes)
            val dariFile = Downloader.sha256(file)
            val dariByte = Downloader.sha256(bytes)
            assertEquals(dariByte, dariFile, "hash file harus sama dengan hash byte")
            assertEquals(64, dariByte.length, "SHA-256 hex = 64 karakter")
            assertEquals(
                "aecb0f324cc04cbdc76c22706efd5a0a7ac5d6c495fc839141bdd57a2a2ecaa2",
                dariByte
            )
        } finally {
            file.delete()
        }
    }

    // ==================== 12. JSON SCHEMA EXPORTER ====================

    @Test
    fun jsonSchemaExporter_membangunSkemaDariDataClass() {
        val schema = JsonSchemaExporter.exportJson<DemoUser>()
        // DemoUser(id: Long, name: String?, aktif: Boolean)
        assertTrue(schema.contains("\"type\":\"object\""))
        assertTrue(schema.contains("\"id\""))
        assertTrue(schema.contains("\"integer\""))
        assertTrue(schema.contains("\"boolean\""))
        assertTrue(schema.contains("null"), "name nullable harus memuat tipe null")
        assertTrue(schema.contains("\"required\":[\"id\",\"aktif\"]"), "name tidak wajib karena nullable")
    }

    // ==================== 13. RATE LIMIT INTERCEPTOR ====================

    @Test
    fun rateLimiter_memblokirSetelahKuotaHabis() {
        val bucket = TokenBucket(capacity = 3, refillPerSecond = 1.0)
        assertTrue(bucket.tryAcquire())
        assertTrue(bucket.tryAcquire())
        assertTrue(bucket.tryAcquire())
        assertFalse(bucket.tryAcquire())
        assertTrue(bucket.millisUntilAvailable() > 0)
    }
}
