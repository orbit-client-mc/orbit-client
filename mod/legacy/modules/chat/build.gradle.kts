plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient-chat")

dependencies {
    implementation(project(":modules:core", "namedElements"))
    // Repeated messages, mentions, the sounds offered and the texts, shared with the modern client (common/chat).
    api("me.hazch.pvpclient.common:chat")
    // org.lwjgl.input.Mouse comes from legacy-lwjgl3 at runtime (LWJGL 2 is excluded).
    modCompileOnly(libs.legacy.lwjgl3)
}
