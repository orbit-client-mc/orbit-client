plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient-cosmetics")

dependencies {
    implementation(project(":modules:core", "namedElements"))
    // The cape editor is drawn with the same fonts, colours and renderer as the module screen.
    implementation(project(":modules:gui", "namedElements"))
    // org.lwjgl.opengl (mipmaps of the badge textures) comes from legacy-lwjgl3 at runtime.
    modCompileOnly(libs.legacy.lwjgl3)
    // The game runs with Gson 2.10 and this module parses input from the network with it, so its tests do too.
    testImplementation("com.google.code.gson:gson") {
        version { strictly("2.10") }
    }
}

// The signing tool is a single file run with `java tools/BadgeSign.java`; its tests live here.
sourceSets.test {
    java.srcDir(rootProject.file("tools"))
}
