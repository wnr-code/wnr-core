/**
 * Nama File    : OpenApiGenerator.kt
 * Versi        : v1.0.0 (baru di wnr-core 2.0.0)
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * Menghasilkan spesifikasi **OpenAPI 3.0.3** (JSON) dan dokumentasi **Markdown**
 * langsung dari interface API beranotasi. Satu sumber kebenaran: kode Kotlin.
 *
 * Hasil JSON bisa langsung dibuka di Swagger Editor / Postman / Redoc.
 *
 * Contoh:
 * ```
 * val json = OpenApiGenerator.generate(
 *     services = listOf(UserApi::class.java, AuthApi::class.java),
 *     options = OpenApiGenerator.Options(
 *         title = "WNR API",
 *         version = "2.0.0",
 *         serverUrl = "https://api.example.com"
 *     )
 * )
 * File("openapi.json").writeText(json)
 *
 * val md = OpenApiGenerator.markdown(...)      // untuk README/docs
 * ```
 */

package com.wnr.tools

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.wnr.annotations.Body
import com.wnr.annotations.DELETE
import com.wnr.annotations.GET
import com.wnr.annotations.Header
import com.wnr.annotations.HeaderMap
import com.wnr.annotations.PATCH
import com.wnr.annotations.POST
import com.wnr.annotations.PUT
import com.wnr.annotations.Path
import com.wnr.annotations.Query
import com.wnr.annotations.QueryMap
import com.wnr.core.WnrResponse
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Type
import kotlin.reflect.KFunction
import kotlin.reflect.KParameter
import kotlin.reflect.KType
import kotlin.reflect.full.findAnnotation
import kotlin.reflect.full.primaryConstructor
import kotlin.reflect.jvm.kotlinFunction

object OpenApiGenerator {

    data class Options(
        val title: String = "WNR API",
        val version: String = "1.0.0",
        val description: String? = "Dokumentasi dibuat otomatis oleh wnr-core OpenApiGenerator.",
        val serverUrl: String? = null
    )

    /** Endpoint yang ditemukan (juga dipakai untuk Markdown). */
    internal data class Endpoint(
        val service: String,
        val function: String,
        val method: String,
        val path: String,
        val params: List<Param>,
        val responseType: String?
    )

    internal data class Param(
        val name: String,
        val location: String, // path | query | header | body
        val type: String,
        val required: Boolean
    )

    /** Hasilkan spesifikasi OpenAPI 3.0.3 dalam bentuk JSON string. */
    fun generate(services: List<Class<*>>, options: Options = Options()): String {
        val root = JsonObject()
        root.addProperty("openapi", "3.0.3")

        val info = JsonObject()
        info.addProperty("title", options.title)
        info.addProperty("version", options.version)
        options.description?.let { info.addProperty("description", it) }
        root.add("info", info)

        if (options.serverUrl != null) {
            val servers = JsonArray()
            servers.add(JsonObject().apply { addProperty("url", options.serverUrl) })
            root.add("servers", servers)
        }

        val paths = JsonObject()
        val schemas = JsonObject()

        endpointsOf(services).groupBy { it.path }.forEach { (path, endpoints) ->
            val pathItem = JsonObject()
            endpoints.forEach { endpoint ->
                pathItem.add(endpoint.method.lowercase(), operationJson(endpoint, schemas))
            }
            paths.add(path, pathItem)
        }

        root.add("paths", paths)
        root.add("components", JsonObject().apply { add("schemas", schemas) })
        return root.toString()
    }

    /** Hasilkan dokumentasi Markdown ringkas (tabel endpoint + parameter). */
    fun markdown(services: List<Class<*>>, options: Options = Options()): String {
        val endpoints = endpointsOf(services)
        val sb = StringBuilder()
        sb.appendLine("# ${options.title}")
        sb.appendLine()
        options.description?.let { sb.appendLine(it); sb.appendLine() }
        sb.appendLine("Versi: `${options.version}` · dibuat otomatis oleh wnr-core.")
        sb.appendLine()
        sb.appendLine("## Daftar Endpoint (${endpoints.size})")
        sb.appendLine()
        sb.appendLine("| Method | Path | Fungsi | Parameter | Response |")
        sb.appendLine("|---|---|---|---|---|")
        endpoints.forEach { e ->
            val params = e.params.joinToString("<br>") { p ->
                "`${p.name}` (${p.location}${if (p.required) ", wajib" else ""}): ${p.type}"
            }.ifBlank { "—" }
            sb.appendLine("| `${e.method}` | `${e.path}` | `${e.service}.${e.function}()` | $params | ${e.responseType ?: "—"} |")
        }
        return sb.toString()
    }

