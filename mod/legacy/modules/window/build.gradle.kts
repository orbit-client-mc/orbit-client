plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient-window")

dependencies {
    implementation(project(":modules:core", "namedElements"))
    // The saved window size and its file, shared with the modern client (common/window).
    api("me.hazch.pvpclient.common:window")
    // legacy-lwjgl3 creates the window with SDL3; it and these bindings are on the classpath at runtime.
    modCompileOnly(libs.legacy.lwjgl3)
    compileOnly(libs.lwjgl.sdl)
}
