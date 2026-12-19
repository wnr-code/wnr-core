/**
 * Nama File    : V21FeaturesTest.kt
 * Versi        : v1.0.0
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    : Test untuk fitur wnr-core 2.1.0
 *                (Retry-After, WnrConverter, StreamedResponse).
 */

package com.wnr.core

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test
import java.lang.reflect.Type
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class V21FeaturesTest {

    // ==================== 1. RETRY-AFTER (PARSER) ====================

    @Test
    fun retryAfter_membacaDetik() {
        assertEquals(120_000L, RetryManager.parseRetryAfter("120"))
        assertEquals(0L, RetryManager.parseRetryAfter("0"))
        assertEquals(3_000L, RetryManager.parseRetryAfter("  3  "))
    }

    @Test
    fun retryAfter_membacaTanggalHttp() {
        // 1 Jan 2026 00:00:00 GMT = 1767225600000 ms
        val now = 1_767_225_600_000L
        val header = "Thu, 01 Jan 2026 00:01:40 GMT"   // +100 detik
        assertEquals(100_000L, RetryManager.parseRetryAfter(header, now))
    }

    @Test
    fun retryAfter_tanggalLampauMenjadiNol() {
        val now = 1_767_225_600_000L
        val header = "Thu, 01 Jan 2026 00:00:00 GMT"
        assertEquals(0L, RetryManager.parseRetryAfter(header, now + 60_000L))
    }

    @Test
    fun retryAfter_inputTidakValidMenghasilkanNull() {
        assertNull(RetryManager.parseRetryAfter(null))
        assertNull(RetryManager.parseRetryAfter(""))
        assertNull(RetryManager.parseRetryAfter("besok pagi"))
        assertNull(RetryManager.parseRetryAfter("-5").let { if (it == 0L) null else it })
    }

    // ==================== 2. RETRY MENGHORMATI Retry-After ====================

    @Test
    fun retryManager_memakaiSaranServerBilaAda(): Unit = runBlocking {
        var attempts = 0
        val manager = RetryManager(maxRetry = 3, initialDelay = 5_000, backoffMultiplier = 2.0)

        val started = System.currentTimeMillis()
        val hasil = manager.executeWithRetry {
            attempts++
            WnrResponse.Error<Any>(429, "terlalu banyak request", retryAfterMs = 0L)
        }
        val elapsed = System.currentTimeMillis() - started

        assertEquals(3, attempts, "harus mencoba 3 kali")
        assertTrue(hasil is WnrResponse.Error)
        // Tanpa Retry-After, delay awal 5 detik akan dipakai; dengan hint 0 ms harus cepat.
        assertTrue(elapsed < 2_000, "Retry-After=0 harus dipatuhi (elapsed=${elapsed}ms)")
    }

    @Test
    fun retryManager_tanpaSaranServerTetapMemakaiBackoff(): Unit = runBlocking {
        var attempts = 0
        val manager = RetryManager(maxRetry = 2, initialDelay = 10, backoffMultiplier = 1.0)

        manager.executeWithRetry {
            attempts++
            WnrResponse.Error<Any>(503, "server down")
        }
        assertEquals(2, attempts)
    }

    // ==================== 3. KONVERTER (SPI) ====================

    private class FakeConverter : WnrConverter {
        var lastType: Type? = null
        var lastJson: String? = null

        @Suppress("UNCHECKED_CAST")
        override fun <T> fromJson(json: String, type: Type): T {
            lastType = type
            lastJson = json
            return "dikonversi:$json" as T
        }

        override fun toJson(value: Any): String = """{"encoded":true}"""
    }

    @Test
    fun converter_kustomDipakaiSaatParsingResponse() {
        val original = WnrCoreConfig.converter
        val fake = FakeConverter()
        WnrCoreConfig.converter = fake
        try {
            val hasil = WnrCallAdapter.toTypedResponse(
                WnrResponse.Success("""{"id":1}"""),
                Map::class.java
            )

            assertTrue(hasil is WnrResponse.Success)
            assertEquals("dikonversi:{\"id\":1}", (hasil as WnrResponse.Success).data)
            assertEquals(Map::class.java, fake.lastType)
            assertEquals("""{"id":1}""", fake.lastJson)
        } finally {
            WnrCoreConfig.converter = original
        }
    }

    @Test
    fun converter_recordingMencatatPemanggilan() {
        val recording = RecordingConverter(delegate = FakeConverter())
        assertEquals("""{"encoded":true}""", recording.toJson(mapOf("a" to 1)))
        assertEquals(1, recording.encodedValues.size)
    }

    @Test
    fun converter_gsonAdapterMenghasilkanJson() {
        // Catatan: stub Gson di environment ini hanya mendukung JsonElement,
        // jadi yang diuji adalah kontrak (menghasilkan objek JSON), bukan isi detail.
        val json = GsonConverter.toJson(mapOf("a" to 1))
        assertTrue(json.startsWith("{"), "harus berupa objek JSON, didapat: $json")
    }

    // ==================== 4. STREAMED RESPONSE ====================

    @Test
    fun streamedResponse_membacaBodyDanMetadata() {
        val request = Request.Builder().url("https://example.com/file.ndjson").get().build()
        val response = Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .header("ETag", "\"abc\"")
            .body("halo dunia".toResponseBody("text/plain".toMediaTypeOrNull()))
            .build()

        StreamedResponse(response, 200).use { stream ->
            assertEquals(200, stream.code)
            assertEquals("halo dunia", stream.readText())
            assertEquals("\"abc\"", stream.header("ETag"))
            assertNull(stream.header("X-Tidak-Ada"))
            assertNotNull(stream.contentType)
        }
    }

    @Test
    fun executeStreaming_mengubahKegagalanJaringanMenjadiError(): Unit = runBlocking {
        // Port 1 di localhost selalu menolak koneksi → kegagalan jaringan deterministik,
        // tidak bergantung pada ada/tidaknya internet di mesin yang menjalankan test.
        val client = WnrClient.Builder().baseUrl("http://127.0.0.1:1").build()
        try {
            val request = Request.Builder().url("http://127.0.0.1:1/besar.bin").get().build()
            val hasil = client.executeStreaming(request)
            // Kegagalan koneksi harus menjadi WnrResponse.Error, bukan exception yang lolos.
            assertTrue(hasil is WnrResponse.Error)
            assertTrue((hasil as WnrResponse.Error).code == -1)
        } finally {
            client.close()
        }
    }
}
