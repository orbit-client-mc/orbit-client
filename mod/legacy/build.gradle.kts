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

    // Shared code (common/), a plain jar: Loom nests it with a generated fabric.mod.json.
    include("me.hazch.pvpclient.common:core")
    include("me.hazch.pvpclient.common:gui")
    include("me.hazch.pvpclient.common:shaders")
    include("me.hazch.pvpclient.common:cosmetics")
    include("me.hazch.pvpclient.common:diagnostics")
    include("me.hazch.pvpclient.common:performance")
    include("me.hazch.pvpclient.common:hud")
    include("me.hazch.pvpclient.common:scoreboard")
    include("me.hazch.pvpclient.common:tab")
    include("me.hazch.pvpclient.common:chat")
    include("me.hazch.pvpclient.common:visual")
    include("me.hazch.pvpclient.common:pvp")
    include("me.hazch.pvpclient.common:waypoints")
    include("me.hazch.pvpclient.common:apollo")
    include("me.hazch.pvpclient.common:network")
    include("me.hazch.pvpclient.common:window")
    include("me.hazch.pvpclient.common:brand")
    include("me.hazch.pvpclient.common:font")
    include("me.hazch.pvpclient.common:auth")

    featureModules.forEach { module ->
        implementation(project(module.path, "namedElements"))
        include(project(module.path))
    }
}

loom {
    // Keeps authlib's DEBUG output (the join request, with the access token) out of run/logs/debug.log.
    log4jConfigs.from(file("../tools/dev-log4j.xml"))
    runs {
        named("client") {
            runDir("run")
            // Offline dev account name; override with -Pdev_username=<name>.
            programArgs("--username", providers.gradleProperty("dev_username").getOrElse("enzotest123"))
            // Mojang's patchy instantiates the JDK DNS provider reflectively for SRV lookups; on Java 9+
            // that needs this export. The PvPClient 1.8.9 version JSON must pass the same JVM argument.
            vmArg("--add-exports=jdk.naming.dns/com.sun.jndi.dns=ALL-UNNAMED")
            // Garbage collector, chosen by measuring world changes on Hypixel (-Pgc=zgc|g1|default).
            // Generational ZGC is the default: 30 s with two world changes paused 0.17 ms in total, against
            // 218 ms for the tuned G1 below, at no extra CPU. Fixed heaps, so they never resize mid-game.
            // The PvPClient launcher profile must pass the same arguments.
            // A larger code cache keeps JIT churn (mixins, JFR) from forcing a code-unloading collection.
            val common = listOf("-XX:+AlwaysPreTouch", "-XX:+DisableExplicitGC", "-XX:ReservedCodeCacheSize=512m")
            val heap = listOf("-Xms2G", "-Xmx2G") + common
            when (providers.gradleProperty("gc").getOrElse("zgc")) {
                "g1" -> vmArgs(heap + listOf(
                    "-XX:+UseG1GC",
                    "-XX:MaxGCPauseMillis=15",
                    // 4 MiB regions: chunk packets (up to ~2 MiB) stay out of the humongous path.
                    "-XX:G1HeapRegionSize=4M",
                    "-XX:+ParallelRefProcEnabled",
                ))
                "zgc" -> vmArgs(listOf("-Xms3G", "-Xmx3G") + common + listOf("-XX:+UseZGC", "-XX:+ZGenerational"))
                "default" -> {}
                else -> throw GradleException("Unknown -Pgc value; use zgc, g1 or default")
            }
            // Dev only: apply every mixin at start-up so broken injections fail fast (see CoreBootstrap).
            vmArg("-Dpvpclient.mixinAudit=true")
            // Microsoft login (account button on the title screen); a public client ID, not a secret.
            providers.gradleProperty("msa_client_id").orNull?.let { vmArg("-Dpvpclient.msaClientId=$it") }
            // Shader pack to use, a folder or .zip in run/shaderpacks (-Pshaderpack=minimal). Off when unset.
            providers.gradleProperty("shaderpack").orNull?.let { vmArg("-Dpvpclient.shaderpack=$it") }
            // Logs how long the GPU spends on each stage of a pack's frame, every 5 s (-Pgputimers). Off when unset.
            if (providers.gradleProperty("gputimers").isPresent) vmArg("-Dpvpclient.gputimers=true")
            // A local badge list with its own key, for testing (-PbadgesDevDir=<folder>). Ignored outside development.
            providers.gradleProperty("badgesDevDir").orNull?.let { vmArg("-Dpvpclient.badgesDevDir=${file(it).absolutePath}") }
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

tasks.test {
    // CardTextFitTest measures the menu font with Java2D; no display needed.
    systemProperty("java.awt.headless", "true")
}

// An included build only runs what this one depends on: without this, `build` here would skip common's tests.
tasks.check {
    dependsOn(gradle.includedBuild("common").task(":checkAll"))
}
