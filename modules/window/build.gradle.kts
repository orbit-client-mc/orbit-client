plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient-window")

dependencies {
    implementation(project(":modules:core", "namedElements"))
    // legacy-lwjgl3 creates the window with SDL3; it and these bindings are on the classpath at runtime.
    modCompileOnly(libs.legacy.lwjgl3)
    compileOnly(libs.lwjgl.sdl)
}
