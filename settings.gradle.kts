plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "FineHomes"

// Lokalny plugin testowy do sprawdzania FineHomes na prawdziwym serwerze (nie jest częścią repozytorium).
if (file("smoke-test").isDirectory) {
    include("smoke-test")
}
