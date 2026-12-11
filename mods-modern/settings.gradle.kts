// Build aparte del cliente 1.8.9 (raíz del repo): no se incluyen entre sí.
pluginManagement {
    repositories {
        maven("https://maven.fabricmc.net/") { name = "Fabric" }
        mavenCentral()
        gradlePluginPortal()
    }
}

rootProject.name = "orbit-modern"

// Código compartido con el cliente 1.8.9 (sin clases de Minecraft); resuelve me.hazch.pvpclient.common:*.
includeBuild("../common")
