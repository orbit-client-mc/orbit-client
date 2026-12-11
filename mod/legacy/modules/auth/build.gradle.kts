plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient-auth")

dependencies {
    implementation(project(":modules:core", "namedElements"))
    implementation(libs.gson)
}

// The launcher passes no -Dpvpclient.msaClientId, so the public client ID travels in the jar.
tasks.named<ProcessResources>("processResources") {
    val msaClientId = providers.gradleProperty("msa_client_id").getOrElse("")
    inputs.property("msaClientId", msaClientId)
    filesMatching("pvpclient-auth.properties") {
        expand(mapOf("msaClientId" to msaClientId))
    }
}
