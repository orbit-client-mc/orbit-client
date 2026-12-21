plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient-auth")

dependencies {
    implementation(project(":modules:core", "namedElements"))
    implementation(libs.gson)
    // Login chain, saved token, account state and texts, shared with the modern client (common/auth).
    api("me.hazch.pvpclient.common:auth")
}

// The launcher passes no -Dpvpclient.msaClientId, so the public client ID travels in the jar.
tasks.named<ProcessResources>("processResources") {
    val msaClientId = providers.gradleProperty("msa_client_id").getOrElse("")
    inputs.property("msaClientId", msaClientId)
    filesMatching("pvpclient-auth.properties") {
        expand(mapOf("msaClientId" to msaClientId))
    }
}
