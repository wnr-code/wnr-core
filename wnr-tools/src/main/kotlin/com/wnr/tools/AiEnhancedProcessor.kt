/**
 * Nama File    : AiEnhancedProcessor.kt
 * Versi        : v2.1.1-AuditFix
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 * Pengembang   : AEP
 *
 * Deskripsi    :
 * Pemindai anotasi @AiEnhanced pada class/fungsi, dengan tiga mode output
 * (BASIC / DETAILED / ADVANCED JSON).
 *
 * Catatan audit (2026-12):
 * - `org.json` (hanya tersedia di Android) diganti Gson, sehingga tool ini jalan
 *   di JVM biasa dan bisa dipakai di pipeline CI.
 */

package com.wnr.tools

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.wnr.annotations.AiEnhanced
import com.wnr.core.WnrBanner
import kotlin.reflect.full.findAnnotation
import kotlin.reflect.jvm.kotlinFunction

object AiEnhancedProcessor {

    enum class ScanMode { BASIC, DETAILED, ADVANCED }

    /** Jalankan pemindaian dan cetak hasilnya. */
    fun scan(
        daftarClass: List<Class<*>>,
        mode: ScanMode = ScanMode.BASIC
    ): List<AiFunctionInfo> {
        println("🤖 Memulai scan anotasi @AiEnhanced dalam mode: $mode...\n")

        val all = mutableListOf<AiFunctionInfo>()
        val jsonOutput = JsonArray()

        daftarClass.forEach { cls ->
            val found = scanClass(cls)
            all += found
            if (found.isEmpty()) return@forEach

            when (mode) {
                ScanMode.BASIC -> {
                    println("📦 Class: ${cls.name}")
                    found.forEach {
                        println("   🔹 Fungsi: ${it.methodName}() → Model: ${it.model}")
                    }
                }

                ScanMode.DETAILED -> {
                    println("📦 Class: ${cls.name}")
                    found.forEach {
                        println("   🔸 Nama Fungsi : ${it.methodName}")
                        println("   🔸 Model AI    : ${it.model}")
                        println("   🔸 Signature   : ${it.signature}")
                        println("   -----------------------------------")
                    }
                }

                ScanMode.ADVANCED -> {
                    val classJson = JsonObject().apply {
                        addProperty("class", cls.name)
                        add("aiFunctions", JsonArray().apply {
                            found.forEach { info ->
                                add(JsonObject().apply {
                                    addProperty("method", info.methodName)
                                    addProperty("model", info.model)
                                    addProperty("signature", info.signature)
                                })
                            }
                        })
                    }
                    jsonOutput.add(classJson)
                }
            }
        }

        if (mode == ScanMode.ADVANCED) {
            println("📤 JSON Output:")
            println(GsonBuilder().setPrettyPrinting().create().toJson(jsonOutput))
        }

        WnrBanner.printPoweredByBanner()
        println("\n✅ Scan selesai. Total fungsi AI ditemukan: ${all.size}")
        return all
    }

    private fun scanClass(cls: Class<*>): List<AiFunctionInfo> {
        val result = mutableListOf<AiFunctionInfo>()
        cls.methods.forEach { method ->
            val annotation = method.kotlinFunction?.findAnnotation<AiEnhanced>() ?: return@forEach
            result.add(
                AiFunctionInfo(
                    methodName = method.name,
                    model = annotation.model,
                    signature = method.toGenericString()
                )
            )
        }
        return result
    }

    data class AiFunctionInfo(
        val methodName: String,
        val model: String,
        val signature: String
    )
}