    /** Tulis spesifikasi ke file (folder otomatis dibuat). */
    fun writeToFile(file: File, services: List<Class<*>>, options: Options = Options()) {
        file.parentFile?.mkdirs()
        file.writeText(generate(services, options))
    }

    // =========================== INTERNAL ===========================

    private fun operationJson(endpoint: Endpoint, schemas: JsonObject): JsonObject {
        val op = JsonObject()
        op.addProperty("operationId", "${endpoint.service}.${endpoint.function}")
        op.addProperty("summary", "${endpoint.method} ${endpoint.path}")
        op.add("tags", JsonArray().apply { add(endpoint.service) })

        val parameters = JsonArray()
        endpoint.params.filter { it.location != "body" }.forEach { p ->
            parameters.add(JsonObject().apply {
                addProperty("name", p.name)
                addProperty("in", p.location)
                addProperty("required", p.location == "path" || p.required)
                add("schema", JsonObject().apply {
                    addProperty("type", schemaTypeName(p.type))
                    if (p.type.endsWith("?")) addProperty("nullable", true)
                })
            })
        }
        if (parameters.size() > 0) op.add("parameters", parameters)

        endpoint.params.firstOrNull { it.location == "body" }?.let { body ->
            op.add("requestBody", JsonObject().apply {
                addProperty("required", body.required)
                add("content", JsonObject().apply {
                    add("application/json", JsonObject().apply {
                        add("schema", JsonObject().apply { addProperty("type", "object") })
                    })
                })
            })
        }

        val responses = JsonObject()
        responses.add("200", JsonObject().apply {
            addProperty("description", "Berhasil")
            add("content", JsonObject().apply {
                add("application/json", JsonObject().apply {
                    add("schema", schemaForTypeName(endpoint.responseType))
                })
            })
        })
        responses.add("400", JsonObject().apply { addProperty("description", "Request tidak valid") })
        responses.add("500", JsonObject().apply { addProperty("description", "Kesalahan server") })
        op.add("responses", responses)
        return op
    }

    /** Schema minimal untuk nama tipe hasil [typeName]; array selalu punya `items`. */
    private fun schemaForTypeName(type: String?): JsonObject {
        val schema = JsonObject()
        schema.addProperty("type", schemaTypeName(type))
        if (type != null && type.startsWith("List<")) {
            val inner = type.removePrefix("List<").removeSuffix(">")
            schema.add("items", schemaForTypeName(inner))
        }
        if (type != null && type.endsWith("?")) schema.addProperty("nullable", true)
        return schema
    }

    private fun schemaTypeName(type: String?): String = when {
        type == null -> "object"
        type.startsWith("List<") -> "array"
        else -> when (type.removeSuffix("?")) {
            "String" -> "string"
            "Int", "Long", "Short", "Byte" -> "integer"
            "Double", "Float" -> "number"
            "Boolean" -> "boolean"
            "Any" -> "object"
            "Unit" -> "object"
            else -> "object"
        }
    }

    internal fun endpointsOf(services: List<Class<*>>): List<Endpoint> {
        val result = mutableListOf<Endpoint>()
        services.forEach { service ->
            service.methods.forEach { method ->
                val function = method.kotlinFunction ?: return@forEach
                val endpoint = endpointOf(service, function) ?: return@forEach
                result += endpoint
            }
        }
        return result
    }

    private fun endpointOf(service: Class<*>, function: KFunction<*>): Endpoint? {
        val http = listOfNotNull(
            function.findAnnotation<GET>()?.let { "GET" to it.path },
            function.findAnnotation<POST>()?.let { "POST" to it.path },
            function.findAnnotation<PUT>()?.let { "PUT" to it.path },
            function.findAnnotation<DELETE>()?.let { "DELETE" to it.path },
            function.findAnnotation<PATCH>()?.let { "PATCH" to it.path }
        ).firstOrNull() ?: return null

        val params = function.parameters
            .filter { it.kind == KParameter.Kind.VALUE }
            .mapNotNull { param ->
                val name = param.name ?: return@mapNotNull null
                when {
                    param.findAnnotation<Path>() != null ->
                        Param(param.findAnnotation<Path>()!!.name.ifBlank { name }, "path", typeName(param.type), true)

                    param.findAnnotation<Query>() != null ->
                        Param(param.findAnnotation<Query>()!!.name.ifBlank { name }, "query", typeName(param.type), false)

                    param.findAnnotation<Header>() != null ->
                        Param(param.findAnnotation<Header>()!!.name.ifBlank { name }, "header", typeName(param.type), false)

                    param.findAnnotation<QueryMap>() != null ->
                        Param(name, "query", "Map<String, String>", false)

                    param.findAnnotation<HeaderMap>() != null ->
                        Param(name, "header", "Map<String, String>", false)

                    param.findAnnotation<Body>() != null ->
                        Param(name, "body", typeName(param.type), true)

                    else -> null
                }
            }

        // Response: T pada WnrResponse<T> atau Flow<WnrResponse<T>>.
        //
        // Audit 2.3.1 (F-17): dulu tipe diambil dari `arguments` milik T (bukan dari
        // WnrResponse<T>) sehingga payload biasa (`WnrResponse<User>`) selalu `null`
        // dan dokumentasi hanya menulis "object"/"—".
        val responseType = payloadTypeOf(function.returnType)?.let { typeName(it) }

        return Endpoint(
            service = service.simpleName,
            function = function.name,
            method = http.first,
            path = http.second.ifBlank { "/" },
            params = params,
            responseType = responseType
        )
    }

