/**
 * Nama File    : ModelGeneratorTools.kt
 * Versi        : v3.0.0-AuditFix
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * Satu-satunya "mesin" generator data class Kotlin dari JSON.
 * Dipakai oleh AutoModelGenerator, RecursiveModelGenerator, dan CLI.
 *
 * Catatan audit (2026-12), BUG yang diperbaiki:
 * 1. Dulu ada TIGA implementasi generator yang hampir sama, masing-masing dengan
 *    bug sendiri (nama property tidak camelCase, nested class bisa bentrok nama,
 *    file ditulis ulang berkali-kali, dsb). Sekarang satu implementasi.
 * 2. Nama yang bertabrakan otomatis diberi suffix, keyword Kotlin di-escape,
 *    dan tipe null/array campuran ditangani dengan benar.
 * 3. Output bisa langsung dikompilasi: ada `package` opsional dan import yang tepat.
 */

package com.wnr.tools

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.util.Locale

object ModelGeneratorTools {

    /** Mode anotasi serialisasi pada model yang dihasilkan. */
    enum class SerializationMode { NONE, GSON, KOTLINX }

    /**
     * @param rootName nama class root
     * @param packageName bila diisi, file output diawali `package ...`
     * @param serialization mode anotasi (@SerializedName / @SerialName / tanpa anotasi)
     * @param nullableProperties beri nilai default `null` pada properti nullable
     */
    data class Options(
        val rootName: String = "RootModel",
        val packageName: String? = null,
        val serialization: SerializationMode = SerializationMode.NONE,
        val nullableProperties: Boolean = true,
        val maxDepth: Int = 40,
        /** Gabungkan semua elemen array objek menjadi satu class (union key). */
        val mergeArrayElements: Boolean = true
    )

    /** API lama (kompatibel): Map<namaFile, isiFile>. */
    fun generateModelFiles(json: String, rootName: String): Map<String, String> =
        generate(json, Options(rootName = rootName, serialization = SerializationMode.NONE))

    /** API lengkap. */
    fun generate(json: String, options: Options = Options()): Map<String, String> {
        val parsed = try {
            JsonParser.parseString(json.trim())
        } catch (e: Exception) {
            return mapOf(
                "ERROR" to "// ❌ JSON tidak valid: ${e.message}\n"
            )
        }

        // Normalisasi: array berisi banyak objek berbeda digabung jadi satu objek
        // (union semua key) supaya model tidak hanya menangkap elemen pertama.
        val merged = if (options.mergeArrayElements) JsonSampleMerger.merge(parsed) else JsonSampleMerger.Result(parsed, emptyMap())
        val root = merged.element

        val builder = ClassBuilder(options, merged.nullableKeys)

        when {
            root.isJsonObject -> {
                val rootName = builder.unique(builder.className(options.rootName))
                builder.buildClass(rootName, root.asJsonObject, 0)
            }

            root.isJsonArray -> {
                val array = root.asJsonArray
                val firstObject = array.firstOrNull { it.isJsonObject }
                val rootClassName = builder.unique(builder.className(options.rootName))
                if (firstObject != null) {
                    val itemName = builder.unique(builder.singular(rootClassName))
                    builder.buildClass(itemName, firstObject.asJsonObject, 1)
                    builder.addAlias(rootClassName, "List<$itemName>")
                } else {
                    val elementType = builder.primitiveType(array.firstOrNull())
                    builder.addAlias(rootClassName, "List<$elementType>")
                }
            }

            else -> builder.addAlias(builder.unique(builder.className(options.rootName)), builder.primitiveType(root))
        }

        return builder.files
    }

    // =============================== INTERNAL ===============================

