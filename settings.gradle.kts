plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "FineHomes"

// Plugin testowy uruchamiany na prawdziwym serwerze Paper/Purpur (CI: workflow "Zgodność").
include("smoke-test")
