/**
 * Nama File    : RecursiveModelGenerator.kt
 * Versi        : v3.1.0-AuditFix
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * Generate banyak file data class dari JSON (satu class per file).
 *
 * Catatan audit (2026-12), BUG yang diperbaiki:
 * 1. `inferType()` punya efek samping (menulis file) sehingga file bisa ditulis
 *    dua kali dan nama class tidak konsisten dengan tipe yang dipakai.
 * 2. `JsonPrimitive` belum di-import → error kompilasi di package com.wnr.core.
 * 3. Sekarang memakai [ModelGeneratorTools] (satu mesin generate, hasil konsisten).
 */

package com.wnr.tools

import java.io.File

object RecursiveModelGenerator {

    /**
     * Generate model ke folder [outputDir].
     * @return daftar file yang ditulis
     */
    fun generateAll(
        json: String,
        rootName: String = "RootModel",
        outputDir: String,
        packageName: String? = null
    ): List<File> {
        val options = ModelGeneratorTools.Options(
            rootName = rootName,
            packageName = packageName,
            serialization = ModelGeneratorTools.SerializationMode.NONE
        )
        val generated = ModelGeneratorTools.generate(json, options)
        val dir = File(outputDir).apply { mkdirs() }

        return generated.map { (className, content) ->
            val file = File(dir, "${ModelGeneratorTools.sanitizeFileName(className)}.kt")
            file.writeText(
                buildString {
                    packageName?.let { appendLine("package $it"); appendLine() }
                    append(content)
                }
            )
            file
        }
    }
}
