# ☕ Kompatibilitas JDK — wnr-core 2.2.0 / 2.3.0

Dokumen ini menjawab satu pertanyaan: **versi JDK datang dari mana, dan JDK mana yang
didukung?** Semua angka di sini diambil dari sumber resmi (tabel kompatibilitas Gradle &
source code Kotlin Gradle Plugin), bukan tebakan.

---

## 1. Ringkasan: siapa yang menentukan versi JDK?

Ada **tiga** hal berbeda yang sering tertukar:

| Hal | Menentukan apa | Diatur di |
|---|---|---|
| **JDK yang menjalankan Gradle** | apakah `./gradlew` bisa hidup sama sekali | environment / *Gradle JVM* di IDE |
| **JDK toolchain** | JDK yang dipakai mengompilasi | `gradle.properties` → `wnr.toolchainJvm` (opsional) |
| **Versi bytecode target** | class file yang dihasilkan (`61` = Java 17) | `gradle.properties` → `wnr.jvmTarget` |

Sebelum 2.2.0 ketiganya tercampur: `toolchain` dipaku 17 di **empat** file build, sementara
`jvmTarget` bisa diubah lewat `-PwnrTargetJvm` — sehingga bisa lahir kombinasi mustahil
(toolchain 17 + target 21). Sekarang hanya **satu** nilai yang Anda ubah: `wnr.jvmTarget`.

```properties
# gradle.properties
wnr.jvmTarget=17
# wnr.toolchainJvm=17   # opsional, harus sama dengan wnr.jvmTarget
```

---

## 2. Matriks dukungan (fakta resmi)

### 2.1 Menjalankan Gradle

