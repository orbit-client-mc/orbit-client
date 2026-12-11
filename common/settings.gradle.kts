// Code shared by every Minecraft version of Orbit: plain Java, no game, Loom or LWJGL on its classpath.
// The 1.8.9 build (repository root) and the modern one (mods-modern/) both include this build.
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

include(":core", ":gui", ":shaders", ":cosmetics", ":diagnostics", ":performance")
