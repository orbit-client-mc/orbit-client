plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient-hud")

dependencies {
    implementation(project(":modules:core", "namedElements"))
    // Texts and colours of the elements, shared with the modern client (common/hud).
    api("me.hazch.pvpclient.common:hud")
}
