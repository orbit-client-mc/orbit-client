plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient-scoreboard")

dependencies {
    implementation(project(":modules:core", "namedElements"))
}
