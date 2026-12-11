pluginManagement {
    includeBuild("build-logic")
    repositories {
        maven("https://maven.fabricmc.net/") { name = "Fabric" }
        maven("https://maven.ornithemc.net/releases") { name = "Ornithe Releases" }
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    versionCatalogs {
        // At the repository root because common/ reads it too.
        create("libs") { from(files("../gradle/libs.versions.toml")) }
    }
}

rootProject.name = "PvPClient"

// Code shared with the modern client (no Minecraft classes); resolves me.hazch.pvpclient.common:*.
includeBuild("../common")

// Each module is its own mod (own fabric.mod.json + mixins) bundled into the root jar via jar-in-jar.
// Adding a module = add its path here; the root build picks it up automatically.
include(
    ":modules:apollo",
    ":modules:auth",
    ":modules:brand",
    ":modules:chat",
    ":modules:core",
    ":modules:cosmetics",
    ":modules:font",
    ":modules:gui",
    ":modules:hud",
    ":modules:network",
    ":modules:performance",
    ":modules:pvp",
    ":modules:scoreboard",
    ":modules:security",
    ":modules:tab",
    ":modules:visual",
    ":modules:waypoints",
    ":modules:window",
)
