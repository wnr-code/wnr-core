/**
 * Nama File    : AutoMarkdownDocGenerator.kt
 * Versi        : v2.1.0-FinalMarkdownX
 * Dibuat Pada  : 10 April 2025
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 * Pengembang   : AEP (https://github.com/wnr-code)
 * Engine AI    : wnr-intelli-AEP
 *
 * Deskripsi    :
 * Generator otomatis file dokumentasi `.md` untuk seluruh fungsi
 * yang menggunakan anotasi `@AiEnhanced`. Output dapat digunakan untuk:
 * - Dokumentasi teknikal API internal/eksternal
 * - Auto-generated docs untuk GitHub Pages
 * - Pipeline CI/CD AI Trace / Audit Tooling
 *
 * Output akhir berupa file Markdown dengan struktur profesional dan siap publish.
 * Powered by SmartScan AI Engine · Kotlin 2.x · https://github.com/wnr-code
 */

 package com.wnr.tools

 import com.wnr.annotations.AiEnhanced
 import java.io.File
 import kotlin.reflect.full.findAnnotation
 import kotlin.reflect.jvm.kotlinFunction
 
 object AutoMarkdownDocGenerator {
 
     /**
      * Fungsi utama untuk memulai proses dokumentasi AI.
      * @param daftarClass List class yang akan dipindai
      * @param outputFile File output markdown hasil generate
      */
     fun generate(
         daftarClass: List<Class<*>>,
         outputFile: File = File("ai-enhanced-doc.md")
     ) {
         val builder = StringBuilder()
 
         builder.appendLine("```")
         builder.appendLine("╔═════════════════════════════════════════════╗")
         builder.appendLine("║      📄 Auto AI Doc Generator (WNR-AEP)     ║")
         builder.appendLine("║     SmartScan AI Engine · Kotlin 2.x       ║")
         builder.appendLine("║         https://github.com/wnr-code · by AEP           ║")
         builder.appendLine("╚═════════════════════════════════════════════╝")
         builder.appendLine("```")
         builder.appendLine()
         builder.appendLine("# 📌 Dokumentasi Fungsi AI (Auto-Generated)")
         builder.appendLine("> Dihasilkan otomatis oleh `wnr-intelli-AEP` engine · Kotlin 2.x+")
         builder.appendLine("> Powered by AEP – [https://github.com/wnr-code](https://github.com/wnr-code)")
         builder.appendLine()
 
         daftarClass.forEach { cls ->
             val fungsi = cls.methods.mapNotNull { method ->
                 val func = method.kotlinFunction ?: return@mapNotNull null
                 val ann = func.findAnnotation<AiEnhanced>() ?: return@mapNotNull null
                 Triple(method.name, ann.model, method.toGenericString())
             }
 
             if (fungsi.isNotEmpty()) {
                 builder.appendLine("## 🧩 Class: `${cls.name}`\n")
                 fungsi.forEachIndexed { index, (nama, model, signature) ->
                     builder.appendLine("### ${index + 1}. 🔹 `$nama()`")
                     builder.appendLine("- **Model AI**  : `$model`")
                     builder.appendLine("- **Signature** : `$signature`\n")
                 }
             }
         }
 
         builder.appendLine("---")
         builder.appendLine("✅ *Dokumentasi ini dihasilkan otomatis oleh `AutoMarkdownDocGenerator.kt`*")
         builder.appendLine("🔗 Powered by **wnr-intelli-AEP** | [https://github.com/wnr-code](https://github.com/wnr-code)")
         builder.appendLine("🕓 Tanggal Generate: ${java.time.LocalDate.now()}\n")
 
         outputFile.writeText(builder.toString())
         println("✅ Dokumentasi berhasil dibuat di: ${outputFile.absolutePath}")
     }
 }
 