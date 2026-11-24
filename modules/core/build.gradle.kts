plugins {
    id("pvpclient.mod")
}

base.archivesName.set("pvpclient-core")

dependencies {
    // Ships the fixed Gson to the runtime classpath (vanilla/Ornithe bring 2.10, which has no nesting limit).
    api(libs.gson)
}
