# 🧠 WNR Core Library

> HTTP client, JSON toolkit, dan generator model untuk Kotlin/Android — ringan, tanpa Android SDK.

[![Kotlin](https://img.shields.io/badge/kotlin-1.9.24-orange?style=flat-square)](https://kotlinlang.org)
[![Platform](https://img.shields.io/badge/platform-JVM%2011%2B%20%7C%20Android%20API%2021%2B-blue?style=flat-square)](#)
[![License](https://img.shields.io/badge/license-MIT-blue.svg?style=flat-square)](LICENSE)
[![Tests](https://img.shields.io/badge/tests-35%20unit%20%2B%208%20integrasi-brightgreen?style=flat-square)](#-build--test)

WNR Core adalah library backend Kotlin yang menyatukan kebutuhan sehari-hari aplikasi modern:
HTTP client berbasis OkHttp, interface API bergaya Retrofit dengan anotasi, parsing JSON
(Gson **atau** kotlinx.serialization), generator `data class` dari JSON, validasi JSON,
serta retry / circuit breaker / anti-duplicate request siap pakai.

> **Status build:** proyek ini sebelumnya **tidak bisa di-build sama sekali** (build file hilang,
> 118 error kompilasi). Lihat [`AUDIT_REPORT.md`](AUDIT_REPORT.md) untuk hasil audit & perbaikan.

---

## 🚀 Fitur yang benar-benar berfungsi

| Fitur | Kelas / API | Catatan |
|---|---|---|
| HTTP client (GET/POST/PUT/PATCH/DELETE) | `WnrClient` | timeout, logging, retry, circuit breaker |
| Interface API beranotasi (Retrofit-style) | `WnrClientBuilder`, `WnrInvocationHandler` | `suspend`, blocking, dan `Flow` |
| Anotasi HTTP | `@GET @POST @PUT @DELETE @PATCH @Query @Path @Header @Headers @Body @Field @FormUrlEncoded @RetryPolicy` | lihat batasan di bawah |
| Wrapper hasil | `WnrResponse<T>` | `Success` / `Error` / `Loading`, `map`, `fold`, `parse` |
| Upload & download dengan progress | `WnrClient.uploadFile`, `WnrClient.download`, `DownloadHelper` | listener progress + cancel |
| Parser JSON (Gson) | `JsonParser` | model, `List<T>`, `Map`, round-trip |
| Parser JSON (kotlinx.serialization) | `KotlinxJsonParser` | butuh plugin serialization di modul pemakai |
| Validasi JSON ↔ model | `JsonValidator` | cek field wajib, nullable, dan tipe primitif |
| JSON Schema / OpenAPI | `JsonSchemaExporter` | output `openapi: 3.0.3` |
| Generator `data class` dari JSON | `AutoModelGenerator`, `ModelGeneratorTools`, `RecursiveModelGenerator` | nested, list, keyword escape, `@SerializedName` |
| Retry dengan backoff + jitter | `RetryManager` | 4xx tidak di-retry (kecuali 408/429) |
| Circuit breaker | `CircuitBreaker` | thread-safe, cooldown otomatis |
| Anti double-submit | `AntiDuplicateInterceptor` | berbasis jendela waktu |
| Auth token | `TokenAuthInterceptor` | `Authorization: Bearer ...` |
| CLI | `WnrModelGenCli`, `WnrLogReader`, `AutoModelGenerator.main` | tanpa dependensi tambahan |

---

## 🧱 Struktur Modul

```
wnr-core/
├── wnr-core/                 # library (JVM 11, kompatibel Android API 21+)
│   └── src/main/kotlin/com/wnr/
│       ├── annotations/      # semua anotasi
│       ├── builder/          # WnrClientBuilder, WnrInvocationHandler, WnrServiceGenerator
│       ├── core/             # client, request, response, JSON, retry, breaker, interceptor
│       └── tools/            # generator model, CLI, JSON schema, scanner AI
│   └── src/test/kotlin/      # unit + integrasi (MockWebServer)
└── sample-app/               # contoh aplikasi JVM yang bisa langsung dijalankan
```

---

## 🔧 Instalasi

### Gradle (JitPack)

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        maven("https://jitpack.io")
        mavenCentral()
    }
}

// build.gradle.kts
dependencies {
    implementation("com.github.wnr-code:wnr-core:1.1.0")
}
```

### Sebagai project module

```kotlin
// settings.gradle.kts
include(":wnr-core")
// lalu
dependencies { implementation(project(":wnr-core")) }
```

### Kebutuhan minimum
- JDK 17 untuk build (bytecode target Java 11)
- Android `minSdk 21` (persyaratan OkHttp 4)
- Tidak butuh Android SDK untuk modul `wnr-core` (tidak ada `android.*` sama sekali)

---

## ✨ Contoh Pemakaian

### 1. Interface API beranotasi (suspend)

```kotlin
interface UserService {
    @GET("/users")
    suspend fun getUsers(@Query("page") page: Int): WnrResponse<List<User>>

    @POST("/login")
    suspend fun login(@Body body: LoginRequest): WnrResponse<Token>

    @GET("/users/{id}")
    suspend fun getUser(@Path("id") id: Int): WnrResponse<User>
}

val api = WnrClientBuilder.build<UserService>("https://api.example.com")
val result = api.getUsers(1)          // WnrResponse<List<User>> — sudah diparse otomatis
```

### 2. Client langsung

```kotlin
val client = WnrClient.Builder()
    .baseUrl("https://api.example.com")
    .enableLogging(true)
    .build()

val raw: WnrResponse<String> = client.get("/health")
val user = raw.parse<User>()          // WnrResponse<User>

client.post("/users", """{"name":"Ani"}""")
```

### 3. JSON ➜ data class

```kotlin
val kode: String = AutoModelGenerator.generateModel(json, "UserPayload", "com.example.model")
println(kode)
// data class UserPayload(
//     val id: Int,
//     @SerializedName("user_name") val userName: String,
//     val address: Address,
//     ...
// )
```

### 4. Validasi

```kotlin
if (!JsonValidator.isValidModel<User>(json)) {
    JsonValidator.validateWithReport<User>(json).forEach(::println)
    // ❌ root.id: field wajib tidak ada di JSON
    // ❌ root.email: null padahal tidak nullable
}
```

### 5. Konfigurasi global

```kotlin
WnrCoreConfig.apply {
    enableLogging = false            // default aman untuk produksi
    maxRetryCount = 3
    retryOnlyTransientErrors = true  // 4xx tidak di-retry
    circuitBreakerThreshold = 5
    connectTimeoutSeconds = 20
    uploadTimeoutSeconds = 60
    duplicateWindowMs = 1_500        // jendela anti double-submit
}
```

---

## 🧪 Build & Test

```bash
# sekali saja, untuk membuat Gradle wrapper (tidak di-commit ke repo)
gradle wrapper --gradle-version 8.7

./gradlew :wnr-core:test      # unit + integrasi (MockWebServer)
./gradlew :sample-app:run     # demo: generator model, validator, WnrResponse
./gradlew build               # build + test semua modul
```

Demo HTTP sungguhan:

```bash
./gradlew :sample-app:run --args="https://httpbin.org"
```

CLI:

```bash
./gradlew :wnr-core:installDist   # atau jalankan lewat IDE
java -cp ... com.wnr.tools.WnrModelGenCli -i input.json -o output-model -r UserModel
java -cp ... com.wnr.tools.WnrLogReader ~/wnr_debug_log.txt error
```

---

## ⚠️ Batasan yang perlu diketahui

Sengaja ditulis apa adanya (sebelumnya beberapa klaim di README tidak sesuai kode):

- **Bukan KMP.** Library ini JVM/Android. `java.io`, `javax.crypto`, dan OkHttp adalah JVM-only.
- **`@Multipart` / `@Part` belum diimplementasikan** — memanggilnya melempar pesan yang jelas.
  Untuk upload file gunakan `WnrClient.uploadFile()`.
- **`@Mockable` / `WnrCoreConfig.enableMocking` belum berfungsi** (flag ada, engine mock belum ada).
- **`kotlinx.serialization`**: modul pemakai perlu plugin `kotlin("plugin.serialization")`
  agar `KotlinxJsonParser` bisa mem-parse class `@Serializable` milik Anda.
- **Tidak ada Gradle wrapper** di repo (jar wrapper tidak bisa dibuat tanpa jaringan); jalankan
  `gradle wrapper` sekali, atau buka project ini di Android Studio/IntelliJ.
- **Android logging**: `Logger` menulis ke stdout. Untuk Logcat, arahkan sink:
  `Logger.setSink { level, msg -> Log.println(if (level == "E") Log.ERROR else Log.DEBUG, "WNR", msg) }`

---

## 📄 Lisensi

MIT — lihat [LICENSE](LICENSE).