    /** T pada `WnrResponse<T>` / `Flow<WnrResponse<T>>`; `null` bila bukan keduanya. */
    internal fun payloadTypeOf(returnType: KType): KType? {
        val clazz = returnType.classifier as? kotlin.reflect.KClass<*> ?: return null
        return when {
            clazz == WnrResponse::class -> returnType.arguments.firstOrNull()?.type
            Flow::class.java.isAssignableFrom(clazz.java) ->
                returnType.arguments.firstOrNull()?.type?.let { payloadTypeOf(it) }
            else -> null
        }
    }

    /**
     * Nama tipe yang enak dibaca (mis. `List<User>`, `Map<String, Int>`).
     *
     * Audit 2.3.1 (F-18): dulu memakai `toString()` + replace string, sehingga
     * `kotlin.collections.Set<kotlin.String>` dan `kotlin.collections.Map<...>` bocor
     * apa adanya ke dokumentasi OpenAPI/Markdown.
     */
    private fun typeName(type: KType): String {
        val clazz = type.classifier as? kotlin.reflect.KClass<*>
            ?: return type.toString()
        val base = clazz.simpleName ?: clazz.toString()
        val args = type.arguments.mapNotNull { it.type }
        val rendered = if (args.isEmpty()) base else "$base<${args.joinToString(", ") { typeName(it) }}>"
        return if (type.isMarkedNullable) "$rendered?" else rendered
    }

    /** Skema objek untuk tipe payload (disediakan untuk kebutuhan lanjutan). */
    @Suppress("unused")
    private fun schemaFor(type: Type?, schemas: JsonObject, depth: Int = 0): JsonObject {
        val empty = JsonObject().apply { addProperty("type", "object") }
        if (type == null || depth > 8) return empty

        if (type is ParameterizedType) {
            val raw = type.rawType as? Class<*> ?: return empty
            val arg = type.actualTypeArguments.firstOrNull()
            return when {
                List::class.java.isAssignableFrom(raw) -> JsonObject().apply {
                    addProperty("type", "array")
                    add("items", schemaFor(arg, schemas, depth + 1))
                }
                Map::class.java.isAssignableFrom(raw) -> JsonObject().apply {
                    addProperty("type", "object")
                    add("additionalProperties", schemaFor(arg, schemas, depth + 1))
                }
                else -> refFor(raw, schemas, depth)
            }
        }

        val clazz = type as? Class<*> ?: return empty
        return when (clazz) {
            String::class.java -> JsonObject().apply { addProperty("type", "string") }
            Int::class.java, Long::class.java, Integer::class.java -> JsonObject().apply { addProperty("type", "integer") }
            Double::class.java, Float::class.java -> JsonObject().apply { addProperty("type", "number") }
            Boolean::class.java -> JsonObject().apply { addProperty("type", "boolean") }
            else -> refFor(clazz, schemas, depth)
        }
    }

    private fun refFor(clazz: Class<*>, schemas: JsonObject, depth: Int): JsonObject {
        val name = clazz.simpleName
        if (schemas.has(name)) {
            return JsonObject().apply { addProperty("\$ref", "#/components/schemas/$name") }
        }

        val schema = JsonObject().apply { addProperty("type", "object") }
        schemas.add(name, schema) // daftarkan lebih dulu untuk memutus rekursi

        val ctor = clazz.kotlin.primaryConstructor ?: return schema
        val properties = JsonObject()
        val required = JsonArray()
        ctor.parameters.forEach { param ->
            val propName = param.name ?: return@forEach
            properties.add(propName, schemaFor(param.type.classifier as? Class<*>, schemas, depth + 1))
            if (!param.type.isMarkedNullable && param.isOptional.not()) required.add(propName)
        }
        schema.add("properties", properties)
        if (required.size() > 0) schema.add("required", required)
        return schema
    }
}
