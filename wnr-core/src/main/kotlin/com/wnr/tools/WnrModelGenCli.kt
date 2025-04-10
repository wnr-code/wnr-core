/**
 * Nama File    : ModelGenCli.kt
 * Versi        : v2.0.0-CLI+AutoModel
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 * Dibantu oleh : Intelligent AI Development Supreme AI-X
 *
 * Deskripsi    :
 * CLI tool untuk generate data class Kotlin dari file JSON.
 * Cocok untuk dev tools, CI/CD, atau saat bikin prototipe cepat.
 *
 * Argumen:
 * -i, --input    Path ke file JSON input (wajib)
 * -o, --output   Folder tujuan hasil .kt (default: output-model)
 * -r, --root     Nama root class Kotlin (default: RootModel)
 *
 * Contoh penggunaan:
 * $ kotlin ModelGenCli.kt -i input.json -o app/models -r UserModel
 *
 * Dukungan     : https://trakteer.id/anichinapk/tip?open=true
 * Situs Utama  : https://wnr.app
 */

 package com.wnr.tools

 import kotlinx.cli.*
 import java.io.File
 
 fun main(args: Array<String>) {
     val parser = ArgParser("wnr-modelgen")
 
     val input by parser.option(
         ArgType.String, shortName = "i", description = "Path ke file JSON input"
     ).required()
 
     val output by parser.option(
         ArgType.String, shortName = "o", description = "Folder output untuk model .kt"
     ).default("output-model")
 
     val rootClass by parser.option(
         ArgType.String, shortName = "r", description = "Nama class utama"
     ).default("RootModel")
 
     parser.parse(args)
 
     val inputFile = File(input)
     if (!inputFile.exists()) {
         println("❌ File input tidak ditemukan: ${inputFile.absolutePath}")
         return
     }
 
     val jsonContent = inputFile.readText()
 
     println("🔍 Memproses JSON untuk model root: $rootClass")
     val generated = ModelGeneratorTools.generateModelFiles(jsonContent, rootClass)
 
     val outputDir = File(output)
     outputDir.mkdirs()
 
     generated.forEach { (filename, content) ->
         val file = File(outputDir, "$filename.kt")
         file.writeText(content)
         println("✅ Ditulis: ${file.absolutePath}")
     }
 
     println("🎯 Selesai! Semua model tersimpan di: ${outputDir.absolutePath}")
 }
 