plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient-auth")

dependencies {
    implementation(project(":modules:core", "namedElements"))
    implementation(libs.gson)
}
