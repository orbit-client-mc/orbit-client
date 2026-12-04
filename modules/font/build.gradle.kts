plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient-font")

dependencies {
    implementation(project(":modules:core", "namedElements"))
    // The bundled fonts are the screens' (Geist, with its licence).
    implementation(project(":modules:gui", "namedElements"))
}
