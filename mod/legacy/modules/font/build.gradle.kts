plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient-font")

dependencies {
    implementation(project(":modules:core", "namedElements"))
    // The bundled fonts are the screens' (Geist, with its licence).
    implementation(project(":modules:gui", "namedElements"))
    // Catalogue, downloads and the choice of font, shared with the modern client (common/font).
    api("me.hazch.pvpclient.common:font")
}
