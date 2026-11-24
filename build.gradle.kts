// Root mod "pvpclient": aggregates every module under modules/ and owns the dev run configuration.
plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient")

val featureModules = subprojects.filter { it.parent?.path == ":modules" }

repositories {
    // Vendored builds of third-party mods (see third_party/); a Maven layout so Loom can nest them.
    maven(uri("libs/maven")) {
        name = "Vendored"
        content { includeGroup("me.hazch.pvpclient.vendored") }
    }
}

dependencies {
    // Replaces LWJGL 2 with LWJGL 3 at runtime (SDL3 window/input, modern natives).
    modImplementation(libs.legacy.lwjgl3)

    // Celeritas terrain renderer (LGPL-3.0, own mod jar), built for gen2 from third_party/celeritas.
    // Its fastutil dependency is not shaded and 1.8.9 does not ship it.
    // Both ship inside the release jar (jar-in-jar) so the client is self-contained.
    modImplementation(libs.celeritas)
    include(libs.celeritas)
    implementation(libs.fastutil)
    include(libs.fastutil)

    featureModules.forEach { module ->
        implementation(project(module.path, "namedElements"))
        include(project(module.path))
    }
}

loom {
    runs {
        named("client") {
            runDir("run")
            // Offline dev account name; override with -Pdev_username=<name>.
            programArgs("--username", providers.gradleProperty("dev_username").getOrElse("enzotest123"))
            // Mojang's patchy instantiates the JDK DNS provider reflectively for SRV lookups; on Java 9+
            // that needs this export. The PvPClient 1.8.9 version JSON must pass the same JVM argument.
            vmArg("--add-exports=jdk.naming.dns/com.sun.jndi.dns=ALL-UNNAMED")
            // Dev only: apply every mixin at start-up so broken injections fail fast (see CoreBootstrap).
            vmArg("-Dpvpclient.mixinAudit=true")
            // Microsoft login (account button on the title screen); a public client ID, not a secret.
            providers.gradleProperty("msa_client_id").orNull?.let { vmArg("-Dpvpclient.msaClientId=$it") }
        }
        remove(getByName("server"))
    }
    mods {
        register("pvpclient") { sourceSet(sourceSets.main.get()) }
        featureModules.forEach { module ->
            register("pvpclient-${module.name}") { sourceSet("main", module.path) }
        }
    }
}
