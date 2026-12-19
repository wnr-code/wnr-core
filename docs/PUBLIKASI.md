# 📦 Instalasi & Publikasi

Dokumen ini menjelaskan **bagaimana orang lain memakai wnr-core** dan **bagaimana
maintainer menerbitkan versi baru**.

- Versi terbit terakhir: **2.3.3** → <https://github.com/wnr-code/wnr-core/releases>
- Koordinat Maven: `com.github.wnr-code:wnr-core:<versi>`
  (sama untuk semua kanal — JitPack, GitHub Packages, `mavenLocal`)

---

## 1. Persyaratan

| Kebutuhan | Nilai |
|---|---|
| Java bytecode target | 17 (bisa diubah: `-Pwnr.jvmTarget=11/17/21/25`) |
| Kotlin | 2.x (dikompilasi dengan 2.5.0) |
| Android | `minSdk 21` + `coreLibraryDesugaring` (lihat [`INTEGRASI-IDE.md`](INTEGRASI-IDE.md)) |
| Backend/JVM | JDK 17–27 saat runtime |

Modul yang tersedia:

| Modul | Isi | Kapan dipakai |
|---|---|---|
| `wnr-annotations` | anotasi `@GET`, `@Path`, … | kontrak API saja (tanpa dependensi) |
| `wnr-core` | HTTP client, `WnrResponse`, JSON toolkit, mock, metrik | hampir selalu |
| `wnr-tools` | generator model, OpenAPI, JSON Schema, CLI | build-time / alat internal |

---

## 2. Tiga kanal instalasi

### A. JitPack (paling mudah, tanpa token)

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        mavenCentral()
        maven("https://jitpack.io")
    }
}

// build.gradle.kts
dependencies {
    implementation("com.github.wnr-code:wnr-core:v2.3.3")   // versi = nama tag
}
```

JitPack mem-build tag yang di-push. Cek status build:
`https://jitpack.io/com/github/wnr-code/wnr-core/v2.3.3/build.log`

> **Penting:** JitPack memakai **nama tag** sebagai versi, jadi tulis `v2.3.3`.
> GitHub Packages memakai versi artefak (`2.3.3`). Nomor artefaknya tetap sama.

### B. GitHub Packages (butuh token `read:packages`)

```kotlin
// build.gradle.kts
repositories {
    maven {
        url = uri("https://maven.pkg.github.com/wnr-code/wnr-core")
        credentials {
            username = System.getenv("GITHUB_ACTOR")   // username GitHub Anda
            password = System.getenv("GITHUB_TOKEN")   // PAT dengan scope read:packages
        }
    }
}

dependencies {
    implementation("com.github.wnr-code:wnr-core:2.3.3")
}
```

Terbit otomatis oleh workflow [`publish.yml`](../.github/workflows/publish.yml) setiap kali
GitHub Release dipublikasikan.

### C. mavenLocal (offline / fork sendiri)

```bash
git clone https://github.com/wnr-code/wnr-core.git
cd wnr-core
./gradlew publishToMavenLocal
```

```kotlin
repositories { mavenLocal() }
dependencies { implementation("com.github.wnr-code:wnr-core:2.3.3") }
```

### D. Jar langsung (tanpa Gradle)

