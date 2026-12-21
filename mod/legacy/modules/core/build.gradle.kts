plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient-core")

dependencies {
    // Config, lang, profiles and the module model, shared with the modern client (common/core).
    api("me.hazch.pvpclient.common:core")
    // The font browser's model (core.font), which the screens show and the font module fills (common/font).
    api("me.hazch.pvpclient.common:font")
    // Ships the fixed Gson to the runtime classpath (vanilla/Ornithe bring 2.10, which has no nesting limit).
    api(libs.gson)
}

// The texts live in the repository's lang/1.8.9 folder, where they are edited on GitHub; released clients also
// download them from there (see PublishedLang). The jar carries the copy of this build.
tasks.named<ProcessResources>("processResources") {
    from(rootProject.file("../../lang/1.8.9")) {
        include("*.json", "ui/*.json")
        into("pvpclient-lang")
    }
}
