/**
 * Nama File    : AuditFuncTest.kt
 * Versi        : v1.0.0
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    : Regression test audit fungsional 2.3.1 (temuan F-01 … F-22).
 *                Setiap test mereproduksi defect yang benar-benar ada di 2.3.0.
 */

package com.wnr.core

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import com.wnr.annotations.GET
import com.wnr.annotations.Multipart
import com.wnr.annotations.POST
import com.wnr.annotations.Part
import com.wnr.annotations.Path
import com.wnr.builder.WnrClientBuilder
import com.wnr.builder.WnrInvocationHandler
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream
import org.junit.After
import org.junit.Before
import org.junit.Test
import kotlin.reflect.full.memberFunctions
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AuditFuncTest {

    private var savedWindow: Long = 0L
    private var savedLogging: Boolean = false
    private var savedDebug: Boolean = false

    @Before
    fun setUp() {
        savedWindow = WnrCoreConfig.duplicateWindowMs
        savedLogging = WnrCoreConfig.enableLogging
        savedDebug = WnrCoreConfig.debugMode
        WnrCoreConfig.enableLogging = false
        WnrCoreConfig.debugMode = false
        RequestHistoryTracker.clear()
        CircuitBreaker.forceReset()
    }

    @After
    fun tearDown() {
        WnrCoreConfig.duplicateWindowMs = savedWindow
        WnrCoreConfig.enableLogging = savedLogging
        WnrCoreConfig.debugMode = savedDebug
        WnrCoreConfig.enableMocking = false
        WnrCoreConfig.enableMetrics = false
        WnrCoreConfig.enableRetry = true
        WnrCoreConfig.rejectDuplicateRequest = false
        WnrCoreConfig.silentMode = false
        RequestHistoryTracker.clear()
        MockEngine.reset()
        CircuitBreaker.forceReset()
    }

    // ============ F-01: RequestCoalescer tidak nyangkut setelah dibatalkan ============

    @Test
    fun coalescer_slotDibebaskanSaatPemilikDibatalkan(): Unit = runBlocking {
        val coalescer = RequestCoalescer()
        val mulai = CompletableDeferred<Unit>()

        val job = launch {
            coalescer.execute("GET /profile") {
                mulai.complete(Unit)
                awaitCancellation()
            }
        }
        mulai.await()
        job.cancelAndJoin()

        assertFalse(coalescer.isInFlight("GET /profile"), "slot harus bebas setelah pemilik dibatalkan")

        var dijalankan = 0
        val hasil = coalescer.execute("GET /profile") {
            dijalankan++
            WnrResponse.Success("ok")
        }
        assertEquals(1, dijalankan, "pemanggil berikutnya harus benar-benar menjalankan request")
        assertTrue(hasil is WnrResponse.Success && hasil.data == "ok")
    }

    // ============ F-02: MockEngine cocok pada batas segmen ============

    @Test
    fun mock_tidakCocokPadaPotonganKata() {
        MockEngine.reset()
        MockEngine.rule(path = "/user", body = """{"id":1}""")

        assertNull(MockEngine.match("GET", "https://api.example.com/superuser"), "`/user` tidak boleh cocok dengan `/superuser`")
        assertTrue(MockEngine.match("GET", "https://api.example.com/api/user") != null, "akhiran pada batas segmen harus cocok")

        MockEngine.reset()
        MockEngine.rule(path = "users", body = "{}")
        assertNull(MockEngine.match("GET", "https://api.example.com/notusers"))
        assertTrue(MockEngine.match("GET", "https://api.example.com/api/users") != null)
    }

    // ============ F-03: JsonQuery path tidak valid ============

    @Test
    fun jsonQuery_pathRusakTidakMengembalikanElemenInduk() {
        val json = """{"data":{"items":[{"id":7}]}}"""
        assertFalse(JsonQuery.exists(json, "data.items[0"), "path tanpa `]` harus dianggap tidak ada")
        assertNull(JsonQuery.int(json, "data.items[0"))
        assertEquals(7, JsonQuery.int(json, "data.items[0].id"), "path valid tetap bekerja")
        assertNull(JsonQuery.get(json, "data.items[x]"), "index bukan angka tidak boleh jadi nama field")
    }

    // ============ F-04: FingerprintDatabase benar-benar memangkas ============

    @Test
    fun fingerprintDatabase_membuangEntriKedaluwarsa() {
        val tmp = File.createTempFile("wnr-fp", ".txt").apply { writeText("") }
        try {
            FingerprintDatabase.overridePath(tmp.absolutePath)
            FingerprintDatabase.clear()
            WnrCoreConfig.duplicateWindowMs = 100L

            val awal = System.currentTimeMillis()
            FingerprintDatabase.save("fp-a", now = awal)
            assertTrue(FingerprintDatabase.exists("fp-a", now = awal), "entri baru harus terdeteksi")

            // Jauh setelah jendela: harus hilang dari cache, bukan hanya dianggap false.
            assertFalse(FingerprintDatabase.exists("fp-a", now = awal + 1_000_000L))
            assertEquals(0, FingerprintDatabase.size(now = awal + 1_000_000L), "cache harus dipangkas, bukan tumbuh selamanya")

            // File juga dipadatkan (tidak menyimpan entri kedaluwarsa berulang kali).
            val baru = awal + 2_000_000L
            FingerprintDatabase.save("fp-b", now = baru)
            FingerprintDatabase.save("fp-c", now = baru + 1)
            assertEquals(2, FingerprintDatabase.size(now = baru + 1), "hanya entri aktif yang disimpan")
            val baris = tmp.readLines().filter { it.isNotBlank() }
            assertTrue(baris.size <= 3, "file tidak boleh menumpuk entri lama (didapat ${baris.size} baris)")
        } finally {
            tmp.delete()
        }
    }

    // ============ F-05: Anti-duplikat mencatat respons 5xx ============

    /**
     * Jalankan [interceptor] lewat rantai OkHttp **sungguhan** (tanpa jaringan).
     *
     * Catatan audit 2.3.1: test dulu memalsukan `Interceptor.Chain` secara manual.
     * Itu hanya bisa dikompilasi terhadap stub — `Interceptor.Chain` di OkHttp 5
     * punya ~40 anggota abstrak. Dengan client nyata, OkHttp yang menyediakan chain.
     */
    private fun lewatInterceptor(interceptor: Interceptor, request: Request, kode: Int): Response =
        OkHttpClient.Builder()
            .addInterceptor(interceptor)
            .addInterceptor(
                Interceptor { chain ->
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(kode)
                        .message("kode $kode")
                        .body("{}".toResponseBody())
                        .build()
                }
            )
            .build()
            .newCall(request)
            .execute()

    @Test
    fun antiDuplicate_mencatat5xxTapiTidakMencatat4xx() {
        val interceptor = AntiDuplicateInterceptor(usePersistent = false)
        val request = Request.Builder().url("https://api.example.com/order").post(
            okhttp3.RequestBody.create(null, "{\"id\":1}")
        ).build()
        val fingerprint = RequestFingerprint.fromOrNull(request)!!

        lewatInterceptor(interceptor, request, 500)
        assertTrue(
            RequestHistoryTracker.exists(fingerprint),
            "respons 5xx harus dicatat (server mungkin sudah memproses request)"
        )

        RequestHistoryTracker.clear()
        lewatInterceptor(interceptor, request, 400)
        assertFalse(
            RequestHistoryTracker.exists(fingerprint),
            "respons 4xx tidak boleh dicatat (request ditolak tanpa efek samping)"
        )
    }

    // ============ F-06: metrik mencatat kode status asli ============

    @Test
    fun metrics_mencatatKodeStatusAsli(): Unit = runBlocking {
        WnrCoreConfig.enableMocking = true
        WnrCoreConfig.enableMetrics = true
        WnrCoreConfig.enableRetry = false
        WnrCoreConfig.rejectDuplicateRequest = false
        MockEngine.reset()
        MockEngine.rule(path = "/created", method = "POST", status = 201, body = """{"id":9}""")
        MockEngine.rule(path = "/empty", method = "GET", status = 204, body = "")

        WnrMetrics.reset()
        val client = WnrClient.Builder().baseUrl("https://contoh.test").build()
        try {
            assertTrue(client.post("created", "{}") is WnrResponse.Success)
            assertTrue(client.get("empty") is WnrResponse.Success)

            val snapshot = WnrMetrics.snapshot()
            assertEquals(2, snapshot.totalRequests)
            assertTrue(snapshot.statusCodes.containsKey(201), "status 201 harus tercatat, didapat ${snapshot.statusCodes}")
            assertTrue(snapshot.statusCodes.containsKey(204), "status 204 harus tercatat, didapat ${snapshot.statusCodes}")
            assertFalse(snapshot.statusCodes.containsKey(200), "tidak boleh mencatat 200 palsu")
        } finally {
            client.close()
        }
    }

    // ============ F-07: circuit breaker tidak berisik ============

    @Test
    fun circuitBreaker_silentModeBenarBenarDiam() {
        val asli = System.out
        val buffer = ByteArrayOutputStream()
        try {
            System.setOut(PrintStream(buffer, true, "UTF-8"))
            WnrCoreConfig.silentMode = true
            WnrCoreConfig.circuitBreakerDebugLog = true
            CircuitBreaker.forceReset()
            CircuitBreaker.onFailure()
            assertTrue(buffer.toString().isEmpty(), "silentMode harus mematikan output breaker: ${buffer}")
        } finally {
            System.setOut(asli)
            WnrCoreConfig.circuitBreakerDebugLog = false
        }
    }

    // ============ F-08: pembatalan coroutine tidak ditelan ============

    @Test
    fun adaptCall_pembatalanTetapPembatalan(): Unit = runBlocking {
        assertFailsWith<CancellationException> {
            WnrCallAdapter.adaptCall(WnrResponse::class.java) {
                throw CancellationException("dibatalkan pemanggil")
            }
        }
    }

    // ============ F-09: WnrResponse<Unit> dan body kosong ============

    @Test
    fun toTypedResponse_unitSuksesWalauBodyKosong() {
        val hasil = WnrCallAdapter.toTypedResponse(WnrResponse.Success(""), Unit::class.java)
        assertTrue(hasil is WnrResponse.Success, "204 tanpa body harus sukses untuk WnrResponse<Unit>")
        assertEquals(Unit, (hasil as WnrResponse.Success).data)
    }

    @Test
    fun toTypedResponse_bodyKosongUntukModelMenjadiError() {
        val hasil = WnrCallAdapter.toTypedResponse(WnrResponse.Success(""), AuditFuncModel::class.java)
        assertTrue(hasil is WnrResponse.Error, "body kosong untuk model tidak boleh jadi Success(null)")
        assertEquals(-2, (hasil as WnrResponse.Error).code)
    }

    // ============ F-13: JsonValidator array & koleksi ============

    data class AuditFuncModel(val id: Int)
    data class AuditFuncArrayModel(val tags: Array<String>, val items: List<AuditFuncModel>)

    @Test
    fun jsonValidator_arrayPrimitifTidakLagiErrorPalsu() {
        val laporan = JsonValidator.validateWithReport<AuditFuncArrayModel>(
            """{"tags":["a","b"],"items":[{"id":1}]}"""
        )
        assertTrue(laporan.isEmpty(), "Array<String> valid tidak boleh dilaporkan salah: $laporan")
    }

    @Test
    fun jsonValidator_koleksiYangMenerimaObjectDilaporkan() {
        val laporan = JsonValidator.validateWithReport<AuditFuncArrayModel>(
            """{"tags":["a"],"items":{"id":1}}"""
        )
        assertTrue(
            laporan.any { it.contains("items") && it.contains("array") },
            "List yang menerima object harus dilaporkan: $laporan"
        )
    }

    // ============ F-15: @Path wajib terisi & placeholder harus ada ============

    interface LayananPath {
        @GET("users/{id}")
        fun cari(@Path("id") id: String?): WnrResponse<String>

        @GET("users")
        fun cariTanpaPlaceholder(@Path("id") id: String?): WnrResponse<String>
    }

    @Test
    fun path_nullDanPlaceholderHilangDitolakJelas() {
        val api = WnrClientBuilder.build<LayananPath>("https://contoh.test")

        val nullErr = assertFailsWith<IllegalArgumentException> { api.cari(null) }
        assertTrue(nullErr.message!!.contains("@Path"), "pesan harus menyebut @Path: ${nullErr.message}")

        val hilang = assertFailsWith<IllegalArgumentException> { api.cariTanpaPlaceholder("7") }
        assertTrue(hilang.message!!.contains("{id}"), "pesan harus menyebut placeholder: ${hilang.message}")
    }

    // ============ F-22: MultipartBody.Part menjadi bagian multipart asli ============

    interface LayananMultipart {
        @Multipart
        @POST("upload")
        fun unggah(@Part("berkas") part: MultipartBody.Part): WnrResponse<String>
    }

    @Test
    fun multipart_partTidakDiserialisasiJadiJson() {
        val file = MultipartBody.Part.createFormData(
            "berkas",
            "catatan.txt",
            "isi berkas".toRequestBody("text/plain".toMediaTypeOrNull())
        )
        val fungsi = LayananMultipart::class.memberFunctions.first { it.name == "unggah" }
        val request = WnrInvocationHandler("https://contoh.test").requestFor(fungsi, listOf(file))

        val body = request.body as? MultipartBody
        assertNotNull(body, "body harus MultipartBody, bukan JSON")
        assertEquals(1, body.parts.size, "satu part dari pemanggil harus ikut terkirim")
        assertEquals("POST", request.method)
    }

    // ============ F-27: kunci coalescing memuat kredensial ============

    @Test
    fun coalescing_keyBerbedaUntukTokenBerbeda() {
        val client = WnrClient.Builder().baseUrl("https://contoh.test").build()
        val tokenAsli = TokenAuthInterceptor.getToken()
        try {
            TokenAuthInterceptor.clearToken()
            val tanpaToken = client.coalescingKey("https://contoh.test/me")

            TokenAuthInterceptor.setToken("token-user-a")
            val userA = client.coalescingKey("https://contoh.test/me")

            TokenAuthInterceptor.setToken("token-user-b")
            val userB = client.coalescingKey("https://contoh.test/me")

            assertTrue(tanpaToken != userA, "request dengan token tidak boleh berbagi hasil dengan tanpa token")
            assertTrue(userA != userB, "token berbeda tidak boleh berbagi satu respons")
            assertTrue(
                userA.none { it == 'a' && userA.contains("token-user") },
                "token mentah tidak boleh muncul di kunci: $userA"
            )

            WnrCoreConfig.defaultHeaders["X-User"] = "42"
            val denganHeader = client.coalescingKey("https://contoh.test/me")
            assertTrue(denganHeader != userB, "header default berisi identitas harus memengaruhi kunci")
        } finally {
            WnrCoreConfig.defaultHeaders.clear()
            if (tokenAsli != null) TokenAuthInterceptor.setToken(tokenAsli) else TokenAuthInterceptor.clearToken()
            client.close()
        }
    }

    // ============ F-24: ekstensi parse() dan body kosong ============

    @Test
    fun parse_unitSuksesDanModelKosongMenjadiError() {
        val unit = WnrResponse.Success("").parse<Unit>()
        assertTrue(unit is WnrResponse.Success, "parse<Unit>() pada body kosong harus sukses")

        val model = WnrResponse.Success("").parse<AuditFuncModel>()
        assertTrue(model is WnrResponse.Error, "body kosong untuk model harus Error, bukan Success(null)")
        assertEquals(-2, (model as WnrResponse.Error).code)

        val data = WnrResponse.Success("""{"id":5}""").parse<AuditFuncModel>()
        assertEquals(5, (data as WnrResponse.Success).data.id)
    }

    // ============ F-25: zip mempertahankan retryAfterMs ============

    @Test
    fun zip_mempertahankanSaranRetryAfter() {
        val a = WnrResponse.Error<Int>(429, "terlalu banyak", retryAfterMs = 5_000L)
        val b = WnrResponse.Error<String>(500, "server")
        val hasil = a.zip(b)
        assertTrue(hasil is WnrResponse.Error)
        assertEquals(5_000L, (hasil as WnrResponse.Error).retryAfterMs, "retryAfterMs harus dipertahankan")
    }

    // ============ F-26: path param WnrRequest di-encode ============

    @Test
    fun wnrRequest_pathParamDiEncodeDanPlaceholderWajib() {
        val url = WnrRequest.get("/users/{id}", "https://api.example.com")
            .addPathParam("id", "a/b c")
            .buildUrl()
        assertTrue(url.contains("a%2Fb%20c"), "path param harus di-encode (didapat: $url)")

        assertFailsWith<IllegalArgumentException> {
            WnrRequest.get("/users/{id}", "https://api.example.com").buildUrl()
        }
    }

    // ============ F-19: parseRetryAfter tanpa overflow ============

    @Test
    fun parseRetryAfter_tidakOverflowUntukNilaiRaksasa() {
        assertEquals(Long.MAX_VALUE, RetryManager.parseRetryAfter("9223372036854775807"))
        assertEquals(2_000L, RetryManager.parseRetryAfter("2"))
        assertEquals(0L, RetryManager.parseRetryAfter("-5"))
        assertNull(RetryManager.parseRetryAfter("bukan angka"))
        assertNull(RetryManager.parseRetryAfter(null))
    }
}