    private class ClassBuilder(
        private val options: Options,
        private val nullableKeys: Map<JsonObject, Set<String>> = emptyMap()
    ) {

        /** className → isi class / typealias */
        val files = LinkedHashMap<String, String>()
        private val usedNames = mutableSetOf<String>()

        fun className(raw: String): String = pascalCase(raw).ifBlank { "Model" }

        /**
         * Bentuk tunggal sederhana untuk nama class dari key array.
         *
         * Audit 2.3.1 (F-21): dulu hanya membuang huruf `s` terakhir, sehingga
         * `addresses` → `Addresse`, `categories` → `Categorie`, `boxes` → `Boxe`.
         */
        fun singular(name: String): String {
            val lower = name.lowercase()
            return when {
                // categories → category
                lower.endsWith("ies") && name.length > 3 -> name.dropLast(3) + "y"
                // addresses / dishes / batches / boxes / quizzes → -es
                lower.endsWith("sses") || lower.endsWith("shes") ||
                    lower.endsWith("ches") || lower.endsWith("xes") ||
                    lower.endsWith("zes") -> name.dropLast(2)
                // users → user, tapi status/analysis (berakhiran "us"/"ss") dibiarkan
                lower.endsWith("s") && !lower.endsWith("ss") && !lower.endsWith("us") -> name.dropLast(1)
                else -> name
            }
        }

        /** Nama unik untuk class baru (hindari tabrakan). */
        fun unique(base: String): String = uniqueName(base)

        private fun uniqueName(base: String): String {
            var candidate = base
            var counter = 2
            while (candidate in usedNames) {
                candidate = "$base$counter"
                counter++
            }
            usedNames.add(candidate)
            return candidate
        }

        fun addAlias(alias: String, target: String) {
            usedNames.add(alias)
            files[alias] = "typealias $alias = $target\n"
        }

        /** [name] harus sudah unik (hasil [uniqueName]). */
        fun buildClass(className: String, obj: JsonObject, depth: Int) {
            if (className in files) return
            usedNames.add(className)

            val lines = mutableListOf<String>()
            val nullableForObject = nullableKeys[obj].orEmpty()
            obj.entrySet().forEach { (key, value) ->
                val prop = propertyName(key)
                var type = resolveType(value, prop, depth)
                if (key in nullableForObject && !type.endsWith("?")) type = "$type?"
                val default = if (options.nullableProperties && type.endsWith("?")) " = null" else ""
                val annotation = nameAnnotation(key, prop)
                lines += "    ${annotation}val $prop: $type$default"
            }

            val body = buildString {
                appendLine("data class $className(")
                appendLine(lines.joinToString(",\n"))
                appendLine(")")
            }
            files[className] = body
        }

        /** Anotasi nama field bila berbeda dari nama JSON asli. */
        private fun nameAnnotation(jsonKey: String, prop: String): String {
            val cleanProp = prop.removeSurrounding("`")
            if (cleanProp == jsonKey) return ""
            return when (options.serialization) {
                SerializationMode.GSON -> "@SerializedName(\"$jsonKey\") "
                SerializationMode.KOTLINX -> "@SerialName(\"$jsonKey\") "
                SerializationMode.NONE -> ""
            }
        }

        fun resolveType(value: JsonElement, hint: String, depth: Int): String {
            if (depth > options.maxDepth) return "Map<String, Any?>"
            if (value.isJsonNull) return "Any?"
            if (value.isJsonPrimitive) return primitiveType(value)

            if (value.isJsonObject) {
                val nested = uniqueName(className(hint))
                buildClass(nested, value.asJsonObject, depth + 1)
                return nested
            }

            if (value.isJsonArray) {
                val array = value.asJsonArray
                val elements = array.filterNot { it.isJsonNull }
                if (elements.isEmpty()) return "List<Any?>"

                val hasNull = elements.size != array.size()

                // Audit 2.3.1 (F-20): dulu hanya elemen PERTAMA yang menentukan tipe,
                // sehingga `[1, "teks"]` menjadi `List<Int>` (salah & tidak bisa diparse).
                // Elemen dengan tipe berbeda → `Any?` agar model tetap valid.
                val perElement = elements.map { element ->
                    when {
                        element.isJsonObject -> {
                            val nested = uniqueName(singular(className(hint)))
                            buildClass(nested, element.asJsonObject, depth + 1)
                            nested
                        }
                        element.isJsonArray -> resolveType(element, hint, depth + 1)
                        else -> primitiveType(element)
                    }
                }
                val distinct = perElement.distinct()
                val elementName = when {
                    distinct.size == 1 -> distinct.first()
                    // Semua primitif tapi tipe berbeda → Any? (aman, tetap bisa diparse)
                    distinct.all { it in PRIMITIVE_TYPES } -> "Any?"
                    else -> distinct.first()
                }

                val nullableElement = hasNull && !elementName.endsWith("?")
                return "List<${elementName}${if (nullableElement) "?" else ""}>"
            }

            return "Any?"
        }

        fun primitiveType(value: JsonElement?): String {
            if (value == null || value.isJsonNull) return "Any?"
            if (!value.isJsonPrimitive) return "Any?"
            val p = value.asJsonPrimitive
            return when {
                p.isBoolean -> "Boolean"
                p.isNumber -> {
                    val raw = p.asString
                    when {
                        raw.contains('.') || raw.contains('e', true) -> "Double"
                        // Audit 2.3.1 (F-16): angka di luar jangkauan Long dulu jatuh ke
                        // `Int` (salah). Sekarang dianggap Double.
                        raw.toLongOrNull() == null -> "Double"
                        raw.toLongOrNull()!! > Int.MAX_VALUE || raw.toLongOrNull()!! < Int.MIN_VALUE -> "Long"
                        else -> "Int"
                    }
                }
                else -> "String"
            }
        }

        /** "user_name" → "userName"; keyword Kotlin di-escape dengan backtick. */
        fun propertyName(raw: String): String {
            val cleaned = raw.trim()
                .replace(Regex("[^A-Za-z0-9_]"), "_")
                .replace(Regex("_+"), "_")
                .trim('_')

            val safe = if (cleaned.isEmpty() || cleaned.first().isDigit()) "f_$cleaned" else cleaned
            val camel = safe.split('_').filter { it.isNotEmpty() }
                .joinToString("") { part ->
                    part.replaceFirstChar { it.uppercaseChar() }
                }
                .replaceFirstChar { it.lowercaseChar() }
                .ifBlank { "field" }

            return if (camel in KOTLIN_KEYWORDS) "`$camel`" else camel
        }

        /** "user_name" → "UserName" */
        fun pascalCase(raw: String): String {
            val cleaned = raw.trim()
                .replace(Regex("[^A-Za-z0-9_]"), "_")
                .replace(Regex("_+"), "_")
                .trim('_')
            val safe = if (cleaned.isEmpty() || cleaned.first().isDigit()) "Model_$cleaned" else cleaned
            return safe.split('_').filter { it.isNotEmpty() }
                .joinToString("") { it.replaceFirstChar { c -> c.uppercaseChar() } }
                .ifBlank { "Model" }
        }
    }

