plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient-hud")

dependencies {
    implementation(project(":modules:core", "namedElements"))
}
