plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient-cosmetics")

dependencies {
    implementation(project(":modules:core", "namedElements"))
    api("me.hazch.pvpclient.common:cosmetics")
    // The cape editor is drawn with the same fonts, colours and renderer as the module screen.
    implementation(project(":modules:gui", "namedElements"))
    // org.lwjgl.opengl (mipmaps of the badge textures) comes from legacy-lwjgl3 at runtime.
    modCompileOnly(libs.legacy.lwjgl3)
}