    /** Tipe primitif yang dihasilkan generator (dipakai untuk deteksi array campuran). */
    private val PRIMITIVE_TYPES = setOf("String", "Int", "Long", "Double", "Boolean", "Any?")

    /** Kumpulan kata kunci Kotlin yang tidak boleh dipakai sebagai nama properti. */
    private val KOTLIN_KEYWORDS = setOf(
        "as", "break", "class", "continue", "do", "else", "false", "for", "fun", "if",
        "in", "interface", "is", "null", "object", "package", "return", "super", "this",
        "throw", "true", "try", "typealias", "typeof", "val", "var", "when", "while",
        "by", "catch", "constructor", "delegate", "dynamic", "field", "file", "finally",
        "get", "import", "init", "param", "property", "receiver", "set", "setparam",
        "where", "it", "out"
    )

    /** Bungkus beberapa file jadi satu sumber Kotlin (dipakai AutoModelGenerator). */
    /**
     * Menggabungkan banyak sampel array menjadi satu objek "union".
     * Contoh: `[{"id":1},{"id":2,"nama":"Ani"}]` → `{"id":1,"nama":"Ani"}` dengan
     * `nama` ditandai nullable karena tidak selalu ada.
     */
    internal object JsonSampleMerger {

        data class Result(
            val element: JsonElement,
            val nullableKeys: Map<JsonObject, Set<String>>
        )

        fun merge(element: JsonElement): Result {
            val acc = java.util.IdentityHashMap<JsonObject, MutableSet<String>>()
            val merged = mergeElement(element, acc)
            return Result(merged, acc.toMap())
        }

        private fun mergeElement(element: JsonElement, acc: MutableMap<JsonObject, MutableSet<String>>): JsonElement =
            when {
                element.isJsonObject -> {
                    val copy = JsonObject()
                    element.asJsonObject.entrySet().forEach { (key, value) ->
                        copy.add(key, mergeElement(value, acc))
                    }
                    copy
                }
                element.isJsonArray -> mergeArray(element.asJsonArray, acc)
                else -> element
            }

        private fun mergeArray(array: com.google.gson.JsonArray, acc: MutableMap<JsonObject, MutableSet<String>>): JsonElement {
            val elements = array.map { mergeElement(it, acc) }
            val objects = elements.filter { it.isJsonObject }.map { it.asJsonObject }
            if (objects.isEmpty()) {
                return com.google.gson.JsonArray().apply { elements.forEach { add(it) } }
            }

            val merged = JsonObject()
            val keys = LinkedHashSet<String>()
            objects.forEach { obj -> obj.keySet().forEach { keys += it } }

            val nullables = mutableSetOf<String>()
            keys.forEach { key ->
                val values = objects.map { it.get(key) }
                val present = values.filterNotNull().filterNot { it.isJsonNull }
                if (present.isEmpty()) {
                    merged.add(key, com.google.gson.JsonNull.INSTANCE)
                    nullables += key
                } else {
                    if (present.size != objects.size) nullables += key
                    merged.add(key, present.first())
                }
            }
            if (nullables.isNotEmpty()) acc[merged] = nullables

            return com.google.gson.JsonArray().apply { add(merged) }
        }
    }

    fun renderSingleFile(
        files: Map<String, String>,
        options: Options
    ): String {
        val header = buildString {
            appendLine("// 🧩 Generated by wnr-core ModelGeneratorTools (${java.time.LocalDate.now()})")
            appendLine("// JSON ➜ Kotlin data class")
            options.packageName?.let { appendLine("package $it") }
            appendLine()
            when (options.serialization) {
                SerializationMode.GSON -> appendLine("import com.google.gson.annotations.SerializedName")
                SerializationMode.KOTLINX -> {
                    appendLine("import kotlinx.serialization.SerialName")
                    appendLine("import kotlinx.serialization.Serializable")
                }
                SerializationMode.NONE -> Unit
            }
            appendLine()
        }

        val body = files.entries
            .filter { it.key != "ERROR" }
            .joinToString("\n") { (_, content) ->
                if (options.serialization == SerializationMode.KOTLINX && content.contains("data class")) {
                    content.replace("data class", "@Serializable\ndata class")
                } else {
                    content
                }
            }

        val error = files["ERROR"]
        return if (error != null) error else header + body
    }

    /** Sanitasi nama file agar aman di semua OS. */
    fun sanitizeFileName(name: String): String =
        name.replace(Regex("[^A-Za-z0-9_.-]"), "_").lowercase(Locale.ROOT)
}
