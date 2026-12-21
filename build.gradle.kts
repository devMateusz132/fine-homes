plugins {
    java
}

val paperApiVersion: String = providers.gradleProperty("paperApiVersion").get()

allprojects {
    repositories {
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/")
        maven("https://repo.extendedclip.com/releases/") {
            content { includeGroup("me.clip") }
        }
    }
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:$paperApiVersion")
    // Opcjonalna integracja (softdepend), bez zależności przechodnich - API serwera daje Paper.
    compileOnly("me.clip:placeholderapi:2.12.3") {
        isTransitive = false
    }

    testImplementation("io.papermc.paper:paper-api:$paperApiVersion")
    // Ta sama wersja sterownika, którą Paper 26.x dołącza do serwera.
    testImplementation("org.xerial:sqlite-jdbc:3.49.1.0")
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

// -PstrictWarnings=false wyłącza traktowanie ostrzeżeń jak błędów (CI używa tego przy kompilacji
// na nowszym API, gdzie Paper może oznaczyć jako przestarzałe metody, których 26.1 jeszcze wymaga).
val strictWarnings = providers.gradleProperty("strictWarnings").getOrElse("true").toBoolean()

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(25)
    options.compilerArgs.add("-Xlint:all,-processing,-serial,-this-escape")
    if (strictWarnings) {
        options.compilerArgs.add("-Werror")
    }
}

tasks.processResources {
    val props = mapOf("version" to project.version)
    inputs.properties(props)
    filteringCharset = "UTF-8"
    filesMatching("plugin.yml") { expand(props) }
}

tasks.jar {
    archiveFileName.set("FineHomes.jar")
    manifest {
        attributes(
            "Implementation-Title" to "Fine Homes",
            "Implementation-Version" to project.version,
        )
    }
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("failed", "skipped")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
