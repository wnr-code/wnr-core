/**
 * Nama File    : JsonSchemaExporterTest.kt
 * Versi        : v1.0.0
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    : Test JsonSchemaExporter (JSON contoh → OpenAPI, dan
 *                data class → JSON Schema draft-07).
 */

package com.wnr.tools

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private data class SkemaAlamat(val kota: String, val kodePos: String?)

private data class SkemaUser(
    val id: Long,
    val nama: String,
    val aktif: Boolean,
    val alamat: SkemaAlamat,
    val tag: List<String>,
    val catatan: String? = null
)

class JsonSchemaExporterTest {

    @Test
    fun schemaForClass_menghasilkanDraft07DenganPropertiesDanRequired() {
        val schema = JsonSchemaExporter.exportClassJson<SkemaUser>()

        assertTrue(schema.contains("\"\$schema\":\"http://json-schema.org/draft-07/schema#\""))
        assertTrue(schema.contains("\"title\":\"SkemaUser\""))
        assertTrue(schema.contains("\"type\":\"object\""))

        // properti tipe
        assertTrue(schema.contains("\"id\""))
        assertTrue(schema.contains("\"integer\""))
        assertTrue(schema.contains("\"boolean\""))

        // nullable → ["string","null"]
        assertTrue(schema.contains("[\"string\",\"null\"]"))

        // list → array + items
        assertTrue(schema.contains("\"array\""))
        assertTrue(schema.contains("\"items\""))

        // nested class ikut diekspor
        assertTrue(schema.contains("\"alamat\""))
        assertTrue(schema.contains("\"kota\""))

        // required: id, nama, aktif, alamat, tag — TANPA catatan (punya default)
        assertTrue(schema.contains("\"required\":["))
        assertTrue(schema.contains("\"catatan\""), "properti tetap muncul di properties")
    }

    @Test
    fun schemaForClass_memakaiClassSebagaiSumberKebenaran() {
        val schema = JsonSchemaExporter.schemaForClass(SkemaAlamat::class.java)
        val tipe = schema.get("type")
        assertTrue(tipe != null && tipe.isJsonPrimitive)
        assertEquals("object", tipe.asJsonPrimitive.asString)
        assertTrue(schema.has("properties"))
        val props = schema.get("properties")
        assertTrue(props != null && props.isJsonObject)
        val kodePos = props.asJsonObject.get("kodePos")
        assertFalse(kodePos == null || kodePos.isJsonPrimitive)
    }

    @Test
    fun exportToSwaggerSchema_menulisFileOpenApi() {
        val file = java.io.File.createTempFile("wnr-schema", ".json")
        try {
            val ok = JsonSchemaExporter.exportToSwaggerSchema(
                jsonString = """{"id":1,"nama":"Ani","skor":9.5,"aktif":true}""",
                outputFilePath = file.absolutePath,
                title = "Contoh",
                version = "1.2.3"
            )
            assertTrue(ok, "fungsi harus mengembalikan true")
            val isi = file.readText()
            assertTrue(isi.contains("\"openapi\""))
            assertTrue(isi.contains("Contoh"))
            assertTrue(isi.contains("1.2.3"))
            assertTrue(isi.contains("GeneratedModel"))
        } finally {
            file.delete()
        }
    }
}