Unduh dari [Releases](https://github.com/wnr-code/wnr-core/releases) —
`wnr-core-<versi>.jar`, `wnr-annotations-<versi>.jar`, `wnr-tools-<versi>.jar`
(plus `-sources.jar`).

### Maven (bukan Gradle)

```xml
<repositories>
  <repository>
    <id>jitpack.io</id>
    <url>https://jitpack.io</url>
  </repository>
</repositories>

<dependency>
  <groupId>com.github.wnr-code</groupId>
  <artifactId>wnr-core</artifactId>
  <version>2.3.3</version>
</dependency>
```

---

## 3. Bukti artefak benar-benar bisa dipakai

Bukan sekadar "sudah di-publish": CI punya job **`Konsumen (artefak terbit, proyek terpisah)`**
([`ci.yml`](../.github/workflows/ci.yml)) yang:

1. menjalankan `./gradlew publishToMavenLocal`,
2. membuat proyek Gradle **baru di luar repo** (`/tmp/konsumen`),
3. mendeklarasikan `implementation("com.github.wnr-code:wnr-core:<versi>")` (dan `wnr-tools`),
4. mengompilasi & menjalankan program yang memakai `WnrClient`, `JsonQuery`, anotasi, dan
   `ModelGeneratorTools` dari **jar**, bukan dari source proyek.

Kalau langkah itu hijau, artinya konsumen lain bisa melakukan hal yang sama. Job ini juga
memeriksa versi `gradle.properties` (`wnrVersion`) **sama** dengan `WnrCoreConfig.VERSION`.

---

## 3b. Status verifikasi nyata (19 Desember 2026, v2.3.3)

| Kanal | Status | Bukti |
|---|---|---|
| GitHub Release (jar) | ✅ terbit | Release `v2.3.3` — 6 aset (`wnr-core`, `wnr-tools`, `wnr-annotations` + masing-masing `-sources.jar`); jar javadoc kosong sudah tidak dibuat |
| GitHub Packages | ✅ terbit **otomatis** | workflow **Publish** run `50487016675`, terpicu `push` tag `v2.3.3` (tanpa menunggu Release). Daftar paket: <https://github.com/wnr-code?tab=packages> |
| JitPack | ✅ terverifikasi | API: `status: ok`, `isTag: true`, `jdk: 17`, `commit: 3acbbbf`, 3 modul; `build.log` → **BUILD SUCCESSFUL**, artefak `.jar` / `.module` / `.pom` + `-sources.jar` untuk ketiga modul |
| mavenLocal | ✅ terverifikasi | CI run `50486449846` job `Konsumen` |
| Pemakaian oleh proyek lain | ✅ terverifikasi | job CI `Konsumen`: proyek Gradle terpisah di `/tmp` memakai jar, dan `WnrCoreConfig.VERSION` harus **sama** dengan versi artefak |

Cara memeriksa sendiri (tanpa akun):

```bash
# status build JitPack (JSON): harus "status": "ok"
curl -s https://jitpack.io/api/builds/com.github.wnr-code/wnr-core/v2.3.3
# log build lengkap: cari "BUILD SUCCESSFUL" + daftar artefak
curl -s https://jitpack.io/com/github/wnr-code/wnr-core/v2.3.3/build.log | tail -40
# POM yang benar-benar disajikan JitPack
curl -s https://jitpack.io/com/github/wnr-code/wnr-core/v2.3.3/wnr-core-v2.3.3.pom
```

## 4. Troubleshooting

| Gejala | Penyebab | Solusi |
|---|---|---|
| `Could not find com.github.wnr-code:wnr-core:v2.3.3` | JitPack belum selesai build tag | buka jitpack.io, klik *Get it*, cek `build.log`; sementara pakai kanal B/C |
| `401 Unauthorized` dari `maven.pkg.github.com` | token tidak punya `read:packages` | buat PAT klasik dengan scope `read:packages` |
| `Unsupported class file major version 65` | JDK pemakai < 21 tapi artefak 21 | pakai bytecode 17 (default) atau samakan `wnr.jvmTarget` |
| `NoSuchMethodError: okhttp3.HttpUrl.encodedPath()` | OkHttp 4 dipaksa oleh dependency lain | wnr-core ≥ 2.3.2 memakai `val encodedPath` (JVM signature sama); naikkan OkHttp ke 5.x |
| Android: `Desugaring` error | desugaring belum aktif | lihat [`INTEGRASI-IDE.md`](INTEGRASI-IDE.md) |

---

## 5. Proses rilis (maintainer)

```bash
# 1. Naikkan versi di EMPAT tempat (CI memeriksa 2 yang pertama)
#    gradle.properties                       → wnrVersion=2.4.0
#    wnr-core/.../WnrCoreConfig.kt           → const val VERSION = "2.4.0"
#    wnr-tools/.../WnrLogReader.kt           → VERSION = "v2.4.0"
#    README.md / docs/*                      → judul & contoh snippet

# 2. Catat di CHANGELOG.md (bagian baru di atas)

# 3. Commit & push, pastikan CI hijau
git commit -am "chore(2.4.0): siap rilis"
git push origin main
./gradlew build            # atau tunggu CI: 4 JDK + konsumen + live API

# 4. Buat tag (memicu release.yml: build ulang dari tag + GitHub Release berisi jar)
git tag -a v2.4.0 -m "v2.4.0 — <ringkasan>"
git push origin v2.4.0

# 5. publish.yml otomatis menerbitkan ke GitHub Packages — dipicu oleh push tag
#    di langkah 4 (satu jalur saja; pemicu `release: published` sengaja tidak
#    dipakai karena Github tidak menjalankannya untuk Release dari GITHUB_TOKEN,
#    dan `workflow_run` ganda membuat upload kedua ditolak 409 Conflict).
#    Bisa juga dijalankan manual (mis. menerbitkan ulang setelah perbaikan):
gh workflow run publish.yml --ref main
```

Checklist tambahan sebelum tag:

- [ ] `./gradlew build` hijau (CI: JDK 17/21/25/27)
- [ ] tidak ada `wnr.app` / URL lama (`grep -rn "wnr.app" .`)
- [ ] `CHANGELOG.md` punya bagian versi baru
- [ ] `docs/VERSI-FITUR.md` punya entri versi baru
- [ ] versi di `gradle.properties` = `WnrCoreConfig.VERSION` (dicek CI)

---

## 6. Yang belum tersedia (jujur)

| Kanal | Status |
|---|---|
| JitPack | ✅ aktif (build dari tag) |
| GitHub Packages | ✅ otomatis saat Release terbit |
| GitHub Release (jar + sources) | ✅ otomatis dari tag |
| **Maven Central** | ❌ belum — butuh signing GPG + verifikasi namespace Sonatype |
| Gradle Plugin Portal | ❌ tidak relevan (belum ada plugin Gradle) |
