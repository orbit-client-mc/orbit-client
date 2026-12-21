plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient-network")

dependencies {
    implementation(project(":modules:core", "namedElements"))
    // Jitter, tick rate, queue delays, the status ping and their texts, shared with the modern client (common/network).
    api("me.hazch.pvpclient.common:network")
}
