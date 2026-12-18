// Modular project: library `:wnr-core` + contoh pemakaian `:sample-app`.
// Catatan audit: dulu `include(":app")` menunjuk folder yang tidak ada
// (foldernya bernama `sample-app`), sehingga Gradle gagal di fase konfigurasi.

rootProject.name = "wnr-core"

include(":wnr-core")
include(":sample-app")
