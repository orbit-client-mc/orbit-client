plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient-brand")

dependencies {
    // org.lwjgl.opengl.Display (window icon) comes from legacy-lwjgl3 at runtime (LWJGL 2 is excluded).
    modCompileOnly(libs.legacy.lwjgl3)
    // legacy-lwjgl3 creates the window with SDL3; the icon is set on it directly.
    compileOnly(libs.lwjgl.sdl)
}

tasks.test {
    // The brand images are decoded with ImageIO in the tests; no display needed.
    systemProperty("java.awt.headless", "true")
}
