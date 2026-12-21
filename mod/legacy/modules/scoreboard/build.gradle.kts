plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient-scoreboard")

dependencies {
    implementation(project(":modules:core", "namedElements"))
    // Game-free logic and texts, shared with the modern client (common/scoreboard).
    api("me.hazch.pvpclient.common:scoreboard")
}
