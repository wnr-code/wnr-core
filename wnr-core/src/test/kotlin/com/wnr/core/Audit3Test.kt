/**
 * Nama File    : Audit3Test.kt
 * Versi        : v1.0.0
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    : Regression test audit 2.3.0 (temuan D-01 s/d D-07).
 *                Rincian tiap temuan ada di docs/AUDIT-2.3.0.md.
 */

package com.wnr.core

import kotlin.test.assertNotNull
import okhttp3.Call
import okhttp3.Connection
import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.IOException
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class Audit3Test {

    // ==================== D-03: JSON ketat, bukan lenient ====================

    @Test
    fun jsonSyntax_menerimaJsonValid() {
        val valid = listOf(
            """{"a":1}""",
            """[1,2,3]""",
            """"teks"""",
            "123",
            "-1.5e3",
            "true",
            "null",
            """{"a":{"b":[1,{"c":"d"}]}}""",
            """[ ]""",
            """{ }""",
            """{"esc":"baris\nbaru\ttab \"kutip\" \\ /"}""",
            """{"unicode":"\u00e9"}"""
        )
        valid.forEach { assertTrue(JsonSyntax.isValid(it.trim()), "harus valid: $it") }
    }

    @Test
    fun jsonSyntax_menolakBentukLenient() {
        val invalid = listOf(
            "",
            "   ",
            """{a:1}""",              // kunci tanpa kutip (Gson menerimanya)
            """{'a':1}""",            // kutip tunggal
            "01",                     // nol di depan
            "+1",
            ".5",
            """{"a":1} xyz""",        // teks setelah dokumen
            """{"a":}""",
            "[1,]",
            """{"a" 1}""",
            """"unterminated""",
            "[1 2]",
            "nul",
            """{"a":1,}"""
        )
        invalid.forEach { assertFalse(JsonSyntax.isValid(it), "harus DITOLAK: $it") }
    }

    @Test
    fun jsonParser_validasiKetatTidakLagiLenient() {
        assertFalse(JsonParser.isValidJson("""{nama:"Ani"}"""), "kunci tanpa kutip harus ditolak")
        assertFalse(JsonParser.isValidJson("""{"a":1} sisa"""), "teks setelah JSON harus ditolak")
        assertTrue(JsonParser.isValidJson("""{"nama":"Ani"}"""))
        assertEquals(JsonSyntax.isValid("""{"a":1}"""), JsonParser.isValidJson("{" + "\"a\":1}"))
    }

    @Test
    fun jsonSyntax_batasKedalamanAman() {
        val dalam = "[".repeat(JsonSyntax.MAX_DEPTH + 50) + "]".repeat(JsonSyntax.MAX_DEPTH + 50)
        assertFalse(JsonSyntax.isValid(dalam), "kedalaman melebihi batas harus ditolak, bukan crash")
    }

    // ==================== D-02: prune saat dibaca ====================

    @Test
    fun requestHistory_membersihkanEntriKedaluwarsaSaatDibaca() {
        val lama = 1_000L
        val sekarang = lama + WnrCoreConfig.duplicateWindowMs + 10_000L

        RequestHistoryTracker.clear()
        RequestHistoryTracker.add("GET /a", now = lama)
        RequestHistoryTracker.add("GET /b", now = lama)

        // Tanpa add() baru: dulu size()/getAll() tetap melaporkan 2 entri basi.
        assertEquals(2, RequestHistoryTracker.size(now = lama + 1))
        assertEquals(0, RequestHistoryTracker.size(now = sekarang), "entri kedaluwarsa harus dibersihkan")
        assertTrue(RequestHistoryTracker.getAll(now = sekarang).isEmpty())
        assertFalse(RequestHistoryTracker.exists("GET /a", now = sekarang))
        RequestHistoryTracker.clear()
    }

    // ==================== D-01: fingerprint untuk body streaming ====================

    private class OneShotBody(private val data: String) : RequestBody() {
        override fun contentType(): MediaType? = null
        override fun contentLength(): Long = data.length.toLong()
        override fun writeTo(sink: BufferedSink) {
            sink.writeUtf8(data)
        }
        override fun isOneShot(): Boolean = true
    }

    @Test
    fun fingerprint_bodyOneShotTidakDapatDipercaya() {
        val req = Request.Builder()
            .url("https://api.example.com/upload")
            .post(OneShotBody("konten-a"))
            .build()

        // Interceptor anti-duplikat memakai ini → null berarti dedupe dilewati,
        // bukan memakai penanda sama yang bisa salah memblokir upload lain.
        assertNull(RequestFingerprint.fromOrNull(req))
    }

    @Test
    fun fingerprint_bodyBiasaDihitungDanBerbeda() {
        val a = Request.Builder().url("https://api.example.com/x").post("isi-a".toRequestBody()).build()
        val b = Request.Builder().url("https://api.example.com/x").post("isi-b".toRequestBody()).build()

        val fa = RequestFingerprint.fromOrNull(a)
        val fb = RequestFingerprint.fromOrNull(b)
        assertTrue(fa != null && fb != null, "body biasa harus bisa difingerprint")
        assertNotEquals(fa, fb, "body berbeda tidak boleh menghasilkan fingerprint sama")
        assertEquals(fa, RequestFingerprint.fromOrNull(a), "fingerprint harus stabil")
    }

    // ==================== D-05: redaksi query & body ====================

    @Test
    fun logger_meredaksiQuerySensitif() {
        val url = Logger.redactUrl("https://api.example.com/login?token=rahasia123&page=2&api_key=xyz")
        assertTrue(url.contains("token=███"), "token harus diredaksi: $url")
        assertTrue(url.contains("api_key=███"), "api_key harus diredaksi: $url")
        assertTrue(url.contains("page=2"), "parameter biasa tidak boleh diubah: $url")
        assertFalse(url.contains("rahasia123"))
        assertFalse(url.contains("xyz"))
    }

    @Test
    fun logger_meredaksiFieldJsonSensitif() {
        val json = """{"name":"Ani","password":"rahasia","token":"abc","profile":{"nick":"ani"}}"""
        val hasil = Logger.redactJson(json)
        assertFalse(hasil.contains("rahasia"), "password harus diredaksi: $hasil")
        assertFalse(hasil.contains("\"abc\""), "token harus diredaksi: $hasil")
        assertTrue(hasil.contains("Ani"), "field biasa harus tetap ada: $hasil")
        assertTrue(hasil.contains("ani"), "nested field biasa tetap ada: $hasil")
    }

    // ==================== D-06: client download mengikuti config ====================

    @Test
    fun downloadHelper_clientDibangunUlangSaatTimeoutBerubah() {
        val metode = DownloadHelper::class.java.getDeclaredMethod("client").apply { isAccessible = true }

        val lama = Pair(WnrCoreConfig.connectTimeoutSeconds, WnrCoreConfig.downloadTimeoutSeconds)
        try {
            WnrCoreConfig.connectTimeoutSeconds = 11L
            WnrCoreConfig.downloadTimeoutSeconds = 22L
            val c1 = metode.invoke(DownloadHelper)
            val c2 = metode.invoke(DownloadHelper)
            assertTrue(c1 === c2, "config sama → client yang sama (tidak membangun ulang)")

            WnrCoreConfig.connectTimeoutSeconds = 33L
            val c3 = metode.invoke(DownloadHelper)
            assertTrue(c1 !== c3, "config berubah → client harus dibangun ulang")
        } finally {
            WnrCoreConfig.connectTimeoutSeconds = lama.first
            WnrCoreConfig.downloadTimeoutSeconds = lama.second
            DownloadHelper.invalidateClient()
        }
    }

    // ==================== D-04: validasi struktur tetap jalan ====================

    data class Audit3Item(val id: Int, val nama: String)
    data class Audit3Box(val items: List<Audit3Item>, val meta: Map<String, Any>)
    data class Audit3BoxBintang(val items: List<*>, val meta: Map<String, Any>)

    @Test
    fun jsonValidator_menerimaListNestedYangBenar() {
        val json = """{"items":[{"id":1,"nama":"a"},{"id":2,"nama":"b"}],"meta":{"jumlah":2}}"""
        val laporan = JsonValidator.validateWithReport<Audit3Box>(json)
        assertTrue(laporan.isEmpty(), "JSON benar tidak boleh dilaporkan salah: $laporan")
    }

    @Test
    fun jsonValidator_menolakElemenListYangBukanObject() {
        val json = """{"items":["bukan objek"],"meta":{}}"""
        val laporan = JsonValidator.validateWithReport<Audit3Box>(json)
        assertTrue(laporan.any { it.contains("items[0]") }, "error harus menunjuk elemen list: $laporan")
    }

    @Test
    fun jsonValidator_menolakTipePrimitifYangSalah() {
        val json = """{"items":[{"id":"satu","nama":"a"}],"meta":{}}"""
        val laporan = JsonValidator.validateWithReport<Audit3Box>(json)
        assertTrue(laporan.any { it.contains("id") }, "id bertipe string harus ditolak: $laporan")
    }

    @Test
    fun jsonValidator_tidakErrorPalsuUntukListBintang() {
        // `List<*>` / List<Any> tidak boleh dianggap model (dulu: "harus JSON object").
        val json = """{"items":["apa saja",1,true],"meta":{}}"""
        val laporan = JsonValidator.validateWithReport<Audit3BoxBintang>(json)
        assertTrue(laporan.isEmpty(), "List<*> tidak boleh menghasilkan error palsu: $laporan")
    }

    // ==================== Audit 2.1.x: RateLimitInterceptor ====================

    /**
     * Jalankan [interceptor] pada rantai OkHttp sungguhan tanpa jaringan.
     * Audit 2.3.1: `Interceptor.Chain` OkHttp 5 punya banyak anggota abstrak,
     * jadi chain tiruan manual tidak lagi layak — pakai OkHttpClient asli.
     */
    private fun lewatInterceptor(interceptor: Interceptor, url: String): Response =
        OkHttpClient.Builder()
            .addInterceptor(interceptor)
            .addInterceptor(
                Interceptor { chain ->
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body("{}".toResponseBody("application/json".toMediaTypeOrNull()))
                        .build()
                }
            )
            .build()
            .newCall(Request.Builder().url(url).get().build())
            .execute()

    @Test
    fun rateLimit_meloloskanSesuauKapasitasLaluMenolak() {
        var waktu = 0L
        val bucket = TokenBucket(capacity = 2, refillPerSecond = 1.0) { waktu }
        val interceptor = RateLimitInterceptor(bucket, maxWaitMs = 0L)
        val url = "https://api.example.com/x"

        repeat(2) { assertEquals(200, lewatInterceptor(interceptor, url).code) }

        var ditolak = false
        try {
            lewatInterceptor(interceptor, url)
        } catch (e: IOException) {
            ditolak = true
            assertTrue(e.message!!.contains("Rate limit"), "pesan harus jelas: ${e.message}")
        }
        assertTrue(ditolak, "request melebihi kapasitas harus ditolak")
        assertEquals(1L, interceptor.rejectedRequests())

        // Setelah waktu berjalan, token terisi lagi.
        waktu = 1_500L
        assertEquals(200, lewatInterceptor(interceptor, url).code)
    }
}
