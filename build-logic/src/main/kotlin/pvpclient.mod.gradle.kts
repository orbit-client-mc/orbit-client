// Convention plugin shared by every PvPClient module: Ornithe gen2 + Feather on 1.8.9, Java 21.
plugins {
    `java-library`
    id("net.fabricmc.fabric-loom-remap")
    id("ploceus")
}

val catalog = the<VersionCatalogsExtension>().named("libs")
fun version(alias: String): String = catalog.findVersion(alias).get().requiredVersion
fun library(alias: String) = catalog.findLibrary(alias).get()

val javaVersion = 21

group = "me.hazch.pvpclient"
version = "${providers.gradleProperty("mod_version").get()}+mc${version("minecraft")}"

repositories {
    maven("https://maven.axolotlclient.com/releases") {
        name = "AxolotlClient"
        content { includeGroupByRegex("io\\.github\\.moehreag.*") }
    }
    mavenCentral()
    // LWJGL 3 and its natives only exist on Maven Central, not on Mojang's library server.
    exclusiveContent {
        forRepository { mavenCentral() }
        filter { includeGroup("org.lwjgl") }
    }
}

ploceus {
    setIntermediaryGeneration(2)
}

dependencies {
    "minecraft"("com.mojang:minecraft:${version("minecraft")}")
    "mappings"(ploceus.featherMappings(version("feather")))
    "modImplementation"("net.fabricmc:fabric-loader:${version("fabric-loader")}")
    ploceus.dependOsl(version("osl"))

    // Guards and other pure logic are unit tested without booting the game.
    "testImplementation"(platform(library("junit-bom")))
    "testImplementation"(library("junit-jupiter"))
    "testImplementation"(library("assertj"))
    "testRuntimeOnly"(library("junit-launcher"))
}

// Only the root project launches the game (it has every module + LWJGL 3 on its classpath).
// Without this, `gradlew runClient` would also start each module alone and crash.
if (project != rootProject) {
    loom.runs.clear()
}

// LWJGL 2 ships with vanilla 1.8.9; it must never sit on the classpath next to LWJGL 3.
configurations.configureEach {
    exclude(group = "org.lwjgl.lwjgl")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(javaVersion))
    withSourcesJar()
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(javaVersion)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

tasks.named<ProcessResources>("processResources") {
    val modVersion = project.version.toString()
    inputs.property("version", modVersion)
    filesMatching("fabric.mod.json") {
        expand(mapOf("version" to modVersion))
    }
}
