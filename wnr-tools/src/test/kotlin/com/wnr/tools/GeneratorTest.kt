/**
 * Nama File    : GeneratorTest.kt
 * Versi        : v1.0.0
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    : Test untuk generator model (union array) dan OpenAPI.
 *                Ditempatkan di modul :wnr-tools karena memakai kelas dari
 *                modul tersebut — menjaga batas modul tetap bersih.
 */

package com.wnr.tools

import com.wnr.annotations.Body
import com.wnr.annotations.GET
import com.wnr.annotations.POST
import com.wnr.annotations.Path
import com.wnr.annotations.Query
import com.wnr.core.WnrResponse
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// ==================== FIXTURE ====================

data class GeneratorUser(val id: Long, val name: String?, val aktif: Boolean)

interface GeneratorApi {
    @GET("/users/{id}")
    suspend fun getUser(@Path("id") id: Long): WnrResponse<GeneratorUser>

    @GET("/users")
    suspend fun listUsers(@Query("page") page: Int, @Query("size") size: Int): WnrResponse<List<GeneratorUser>>

    @POST("/users")
    suspend fun createUser(@Body body: GeneratorUser): WnrResponse<GeneratorUser>
}

class GeneratorTest {

    // ==================== MODEL GENERATOR ====================

    @Test
    fun modelGenerator_menggabungkanElemenArrayBerbeda() {
        val json = """[{"id":1},{"id":2,"nama":"Ani"},{"id":3,"email":"a@b.c"}]"""
        val files = ModelGeneratorTools.generate(
            json,
            ModelGeneratorTools.Options(
                rootName = "User",
                serialization = ModelGeneratorTools.SerializationMode.GSON
            )
        )

        val model = files.entries.firstOrNull { it.key != "User" }?.value ?: files.values.first()
        assertTrue(model.contains("id"), "harus punya id")
        assertTrue(model.contains("nama"), "harus punya nama dari elemen kedua")
        assertTrue(model.contains("email"), "harus punya email dari elemen ketiga")
        assertTrue(model.contains("nama: String?"), "nama harus nullable karena tidak selalu ada")
    }

    @Test
    fun modelGenerator_menghormatiOpsiMergeArray() {
        val json = """[{"id":1},{"id":2,"nama":"Ani"}]"""
        val files = ModelGeneratorTools.generate(
            json,
            ModelGeneratorTools.Options(rootName = "Item", mergeArrayElements = false)
        )
        val model = files.entries.firstOrNull { it.key != "Item" }?.value ?: files.values.first()
        assertTrue(model.contains("id"))
        assertTrue(!model.contains("nama"), "tanpa merge, hanya elemen pertama yang dipakai")
    }

    // ==================== OPENAPI ====================

    @Test
    fun openApi_menghasilkanSpesifikasiDariInterface() {
        val json = OpenApiGenerator.generate(
            services = listOf(GeneratorApi::class.java),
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
        assertTrue(json.contains("GeneratorApi"))
    }

    @Test
    fun openApi_markdownBerisiTabelEndpoint() {
        val md = OpenApiGenerator.markdown(
            listOf(GeneratorApi::class.java),
            OpenApiGenerator.Options(title = "Demo API")
        )
        assertTrue(md.contains("# Demo API"))
        assertTrue(md.contains("`/users/{id}`"))
        assertTrue(md.contains("Daftar Endpoint (3)"))
    }

    @Test
    fun openApi_menulisFileJson() {
        val file = java.io.File.createTempFile("openapi", ".json")
        try {
            OpenApiGenerator.writeToFile(file, listOf(GeneratorApi::class.java))
            val isi = file.readText()
            assertTrue(isi.contains("\"openapi\":\"3.0.3\""))
            assertTrue(isi.contains("/users"))
            assertEquals(true, isi.length > 100)
        } finally {
            file.delete()
        }
    }
}
