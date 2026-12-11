dependencies {
    api(project(":core"))
}

// The signing tool is a single file run with `java mod/tools/BadgeSign.java`; its tests live here.
sourceSets.test {
    java.srcDir(file("../../tools"))
}
