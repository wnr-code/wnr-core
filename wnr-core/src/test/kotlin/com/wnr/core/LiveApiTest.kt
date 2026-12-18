/**
 * Nama File    : LiveApiTest.kt
 * Versi        : v1.0.0 (wnr-core 2.3.1)
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * Integration test terhadap **API sungguhan** — bukan stub, bukan MockWebServer.
 * Default: https://v1.quran.cgs.my.id/api (API publik tanpa kunci).
 *
 * Test ini **dilewati (skipped)** bila env `WNR_LIVE_API` tidak diset, sehingga
 * `./gradlew build` biasa tetap deterministik dan tidak bergantung internet.
 * Dijalankan oleh `.github/workflows/live-api.yml`:
 *
 *   WNR_LIVE_API=https://v1.quran.cgs.my.id/api ./gradlew :wnr-core:test --tests "*LiveApiTest*"
 *
 * Tujuan: membuktikan klien benar-benar bekerja lawan server nyata (DNS, TLS,
 * header, kompresi, status non-2xx, streaming, parsing model, anotasi @Path).
 */

package com.wnr.core

import com.wnr.annotations.GET
import com.wnr.annotations.Path
import com.wnr.builder.WnrClientBuilder
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import okhttp3.Request
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class LiveApiTest {

    /** Base URL API; `null` → seluruh test dilewati. */
    private val base: String? =
        (System.getenv("WNR_LIVE_API") ?: System.getProperty("wnr.live.api"))
            ?.trim()
            ?.trimEnd('/')
            ?.takeIf { it.isNotEmpty() }

    private fun baseUrl(): String {
        assumeTrue("WNR_LIVE_API tidak diset — integration test live dilewati", base != null)
        return base!!
    }

    @Before
    fun setUp() {
        WnrCoreConfig.enableLogging = false
        WnrCoreConfig.debugMode = false
        WnrCoreConfig.enableMocking = false
        WnrCoreConfig.rejectDuplicateRequest = false
    }

    // ==================== Model untuk parsing nyata ====================

    data class DaftarSurah(val code: Int, val status: String, val data: List<SurahRingkas>)
    data class SurahRingkas(
        val number: Int,
        val name: String?,
        val englishName: String?,
        val numberOfAyahs: Int?,
        val revelationType: String?,
        val indonesianName: String?
    )

    data class ResponsSurah(val code: Int, val status: String, val data: SurahLengkap)
    data class SurahLengkap(
        val number: Int,
        val englishName: String?,
        val numberOfAyahs: Int,
        val ayahs: List<Ayat>
    )
    data class Ayat(val number: Int, val numberInSurah: Int, val text: String)

    interface LayananQuran {
        @GET("surah/{nomor}/{edisi}")
        fun surah(@Path("nomor") nomor: Int, @Path("edisi") edisi: String): WnrResponse<String>
    }

    // ==================== 1. GET + parsing model ====================

    @Test
    fun daftarSurah_114Surah(): Unit = runBlocking {
        val client = WnrClient.Builder().baseUrl(baseUrl()).build()
        try {
            val hasil = client.get("/surah").parse<DaftarSurah>()
            assertTrue(hasil is WnrResponse.Success, "harus sukses: ${(hasil as? WnrResponse.Error)?.message}")
            val daftar = (hasil as WnrResponse.Success).data
            assertEquals(114, daftar.data.size, "Al-Qur'an memiliki 114 surah")
            assertEquals("Al-Faatiha", daftar.data.first().englishName, "surah pertama harus Al-Faatiha")
            assertEquals(114, daftar.data.last().number, "surah terakhir bernomor 114")
        } finally {
            client.close()
        }
    }

    // ==================== 2. GET satu surah + relasi ayah ====================

    @Test
    fun surah1_memuatTujuhAyat(): Unit = runBlocking {
        val client = WnrClient.Builder().baseUrl(baseUrl()).build()
        try {
            val hasil = client.get("/surah/1/id.indonesian").parse<ResponsSurah>()
            assertTrue(hasil is WnrResponse.Success, "harus sukses: ${(hasil as? WnrResponse.Error)?.message}")
            val surah = (hasil as WnrResponse.Success).data.data
            assertEquals(7, surah.numberOfAyahs, "Al-Faatiha 7 ayat")
            assertEquals(7, surah.ayahs.size, "array ayahs harus 7")
            assertTrue(
                surah.ayahs.first().text.contains("Maha Pemurah", ignoreCase = true),
                "ayat 1 terjemahan Indonesia tidak sesuai: '${surah.ayahs.first().text}'"
            )
        } finally {
            client.close()
        }
    }

    // ==================== 3. JsonQuery tanpa model ====================

    @Test
    fun jsonQuery_membacaJSONtanpaModel(): Unit = runBlocking {
        val client = WnrClient.Builder().baseUrl(baseUrl()).build()
        try {
            val resp = client.get("/ayah/1:1/id.indonesian")
            assertTrue(resp is WnrResponse.Success, "harus sukses")
            val json = (resp as WnrResponse.Success).data

            // Al-Faatiha punya 7 ayat (bukan 1 — `number` surah-nya yang 1).
            assertEquals(7, JsonQuery.int(json, "data.surah.numberOfAyahs"), "jumlah ayat surah 1")
            assertEquals(1, JsonQuery.int(json, "data.surah.number"), "nomor surah")
            assertEquals(1, JsonQuery.int(json, "data.numberInSurah"), "nomor ayat dalam surah")
            assertNotNull(JsonQuery.string(json, "data.text"), "teks terjemahan harus ada")
            assertEquals("id.indonesian", JsonQuery.string(json, "data.edition.identifier"))
            assertTrue(JsonQuery.exists(json, "data.sajda"), "field sajda harus ada")
            // Path rusak harus null, bukan elemen induk (F-03) — di JSON sungguhan.
            assertEquals(null, JsonQuery.get(json, "data.ayahs[0"))
        } finally {
            client.close()
        }
    }

    // ==================== 4. Interface beranotasi (@Path) ====================

    @Test
    fun anotasi_path_memanggilEndpointNyata(): Unit = runBlocking {
        val api = WnrClientBuilder.build<LayananQuran>(baseUrl())
        val hasil = api.surah(114, "id.indonesian")
        assertTrue(hasil is WnrResponse.Success, "harus sukses: ${(hasil as? WnrResponse.Error)?.message}")
        val body = (hasil as WnrResponse.Success).data
        assertTrue(body.contains("An-Na"), "respons surah 114 harus memuat An-Nas: ${body.take(120)}")
    }

    // ==================== 5. Status non-2xx dari server nyata ====================

    @Test
    fun surahTidakAda_menjadiErrorDenganKodeAsli(): Unit = runBlocking {
        val client = WnrClient.Builder().baseUrl(baseUrl()).build()
        try {
            val hasil = client.get("/surah/999/id.indonesian")
            assertTrue(hasil is WnrResponse.Error, "surah 999 tidak ada, harus Error")
            val kode = (hasil as WnrResponse.Error).code
            assertTrue(kode in 400..499, "kode harus 4xx dari server, didapat $kode")
        } finally {
            client.close()
        }
    }

    // ==================== 6. Streaming body nyata ====================

    @Test
    fun streaming_membacaBodyTanpaBufferPenuh(): Unit = runBlocking {
        val client = WnrClient.Builder().baseUrl(baseUrl()).build()
        try {
            val request = Request.Builder().url(baseUrl() + "/surah/112/id.indonesian").get().build()
            val hasil = client.executeStreaming(request)
            assertTrue(hasil is WnrResponse.Success, "streaming harus sukses: ${(hasil as? WnrResponse.Error)?.message}")
            (hasil as WnrResponse.Success).data.use { stream ->
                assertEquals(200, stream.code)
                val teks = stream.readText()
                assertTrue(teks.contains("\"code\":200"), "body stream harus JSON API: ${teks.take(80)}")
                assertTrue(teks.length > 100, "body tidak boleh terpotong (didapat ${teks.length} char)")
            }
        } finally {
            client.close()
        }
    }

    // ==================== 7. Metrik mencatat request nyata ====================

    @Test
    fun metrik_mencatatRequestNyata(): Unit = runBlocking {
        val awal = WnrMetrics.snapshot()
        WnrCoreConfig.enableMetrics = true
        val client = WnrClient.Builder().baseUrl(baseUrl()).build()
        try {
            val hasil = client.get("/surah/108/id.indonesian")
            assertTrue(hasil is WnrResponse.Success, "harus sukses")
            val akhir = WnrMetrics.snapshot()
            assertTrue(
                akhir.totalRequests > awal.totalRequests,
                "totalRequests harus bertambah (${awal.totalRequests} → ${akhir.totalRequests})"
            )
            assertTrue(akhir.success >= 1, "minimal satu request sukses tercatat")
        } finally {
            client.close()
            WnrCoreConfig.enableMetrics = false
        }
    }

    // ==================== 8. Coalescing: pemanggil bersamaan berbagi hasil ====================

    @Test
    fun coalescing_tigaPemanggilBersamaan(): Unit = runBlocking {
        val client = WnrClient.Builder().baseUrl(baseUrl()).build()
        try {
            val hasil = coroutineScope {
                (1..3).map { async { client.getCoalesced("/surah/113/id.indonesian") } }.awaitAll()
            }
            assertTrue(hasil.all { it is WnrResponse.Success }, "ketiga pemanggil harus sukses")
            val isi = hasil.map { (it as WnrResponse.Success).data }
            assertTrue(isi.all { it.isNotBlank() }, "semua pemanggil harus menerima body")
            // Tidak wajib > 0 (bisa saja tidak benar-benar bersamaan), hanya dicatat.
            println("coalescedJoins=${client.coalescedJoins()}")
        } finally {
            client.close()
        }
    }
}
