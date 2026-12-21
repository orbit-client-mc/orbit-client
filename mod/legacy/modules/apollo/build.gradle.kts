plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient-apollo")

dependencies {
    implementation(project(":modules:core", "namedElements"))
    // Server waypoints are shown by the client's own waypoint system.
    implementation(project(":modules:waypoints", "namedElements"))
    // Message readers, limits and the server list, shared with the modern client (common/apollo).
    api("me.hazch.pvpclient.common:apollo")
}
