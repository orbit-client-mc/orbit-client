// Code shared by every Minecraft version of Orbit: plain Java, no game, Loom or LWJGL on its classpath.
// The 1.8.9 build (legacy/) and the modern one (modern/) both include this build.
dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
        }
    }
}

rootProject.name = "orbit-common"

include(":core", ":gui", ":shaders", ":cosmetics", ":diagnostics", ":performance", ":hud", ":scoreboard", ":tab", ":chat", ":visual", ":pvp", ":waypoints", ":apollo", ":network", ":window", ":brand", ":font", ":auth")
