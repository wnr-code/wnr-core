rootProject.name = "WnrOke"

include(":app")
include(":wnr-core")

// Map folder-nya secara eksplisit (kalau perlu)
project(":wnr-core").projectDir = file("wnr-core")
