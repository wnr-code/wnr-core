/**
 * Nama File    : CliTest.kt
 * Versi        : v1.0.0
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    : Regression test CLI generator model (audit 2.1.1, temuan B-13):
 *                opsi panjang --input/--output/--root/--package dulu diabaikan.
 */

package com.wnr.tools

import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CliTest {

    private fun tempDir(prefix: String): File =
        File.createTempFile(prefix, "").let { file ->
            file.delete()
            file.mkdirs()
            file
        }

    @Test
    fun cli_menerimaOpsiPanjang() {
        val dir = tempDir("wnr-cli")
        val input = File(dir, "input.json").apply {
            writeText("""{"id":1,"nama":"Ani","alamat":{"kota":"Tasikmalaya"}}""")
        }
        val out = File(dir, "model")

        WnrModelGenCli.main(
            arrayOf(
                "--input", input.absolutePath,
                "--output", out.absolutePath,
                "--root", "Pesanan",
                "--package", "com.contoh.model"
            )
        )

        val files = out.listFiles()?.map { it.name }?.sorted().orEmpty()
        assertTrue(files.isNotEmpty(), "harus ada file hasil generate")
        val rootFile = out.listFiles()?.firstOrNull { it.readText().contains("class Pesanan") }
        assertTrue(rootFile != null, "file dengan class Pesanan harus ada, isi: $files")

        val isi = rootFile!!.readText()
        assertTrue(isi.contains("package com.contoh.model"), "package harus ditulis")
        assertTrue(isi.contains("data class Pesanan"), "class root harus benar")
        assertTrue(isi.contains("val id"), "properti harus terbaca")
        assertTrue(isi.contains("@SerializedName(\"nama\")") || isi.contains("val nama"), "nama harus ada")
    }

    @Test
    fun cli_importSerializedNameHanyaSaatDipakai() {
        val dir = tempDir("wnr-cli-import")
        val input = File(dir, "input.json").apply { writeText("""{"user_id":1}""") }
        val out = File(dir, "model")

        WnrModelGenCli.main(
            arrayOf("-i", input.absolutePath, "-o", out.absolutePath, "-r", "Akun")
        )

        val isi = out.listFiles()!!.first().readText()
        assertTrue(isi.contains("@SerializedName(\"user_id\")"), "snake_case perlu annotation")
        assertTrue(
            isi.contains("import com.google.gson.annotations.SerializedName"),
            "import wajib ada bila annotation dipakai"
        )

        // tanpa snake_case → tidak perlu import
        val dir2 = tempDir("wnr-cli-import2")
        val input2 = File(dir2, "input.json").apply { writeText("""{"id":1,"nama":"Ani"}""") }
        val out2 = File(dir2, "model")
        WnrModelGenCli.main(arrayOf("-i", input2.absolutePath, "-o", out2.absolutePath, "-r", "Polos"))
        val isi2 = out2.listFiles()!!.first().readText()
        assertFalse(
            isi2.contains("import com.google.gson.annotations.SerializedName"),
            "import tidak boleh ada bila tidak dipakai"
        )
    }

    @Test
    fun cli_inputTidakAdaTidakCrash() {
        // Hanya memastikan tidak melempar exception dan tidak menulis file.
        val dir = tempDir("wnr-cli-missing")
        val out = File(dir, "model")
        WnrModelGenCli.main(arrayOf("-i", File(dir, "tidak-ada.json").absolutePath, "-o", out.absolutePath))
        assertEquals(false, out.exists() && out.listFiles()?.isNotEmpty() == true)
    }
}
