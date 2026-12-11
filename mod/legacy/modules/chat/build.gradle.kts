plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient-chat")

dependencies {
    implementation(project(":modules:core", "namedElements"))
    // org.lwjgl.input.Mouse comes from legacy-lwjgl3 at runtime (LWJGL 2 is excluded).
    modCompileOnly(libs.legacy.lwjgl3)
}
