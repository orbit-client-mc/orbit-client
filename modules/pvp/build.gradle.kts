plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient-pvp")

dependencies {
    implementation(project(":modules:core", "namedElements"))
    // org.lwjgl.input.Keyboard/Mouse come from legacy-lwjgl3 at runtime (LWJGL 2 is excluded).
    modCompileOnly(libs.legacy.lwjgl3)
}
