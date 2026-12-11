plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient-gui")

dependencies {
    implementation(project(":modules:core", "namedElements"))
    // Module screen and HUD editor logic shared with the modern client (common/gui).
    api("me.hazch.pvpclient.common:gui")
    // org.lwjgl.input.Mouse/Keyboard and GL11 come from legacy-lwjgl3 at runtime (LWJGL 2 is excluded).
    modCompileOnly(libs.legacy.lwjgl3)
}

tasks.test {
    // Fonts and icons are rasterised with Java2D in the tests; no display needed.
    systemProperty("java.awt.headless", "true")
}
