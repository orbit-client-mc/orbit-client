plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient-performance")

dependencies {
    implementation(project(":modules:core", "namedElements"))
    api("me.hazch.pvpclient.common:performance")
    // Display, GLFW and SDL (frame pacing, adaptive vsync) come from legacy-lwjgl3 at runtime.
    modCompileOnly(libs.legacy.lwjgl3)
}
