plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient-apollo")

dependencies {
    implementation(project(":modules:core", "namedElements"))
    // Server waypoints are shown by the client's own waypoint system.
    implementation(project(":modules:waypoints", "namedElements"))
}
