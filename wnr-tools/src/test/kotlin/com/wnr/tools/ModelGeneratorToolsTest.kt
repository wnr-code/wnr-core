package com.wnr.tools

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class ModelGeneratorToolsTest {

    private val json = """
        {
            "id": 1,
            "user_name": "ani",
            "big_number": 9999999999,
            "rating": 4.5,
            "class": "10A",
            "address": { "city": "Tasikmalaya", "geo": { "lat": -7.32, "lng": 108.22 } },
            "tags": ["a", "b"],
            "friends": [ { "id": 2, "name": "Budi" } ],
            "nothing": null
        }
    """.trimIndent()

    @Test
    fun `menghasilkan data class dengan properti camelCase`() {
        val files = ModelGeneratorTools.generateModelFiles(json, "User")
        val root = files["User"] ?: error("class root tidak dihasilkan: ${files.keys}")

        assertTrue(root.contains("data class User("))
        assertTrue(root.contains("val userName: String"))
        assertTrue(root.contains("val bigNumber: Long"))
        assertTrue(root.contains("val rating: Double"))
        assertTrue(root.contains("val id: Int"))
    }

    @Test
    fun `nama properti yang merupakan keyword Kotlin di-escape`() {
        val files = ModelGeneratorTools.generateModelFiles(json, "User")
        val root = files.getValue("User")
        assertTrue(root.contains("val `class`: String"), "harus pakai backtick")
    }

    @Test
    fun `nested object menjadi class terpisah`() {
        val files = ModelGeneratorTools.generateModelFiles(json, "User")
        assertTrue(files.containsKey("Address"))
        assertTrue(files.containsKey("Geo"))
        assertTrue(files.getValue("User").contains("val address: Address"))
    }

    @Test
    fun `array of object menjadi List dan item class singular`() {
        val files = ModelGeneratorTools.generateModelFiles(json, "User")
        assertTrue(files.getValue("User").contains("val friends: List<Friend>"))
        assertTrue(files.containsKey("Friend"))
    }

    @Test
    fun `array primitif menjadi List tipe primitif`() {
        val files = ModelGeneratorTools.generateModelFiles(json, "User")
        assertTrue(files.getValue("User").contains("val tags: List<String>"))
    }

    @Test
    fun `nilai null menjadi Any nullable dengan default null`() {
        val files = ModelGeneratorTools.generateModelFiles(json, "User")
        assertTrue(files.getValue("User").contains("val nothing: Any? = null"))
    }

    @Test
    fun `mode GSON menambahkan SerializedName hanya saat nama berubah`() {
        val files = ModelGeneratorTools.generate(
            json,
            ModelGeneratorTools.Options(rootName = "User", serialization = ModelGeneratorTools.SerializationMode.GSON)
        )
        val root = files.getValue("User")
        assertTrue(root.contains("@SerializedName(\"user_name\") val userName: String"))
        assertFalse(root.contains("@SerializedName(\"id\")"), "nama sama tidak perlu anotasi")
    }

    @Test
    fun `root array menghasilkan typealias List`() {
        val files = ModelGeneratorTools.generateModelFiles("""[{"id":1}]""", "Items")
        assertTrue(files.getValue("Items").contains("typealias Items = List<Item>"))
        assertTrue(files.containsKey("Item"))
    }

    @Test
    fun `json tidak valid menghasilkan pesan error bukan exception`() {
        val files = ModelGeneratorTools.generateModelFiles("{ bukan json }", "X")
        assertTrue(files.containsKey("ERROR"))
    }

    @Test
    fun `nama class bentrok diberi suffix`() {
        val collision = """
            {
              "data": { "a": 1 },
              "info": { "data": { "b": 2 } }
            }
        """.trimIndent()
        val files = ModelGeneratorTools.generateModelFiles(collision, "Root")
        assertTrue(files.containsKey("Data"), "harus ada Data dan Data2: ${files.keys}")
        assertTrue(files.keys.any { it == "Data2" })
    }

    @Test
    fun `output single file berisi package dan import bila diminta`() {
        val options = ModelGeneratorTools.Options(
            rootName = "User",
            packageName = "com.example.model",
            serialization = ModelGeneratorTools.SerializationMode.GSON
        )
        val text = ModelGeneratorTools.renderSingleFile(ModelGeneratorTools.generate(json, options), options)

        assertTrue(text.contains("package com.example.model"))
        assertTrue(text.contains("import com.google.gson.annotations.SerializedName"))
        assertTrue(text.contains("data class User("))
    }
}
