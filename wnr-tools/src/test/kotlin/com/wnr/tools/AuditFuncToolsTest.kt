/**
 * Nama File    : AuditFuncToolsTest.kt
 * Versi        : v1.0.0
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    : Regression test audit fungsional 2.3.1 untuk modul wnr-tools
 *                (F-16, F-17, F-18, F-20, F-21).
 */

package com.wnr.tools

import com.wnr.annotations.Body
import com.wnr.annotations.GET
import com.wnr.annotations.POST
import com.wnr.core.WnrResponse
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AuditFuncToolsTest {

    data class Pengguna(val id: Int, val nama: String)

    interface AuditApi {
        @GET("/users")
        suspend fun daftar(): WnrResponse<List<Pengguna>>

        @POST("/users")
        suspend fun simpan(@Body data: Map<String, Int>): WnrResponse<Pengguna>
    }

    // ============ F-21: bentuk tunggal nama class ============

    @Test
    fun generator_pluralTidakMenghasilkanNamaAneh() {
        val files = ModelGeneratorTools.generateModelFiles(
            """{"addresses":[{"city":"Bandung"}],"categories":[{"name":"x"}],"boxes":[{"w":1}]}""",
            "Root"
        )
        assertTrue(files.containsKey("Address"), "addresses → Address, didapat: ${files.keys}")
        assertTrue(files.containsKey("Category"), "categories → Category, didapat: ${files.keys}")
        assertTrue(files.containsKey("Box"), "boxes → Box, didapat: ${files.keys}")
    }

    // ============ F-20: array dengan tipe campuran ============

    @Test
    fun generator_arrayCampuranMenjadiAny() {
        val files = ModelGeneratorTools.generateModelFiles("""{"values":[1,"dua",true]}""", "Root")
        val isi = files.getValue("Root")
        assertTrue(
            isi.contains("val values: List<Any?>"),
            "array campuran tidak boleh dipaksa jadi satu tipe primitif:\n$isi"
        )
    }

    // ============ F-16: angka di luar jangkauan Long ============

    @Test
    fun generator_angkaRaksasaMenjadiDouble() {
        val files = ModelGeneratorTools.generateModelFiles(
            """{"id":1,"besar":123456789012345678901234567890,"panjang":123456789012345}""",
            "Root"
        )
        val isi = files.getValue("Root")
        assertTrue(isi.contains("val id: Int"), isi)
        assertTrue(isi.contains("val panjang: Long"), isi)
        assertTrue(isi.contains("val besar: Double"), "angka > Long tidak boleh jadi Int:\n$isi")
    }

    // ============ F-17: tipe respons endpoint terbaca ============

    @Test
    fun openApi_tipeResponsTerisi() {
        val endpoints = OpenApiGenerator.endpointsOf(listOf(AuditApi::class.java))
        val daftar = endpoints.first { it.function == "daftar" }
        assertEquals("List<Pengguna>", daftar.responseType, "payload WnrResponse harus terbaca")

        val simpan = endpoints.first { it.function == "simpan" }
        assertEquals("Pengguna", simpan.responseType)
    }

    // ============ F-18: nama tipe generik rapi ============

    @Test
    fun openApi_namaTipeTidakMembocorkanPackageKotlin() {
        val endpoints = OpenApiGenerator.endpointsOf(listOf(AuditApi::class.java))
        val body = endpoints.first { it.function == "simpan" }.params.first { it.location == "body" }
        assertEquals("Map<String, Int>", body.type, "nama tipe harus rapi tanpa `kotlin.collections.`")

        val json = OpenApiGenerator.generate(listOf(AuditApi::class.java))
        assertTrue(!json.contains("kotlin.collections"), "spesifikasi OpenAPI tidak boleh memuat nama package Kotlin")
        assertTrue(json.contains("\"items\""), "schema array harus punya items: $json")
    }

    // ============ F-16 (schema): angka raksasa bukan int32 ============

    @Test
    fun schema_angkaRaksasaTidakDilaporkanInt32() {
        val file = java.io.File.createTempFile("wnr-schema-big", ".json")
        try {
            assertTrue(
                JsonSchemaExporter.exportToSwaggerSchema(
                    jsonString = """{"nilai":123456789012345678901234567890}""",
                    outputFilePath = file.absolutePath
                )
            )
            val text = file.readText()
            assertTrue(text.contains("\"number\""), "angka raksasa harus number, bukan integer/int32:\n$text")
        } finally {
            file.delete()
        }
    }
}
