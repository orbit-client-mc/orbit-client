plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient-security")

dependencies {
    implementation(project(":modules:core", "namedElements"))
}
