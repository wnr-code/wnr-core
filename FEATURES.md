
# 📦 Fitur Library `wnroke-core`

🔧 Versi: `1.0.0` · Diperbarui: 09 April 2025  
🧠 Engine: `wnr-intelli-AEP` · Dibangun oleh: `AEP` · Situs: [https://wnr.app](https://wnr.app)

---

## ✨ Fitur Utama

Berikut adalah daftar fitur lengkap yang tersedia di dalam library `wnroke-core`:

- ✅ **WnrRequest** - Builder HTTP universal: mendukung GET, POST, PUT, PATCH, DELETE dengan fluent API.
- ✅ **WnrClient** - HTTP client wrapper ringan berbasis OkHttp dengan logging, debug mode, dan support Interceptor.
- ✅ **WnrCallAdapter** - Adaptasi otomatis response ke `WnrResponse<T>` dan mendukung `suspend`, `Flow`, atau normal.
- ✅ **WnrResponse / Ext / FunctionalExt** - Response wrapper elegan seperti `Success`, `Error`, `Loading`, dengan fitur `map`, `fold`, dll.
- ✅ **WnrServiceGenerator** - Auto-invoke interface API dengan anotasi seperti @GET/@POST + refleksi otomatis.
- ✅ **WnrClientBuilder** - Build service retrofit-style dengan `baseUrl` dan `Interceptor` otomatis.
- ✅ **WnrInvocationHandler** - Engine core dynamic proxy berbasis anotasi (GET, POST, Query, Header, Body, RetryPolicy).
- ✅ **AutoModelGenerator** - JSON → DataClass otomatis (support nested, @SerializedName, KotlinxSerializable).
- ✅ **RecursiveModelGenerator** - Alternatif model generator rekursif dari data JSON dinamis.
- ✅ **KotlinxJsonParser** - Parser JSON aman berbasis kotlinx.serialization, support toModel, toMap, toList.
- ✅ **JsonParser** - Gson-based parser universal untuk Android/backend, mendukung mapping dari/to Map & List.
- ✅ **JsonValidator** - Validasi JSON terhadap model Kotlin. Support `isValid`, `validateWithReport`.
- ✅ **JsonSchemaExporter** - Export schema data class ke JSON Schema format (open standard).
- ✅ **Logger** - Smart logger dengan support verbose, warning, error (auto aktif saat debugMode).
- ✅ **WnrCoreConfig** - Global config switch seperti debugMode, retryCount, baseURL default, timeout.
- ✅ **ValidationLogger** - Pencatat hasil validasi JSON ke file log untuk kebutuhan CI/debug/reporting.
- ✅ **CircuitBreaker** - Pemutus alur request jika gagal berulang, otomatis reset setelah cooldown.
- ✅ **RetryManager** - Retry otomatis dengan exponential backoff + log + threshold.
- ✅ **AntiDuplicateInterceptor** - Cegah request duplikat berdasarkan fingerprint hash.
- ✅ **RequestHistoryTracker** - Tracking request fingerprint secara in-memory.
- ✅ **RequestFingerprint** - Hash generator unik untuk HTTP request, support HMAC/SHA256.
- ✅ **FingerprintDatabase** - Penyimpanan fingerprint persistent berbasis file.
- ✅ **TokenAuthInterceptor** - Interceptor untuk injeksi token header secara otomatis.
- ✅ **UploadProgressInterceptor** - Track upload progress file besar (listener onProgress, onError, onComplete).
- ✅ **DownloadHelper + Listener** - Download file dengan listener event, support progress dan error.
- ✅ **WnrBanner** - ASCII powered-by banner ⚡ untuk semua tool bawaan WNR.
- ✅ **AiEnhancedProcessor** - Scanner anotasi @AiEnhanced untuk deteksi AI usage pada class/fungsi.
- ✅ **AutoMarkdownDocGenerator** - Generator dokumentasi otomatis dari anotasi dan struktur API.
- ✅ **ModelGeneratorTools** - Helper CLI-friendly untuk generate model dari berbagai format.
- ✅ **WnrLogReader (CLI)** - Reader log terminal untuk file log debug WNR Core.
- ✅ **WnrModelGenCli** - CLI parser JSON ke Kotlin data class dengan nested detection dan serializer.
- ✅ **WnrAnnotations** - Kumpulan anotasi untuk GET, POST, PUT, DELETE, PATCH, Header, Body, Query, RetryPolicy.
- ✅ **Unit Test (JsonMapperTest)** - Uji parsing round-trip JSON ke Model, validasi, map ↔ model, dll.

---

🚀 Siap digunakan untuk:
- Proyek Android (ViewModel, Retrofit, Compose)
- CLI Tools, JSON Validator, Model Generator
- CI/CD Pipeline dengan Validasi dan Logging otomatis
- HTTP Client Backend JVM/Server
