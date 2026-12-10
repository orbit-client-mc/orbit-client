// Config, language files, profiles and the module model, without any Minecraft class.
// Each version's build depends on it as me.hazch.pvpclient.common:core and nests it in its jar.
plugins {
    `java-library`
}

group = "me.hazch.pvpclient.common"
version = "1.0.0"
base.archivesName.set("orbit-common-core")

// The oldest game Orbit supports (1.8.9) runs on Java 21.
val javaVersion = 21

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(javaVersion))
}

dependencies {
    // The game provides both at runtime; compiling against its versions keeps newer APIs out.
    compileOnly(libs.gson.game)
    compileOnly(libs.log4j.api.game)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj)
    testImplementation(libs.gson.game)
    testImplementation(libs.log4j.api.game)
    testRuntimeOnly(libs.log4j.core.game)
    testRuntimeOnly(libs.junit.launcher)
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(javaVersion)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

// The same sources always give the same jar, like the mod jars that nest it.
tasks.withType<AbstractArchiveTask>().configureEach {
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}
