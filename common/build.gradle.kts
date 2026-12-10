// Every project here is a plain Java library for each version's build, which depends on it as
// me.hazch.pvpclient.common:<project> and nests it in its jar.
val catalog = libs

// The oldest game Orbit supports (1.8.9) runs on Java 21.
val javaVersion = 21

subprojects {
    apply(plugin = "java-library")

    group = "me.hazch.pvpclient.common"
    version = "1.0.0"

    configure<BasePluginExtension> {
        archivesName.set("orbit-common-${project.name}")
    }
    configure<JavaPluginExtension> {
        toolchain.languageVersion.set(JavaLanguageVersion.of(javaVersion))
    }

    dependencies {
        // The game provides both at runtime; compiling against its versions keeps newer APIs out.
        "compileOnly"(catalog.gson.game)
        "compileOnly"(catalog.log4j.api.game)

        "testImplementation"(platform(catalog.junit.bom))
        "testImplementation"(catalog.junit.jupiter)
        "testImplementation"(catalog.assertj)
        "testImplementation"(catalog.gson.game)
        "testImplementation"(catalog.log4j.api.game)
        "testRuntimeOnly"(catalog.log4j.core.game)
        "testRuntimeOnly"(catalog.junit.launcher)
    }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.release.set(javaVersion)
    }

    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
        systemProperty("java.awt.headless", "true")
    }

    // The same sources always give the same jar, like the mod jars that nest it.
    tasks.withType<AbstractArchiveTask>().configureEach {
        isPreserveFileTimestamps = false
        isReproducibleFileOrder = true
    }
}

// What the 1.8.9 build depends on, so a new project here cannot be left out of its check.
tasks.register("checkAll") {
    dependsOn(subprojects.map { "${it.path}:check" })
}
