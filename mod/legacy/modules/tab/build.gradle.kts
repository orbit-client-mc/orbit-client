plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient-tab")

dependencies {
    implementation(project(":modules:core", "namedElements"))
    // Options and ping logic without the game, shared with the modern client (common/tab).
    api("me.hazch.pvpclient.common:tab")
}
