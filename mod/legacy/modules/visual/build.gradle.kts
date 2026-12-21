plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient-visual")

repositories {
    // The vendored Celeritas build (see third_party/celeritas); same Maven folder the root project nests it from.
    maven(rootProject.uri("libs/maven")) {
        name = "Vendored"
        content { includeGroup("me.hazch.pvpclient.vendored") }
    }
}

dependencies {
    implementation(project(":modules:core", "namedElements"))
    api("me.hazch.pvpclient.common:shaders")
    api("me.hazch.pvpclient.common:diagnostics")
    // Crosshair shapes, zoom and freelook states, fog distances, shared with the modern client (common/visual).
    api("me.hazch.pvpclient.common:visual")
    // Keyboard, Display and the GL bindings come from legacy-lwjgl3 (LWJGL 3) at runtime (LWJGL 2 is excluded).
    modCompileOnly(libs.legacy.lwjgl3)
    // The terrain renderer the shader-pack path hooks into; the root jar nests the real one at runtime.
    modCompileOnly(libs.celeritas)
    compileOnly(libs.fastutil)
    // At runtime JOML comes inside the Celeritas jar; the tests do not have that jar, so ShadowCullerTest brings its own.
    testImplementation(libs.joml)
}