Sumber: `gradle/gradle` → `platforms/documentation/…/releases/compatibility.adoc`
(kutipan: *"A JVM version between 17 and 27 is required to execute Gradle. JVM 28 and later
versions are not yet supported."*)

| JDK | Gradle minimum untuk **menjalankan** Gradle | didukung di proyek ini |
|---|---|---|
| 17 | 7.3 | ✅ |
| 21 | 8.5 | ✅ |
| 23 | 8.10 | ✅ |
| 24 | 8.14 | ✅ |
| 25 | 9.1.0 | ✅ |
| 26 | 9.4.0 | ✅ |
| **27** | **9.8.0** | ✅ (wrapper 9.9.4) |
| 28+ | belum didukung Gradle | ❌ |

> **Karena itu wrapper dinaikkan 8.11.1 → 9.9.4.** Wrapper 8.11.1 hanya bisa berjalan sampai
> JDK 23; di JDK 24+ Gradle menolak start sebelum satu baris pun kode Anda dikompilasi.

### 2.2 Kotlin

| Fakta | Nilai | Sumber |
|---|---|---|
| Kotlin yang dipakai | **2.5.0** | `gradle/libs.versions.toml` |
| Gradle minimum untuk KGP 2.5.0 | **8.14** | `GradleCompatibilityCheck.kt` di tag `v2.5.0` (`minSupportedGradleVersionString = "8.14"`) |
| Gradle yang diuji bersama Kotlin | 2.0.0 – 2.5.0 | `compatibility.adoc` |
| `JvmTarget` yang dikenal Kotlin 2.5.0 | 1.6 … **28** | `core/language.targets.jvm/.../JvmTarget.kt` |

Artinya: Gradle 9.9.4 + Kotlin 2.5.0 adalah pasangan yang **saling** didukung, dan Kotlin 2.5.0
sudah mengenal target bytecode 27 (kalau suatu saat `wnr.jvmTarget=27` diinginkan).

### 2.3 Bytecode & Android

| `wnr.jvmTarget` | Class major | Cocok untuk |
|---|---|---|
| 11 | 55 | Android lama (AGP 7.x) |
| **17** (default) | 61 | Android modern + desugaring, JVM 17+ |
| 21 | 65 | backend JVM 21 LTS |
| 25 | 69 | backend JVM 25 |

Walaupun Anda menjalankan Gradle di JDK 27, hasil library tetap **bytecode 17** — konsumen
tidak perlu JDK 27.

---

## 3. Kenapa "toolchain" tidak dipaku lagi

Sebelumnya setiap modul menulis `java { toolchain { languageVersion = 17 } }`.
Konsekuensinya di mesin yang hanya punya JDK 27:

```
No matching toolchains found for requested specification: {languageVersion=17}
```

(atau Gradle mencoba mengunduh JDK 17 dan gagal bila tidak ada akses jaringan).

Sekarang build **memakai JDK yang menjalankan Gradle** dan membatasi hasilnya lewat:

```kotlin
kotlin { compilerOptions { jvmTarget.set(JvmTarget.fromTarget("17")) } }
java { sourceCompatibility = JavaVersion.toVersion(17); targetCompatibility = … }
tasks.withType<JavaCompile> { options.release.set(17) }   // API JDK baru tidak ikut terpakai
```

`options.release` penting: ia memastikan kode tidak memakai API JDK 27 yang tidak ada di JDK 17.

Bila Anda **ingin** memaku toolchain (mis. CI dengan JDK tertentu):

```bash
./gradlew build -Pwnr.toolchainJvm=17    # JDK 17 harus terpasang
```

Nilai yang tidak sama dengan `wnr.jvmTarget` akan ditolak dengan pesan jelas, bukan error
"inconsistent JVM-target" yang membingungkan.

---

## 4. Cara memeriksa di mesin Anda

```bash
java -version                    # JDK yang menjalankan Gradle
./gradlew --version              # versi Gradle + JVM yang dipakai (baris "JVM:")
./gradlew :wnr-core:compileKotlin --info | grep -i jvmTarget
```

Bytecode hasil build:

```bash
javap -verbose build/classes/kotlin/main/com/wnr/core/WnrResponse.class | grep major
# major version: 61  → Java 17
```

Android Studio / IntelliJ: **Settings → Build, Execution, Deployment → Build Tools → Gradle
→ Gradle JDK**. Pilih JDK 17–27. Bila proyek tidak jalan, cek nilai ini lebih dulu sebelum
mengubah `build.gradle.kts`.

---

## 5. Apa yang diverifikasi di ronde ini (dan apa yang tidak)

Environment audit: **tanpa** akses `services.gradle.org` dan Maven Central, dan **tanpa JDK 27**
(PyPI hanya menyediakan sampai JDK 25.0.5.1). Jadi:

| Pemeriksaan | Status |
|---|---|
| Tabel JDK→Gradle | ✅ dibaca dari `compatibility.adoc` resmi |
| Kotlin 2.5.0 minimum Gradle | ✅ dibaca dari source KGP `v2.5.0` |
| `JvmTarget` 2.5.0 mendukung 17/21/25/27 | ✅ dibaca dari `JvmTarget.kt` + diuji `kotlinc` (class 61/65/69/71) |
| Wrapper jar 9.9.4 | ✅ diunduh dari tag `gradle/gradle v9.9.4`, manifest & `Main-Class` diverifikasi |
| Kompilasi seluruh source + test dengan **Kotlin 2.5.0** di **JDK 25** | ✅ 0 error (annotations 76, core **119**, tools 24, sample 7, test **16 kelas / 143 test** — status rilis 2.3.1) |
| Menjalankan `./gradlew build` | ✅ **dijalankan di GitHub Actions** — JDK 17/21/25/27 hijau, dependensi asli (lihat [`CI.md`](CI.md)) |
| Menjalankan unit test | ✅ **151 test lulus / 0 gagal** di CI (JUnit 4 + jar asli, termasuk MockWebServer). Di sandbox: 143 lulus dengan stub |
| Kompilasi **dan test** di **JDK 27** | ✅ di GitHub Actions (job JDK 27 hijau); sandbox hanya sampai JDK 25 |

Kesimpulan jujur: seluruh klaim di dokumen ini kini **dibuktikan oleh CI nyata**
(`./gradlew build` pada JDK 17/21/25/27). Yang masih perlu mesin Anda: uji di Android
device dan integrasi ke API sungguhan (lihat [`CI.md`](CI.md) §6).

---

## 6. Troubleshooting

| Gejala | Penyebab | Solusi |
|---|---|---|
| `Unsupported class file major version 69` | Gradle tua di JDK baru | pakai wrapper 9.9.4 (`./gradlew wrapper --gradle-version 9.9.4`) |
| `No matching toolchains found` | `wnr.toolchainJvm` diisi tapi JDK-nya tidak ada | hapus properti itu (pakai JDK aktif) atau pasang JDK tersebut |
| `Inconsistent JVM-target compatibility` | `wnr.jvmTarget` ≠ target Java | sudah ditangani otomatis; pastikan tidak menimpa `sourceCompatibility` di modul Anda |
| `Unsupported Java. Your build is currently configured to use Java 27 and Gradle 8.x` | Gradle terlalu tua | naikkan wrapper |
| IDE memakai JDK 27 tapi build gagal | Gradle JVM di IDE menunjuk distribusi lama | set Gradle JDK ke 17–27 & sync ulang |
