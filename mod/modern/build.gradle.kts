import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

plugins {
    // Minecraft 26.x llega sin ofuscar: este plugin no remapea y el jar que se distribuye es el de `jar`.
    id("net.fabricmc.fabric-loom") version "1.19.6"
}

val minecraftVersion = providers.gradleProperty("minecraft_version").get()
val loaderVersion = providers.gradleProperty("loader_version").get()
val fabricApiVersion = providers.gradleProperty("fabric_api_version").get()
val javaVersion = 25

version = "${providers.gradleProperty("mod_version").get()}+mc$minecraftVersion"
group = "me.hazch.pvpclient"
base.archivesName = "pvpclient"

dependencies {
    minecraft("com.mojang:minecraft:$minecraftVersion")
    implementation("net.fabricmc:fabric-loader:$loaderVersion")
    // Solo para el comando /orbit. La misma versión que fija el paquete base del launcher.
    implementation("net.fabricmc.fabric-api:fabric-api:$fabricApiVersion")
    // Config, idiomas, perfiles y el modelo de módulos, compartidos con 1.8.9 (common/core). Va dentro del jar.
    implementation("me.hazch.pvpclient.common:core")
    include("me.hazch.pvpclient.common:core")
    implementation("me.hazch.pvpclient.common:gui")
    include("me.hazch.pvpclient.common:gui")
    implementation("me.hazch.pvpclient.common:diagnostics")
    include("me.hazch.pvpclient.common:diagnostics")
    implementation("me.hazch.pvpclient.common:hud")
    include("me.hazch.pvpclient.common:hud")
    implementation("me.hazch.pvpclient.common:scoreboard")
    include("me.hazch.pvpclient.common:scoreboard")
    implementation("me.hazch.pvpclient.common:tab")
    include("me.hazch.pvpclient.common:tab")
    implementation("me.hazch.pvpclient.common:chat")
    include("me.hazch.pvpclient.common:chat")
    implementation("me.hazch.pvpclient.common:visual")
    include("me.hazch.pvpclient.common:visual")
    implementation("me.hazch.pvpclient.common:pvp")
    include("me.hazch.pvpclient.common:pvp")
    implementation("me.hazch.pvpclient.common:waypoints")
    include("me.hazch.pvpclient.common:waypoints")
    implementation("me.hazch.pvpclient.common:apollo")
    include("me.hazch.pvpclient.common:apollo")
    implementation("me.hazch.pvpclient.common:cosmetics")
    include("me.hazch.pvpclient.common:cosmetics")
    implementation("me.hazch.pvpclient.common:network")
    include("me.hazch.pvpclient.common:network")
    implementation("me.hazch.pvpclient.common:window")
    include("me.hazch.pvpclient.common:window")
    implementation("me.hazch.pvpclient.common:brand")
    include("me.hazch.pvpclient.common:brand")
    implementation("me.hazch.pvpclient.common:font")
    include("me.hazch.pvpclient.common:font")
    implementation("me.hazch.pvpclient.common:auth")
    include("me.hazch.pvpclient.common:auth")

    testImplementation(platform("org.junit:junit-bom:5.12.2"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.assertj:assertj-core:3.27.3")
    // Las pruebas cargan las clases del juego con los mixins aplicados.
    testImplementation("net.fabricmc:fabric-loader-junit:$loaderVersion")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(javaVersion)
}

loom {
    // Deja el DEBUG de authlib (la petición de join, con el access token) fuera de run/logs/debug.log.
    log4jConfigs.from(file("../tools/dev-log4j.xml"))
    runs {
        named("client") {
            // Tope de memoria para este equipo y una marca para reconocer (y cerrar) solo este cliente de desarrollo.
            vmArgs("-Xmx2G", "-Dpvpclient.devrun=modern")
        }
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release = javaVersion
    options.encoding = "UTF-8"
}

tasks.processResources {
    val properties = mapOf(
        "version" to project.version.toString(),
        "minecraft_version" to minecraftVersion,
        "loader_version" to loaderVersion,
    )
    inputs.properties(properties)
    filesMatching("fabric.mod.json") { expand(properties) }
    // El launcher no pasa -Dpvpclient.msaClientId: el client ID (público) de la app de Azure va dentro del jar.
    val msaClientId = providers.gradleProperty("msa_client_id").getOrElse("")
    inputs.property("msaClientId", msaClientId)
    filesMatching("pvpclient-auth.properties") { expand(mapOf("msaClientId" to msaClientId)) }
    // Los textos viven en lang/26.3 del repositorio, donde se editan en GitHub; los clientes publicados también
    // los descargan de ahí (ver PublishedLang). El jar lleva la copia de esta build.
    from(file("../../lang/26.3")) {
        include("*.json", "ui/*.json")
        into("pvpclient-lang")
    }
}

/** Deja el jar en una carpeta de mods. De ella solo toca los jar de este mod. */
@UntrackedTask(because = "La carpeta de destino también cambia fuera de Gradle")
abstract class InstallModJar : DefaultTask() {
    @get:InputFile
    abstract val jar: RegularFileProperty

    // Sin declararla como salida: Gradle crearía la carpeta aunque no exista la instancia.
    @get:Internal
    abstract val modsDir: DirectoryProperty

    @TaskAction
    fun install() {
        val source = jar.get().asFile
        val folder = modsDir.orNull?.asFile
        if (folder == null || !folder.isDirectory) {
            logger.lifecycle("Orbit: no se instala, no existe la carpeta de mods ($folder)")
            return
        }
        val target = folder.resolve(source.name)
        val olderVersions = folder.listFiles { file ->
            file.isFile && file.name != source.name && OWN_JAR.matches(file.name)
        }.orEmpty()
        if (olderVersions.isEmpty() && target.isFile && Files.mismatch(source.toPath(), target.toPath()) == -1L) {
            logger.lifecycle("Orbit: ya estaba instalado en $target")
            return
        }
        try {
            // Antes de copiar: nunca deben quedar dos versiones del mismo mod.
            olderVersions.forEach { Files.delete(it.toPath()) }
            Files.copy(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } catch (error: IOException) {
            throw GradleException(
                "Orbit: no se pudo instalar en $folder. Si Minecraft está abierto, ciérralo y vuelve a compilar.",
                error,
            )
        }
        logger.lifecycle("Orbit: instalado en $target. Si el juego estaba abierto, reinícialo.")
    }

    private companion object {
        val OWN_JAR = Regex("""pvpclient-.+\+mc.+\.jar""")
    }
}

// Un build incluido solo ejecuta lo que este le pide: sin esto, `build` se saltaría los tests de common/.
tasks.check {
    dependsOn(gradle.includedBuild("common").task(":checkAll"))
}

// Cada build con las pruebas en verde instala el jar en la instancia Orbit del launcher.
val installModJar = tasks.register<InstallModJar>("installModJar") {
    val enabled = providers.gradleProperty("orbit_install").map { it.toBoolean() }.orElse(true)
    onlyIf("orbit_install no es false") { enabled.get() }
    dependsOn(tasks.check)
    jar = tasks.jar.flatMap { it.archiveFile }
    modsDir = layout.dir(
        providers.gradleProperty("orbit_mods_dir")
            .orElse(
                providers.environmentVariable("APPDATA")
                    .map { "$it/PvPClient/instances/$minecraftVersion-orbit/mods" },
            )
            .map { File(it) },
    )
}

tasks.build {
    dependsOn(installModJar)
}

// El mismo código produce el mismo jar byte a byte: su hash solo cambia si cambia el contenido.
tasks.withType<AbstractArchiveTask>().configureEach {
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}
