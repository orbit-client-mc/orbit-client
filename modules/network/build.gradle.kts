plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient-network")

dependencies {
    implementation(project(":modules:core", "namedElements"))
}
