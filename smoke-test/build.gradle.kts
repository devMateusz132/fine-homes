// Plugin testowy uruchamiany razem z FineHomes.jar na prawdziwym serwerze Paper/Purpur.
// Sprawdza działanie pluginu na danej wersji serwera i zapisuje wynik do pliku.
// Nie jest częścią wydania.
plugins {
    java
}

val paperApiVersion: String = providers.gradleProperty("paperApiVersion").get()

dependencies {
    compileOnly("io.papermc.paper:paper-api:$paperApiVersion")
    compileOnly(project(":"))
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(25)
}

tasks.processResources {
    val props = mapOf("version" to project.version)
    inputs.properties(props)
    filteringCharset = "UTF-8"
    filesMatching("plugin.yml") { expand(props) }
}

tasks.jar {
    archiveFileName.set("FineHomesSmokeTest.jar")
}
