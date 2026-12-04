plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient-tab")

dependencies {
    implementation(project(":modules:core", "namedElements"))
}
