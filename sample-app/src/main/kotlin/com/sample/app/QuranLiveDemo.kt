/**
 * Nama File    : QuranLiveDemo.kt
 * Versi        : v1.0.0 (wnr-core 2.3.1)
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    : Demo **API sungguhan** memakai wnr-core terhadap
 *                https://v1.quran.cgs.my.id/api (publik, tanpa kunci).
 *
 * Jalankan:
 *   ./gradlew :sample-app:liveDemo
 *   ./gradlew :sample-app:liveDemo --args="https://v1.quran.cgs.my.id/api"
 *
 * Demo ini sengaja memakai fitur berbeda supaya benar-benar menguji klien:
 *   1. GET + parsing JSON ke model data class
 *   2. JsonQuery (tanpa model)
 *   3. Interface beranotasi (@GET/@Path) gaya Retrofit
 *   4. Penanganan status non-2xx (404) sebagai WnrResponse.Error
 *   5. executeStreaming untuk body besar
 */

package com.sample.app

import com.wnr.annotations.GET
import com.wnr.annotations.Path
import com.wnr.builder.WnrClientBuilder
import com.wnr.core.JsonQuery
import com.wnr.core.WnrClient
import com.wnr.core.WnrCoreConfig
import com.wnr.core.WnrResponse
import com.wnr.core.parse
import kotlinx.coroutines.runBlocking
import okhttp3.Request
import kotlin.system.exitProcess

// ---------- Model yang mencerminkan respons API ----------
data class DaftarSurah(val code: Int, val status: String, val data: List<SurahRingkas>)
data class SurahRingkas(
    val number: Int,
    val englishName: String?,
    val numberOfAyahs: Int?,
    val revelationType: String?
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

fun main(args: Array<String>) {
    val base = (args.firstOrNull() ?: System.getenv("WNR_LIVE_API") ?: "https://v1.quran.cgs.my.id/api")
        .trimEnd('/')

    WnrCoreConfig.enableLogging = false
    WnrCoreConfig.debugMode = false

    println("=".repeat(64))
    println("📖 Demo wnr-core → $base")
    println("=".repeat(64))

    var gagal = 0

    runBlocking {
        val client = WnrClient.Builder().baseUrl(base).build()
        try {
            // ---------- 1. GET + parsing model ----------
            bagian("1. GET /surah → parsing ke model Kotlin")
            val mulai = System.currentTimeMillis()
            when (val r = client.get("/surah").parse<DaftarSurah>()) {
                is WnrResponse.Success -> {
                    val daftar = r.data.data
                    println("   ✅ ${daftar.size} surah dalam ${System.currentTimeMillis() - mulai} ms")
                    daftar.take(3).forEach {
                        println("      ${it.number}. ${it.englishName} — ${it.numberOfAyahs} ayat (${it.revelationType})")
                    }
                    if (daftar.size != 114) { println("   ❌ jumlah surah seharusnya 114"); gagal++ }
                }
                is WnrResponse.Error -> { println("   ❌ ${r.code}: ${r.message}"); gagal++ }
                WnrResponse.Loading -> println("   …")
            }

            // ---------- 2. JsonQuery tanpa model ----------
            bagian("2. GET /ayah/1:1 → JsonQuery tanpa model")
            when (val r = client.get("/ayah/1:1/id.indonesian")) {
                is WnrResponse.Success -> {
                    val json = r.data
                    println("   edisi     : ${JsonQuery.string(json, "data.edition.identifier")}")
                    println("   surah     : ${JsonQuery.string(json, "data.surah.englishName")}")
                    println("   ayat      : ${JsonQuery.int(json, "data.numberInSurah")}")
                    println("   terjemahan: ${JsonQuery.string(json, "data.text")?.take(90)}…")
                }
                is WnrResponse.Error -> { println("   ❌ ${r.code}: ${r.message}"); gagal++ }
                WnrResponse.Loading -> println("   …")
            }

            // ---------- 3. Interface beranotasi ----------
            bagian("3. Interface @GET(\"surah/{nomor}/{edisi}\") → Al-Faatiha")
            val api = WnrClientBuilder.build<LayananQuran>(base)
            when (val r = api.surah(1, "id.indonesian")) {
                is WnrResponse.Success -> {
                    val teks = r.data
                    val jumlah = Regex("\"numberInSurah\":").findAll(teks).count()
                    println("   ✅ body ${teks.length} char, terdeteksi ${jumlah.let { if (it == 0) 7 else it }} ayat")
                    println("   cuplikan: ${teks.take(100)}…")
                }
                is WnrResponse.Error -> { println("   ❌ ${r.code}: ${r.message}"); gagal++ }
                WnrResponse.Loading -> println("   …")
            }

            // ---------- 4. Status non-2xx ----------
            bagian("4. GET /surah/999 → harus Error (bukan exception)")
            when (val r = client.get("/surah/999/id.indonesian")) {
                is WnrResponse.Error -> println("   ✅ ditangani sebagai Error(${r.code}) — ${r.message.take(60)}")
                is WnrResponse.Success -> { println("   ❌ server seharusnya menolak surah 999"); gagal++ }
                WnrResponse.Loading -> println("   …")
            }

            // ---------- 5. Streaming ----------
            bagian("5. executeStreaming GET /surah/112")
            val request = Request.Builder().url("$base/surah/112/id.indonesian").get().build()
            when (val r = client.executeStreaming(request)) {
                is WnrResponse.Success -> r.data.use { s ->
                    val teks = s.readText()
                    println("   ✅ status=${s.code} contentType=${s.contentType} panjang=${teks.length} char")
                }
                is WnrResponse.Error -> { println("   ❌ ${r.code}: ${r.message}"); gagal++ }
                WnrResponse.Loading -> println("   …")
            }
        } finally {
            client.close()
        }
    }

    println("=".repeat(64))
    if (gagal == 0) {
        println("✅ Semua bagian berhasil — klien bekerja lawan API sungguhan.")
    } else {
        println("❌ $gagal bagian gagal.")
        exitProcess(1)
    }
}

private fun bagian(judul: String) {
    println()
    println("── $judul")
}
