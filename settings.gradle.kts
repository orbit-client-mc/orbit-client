pluginManagement {
    includeBuild("build-logic")
    repositories {
        maven("https://maven.fabricmc.net/") { name = "Fabric" }
        maven("https://maven.ornithemc.net/releases") { name = "Ornithe Releases" }
        gradlePluginPortal()
        mavenCentral()
    }
}

rootProject.name = "PvPClient"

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
