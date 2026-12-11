plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient-waypoints")

dependencies {
    implementation(project(":modules:core", "namedElements"))
    // The waypoint screen is drawn with the same fonts, colours and renderer as the module screen.
    implementation(project(":modules:gui", "namedElements"))
    // org.lwjgl.input.Mouse and GL11 come from legacy-lwjgl3 at runtime (LWJGL 2 is excluded).
    modCompileOnly(libs.legacy.lwjgl3)
}
