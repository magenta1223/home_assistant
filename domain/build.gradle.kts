plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":shared-kernel"))

    // Testing
    testImplementation(libs.kotlin.test)
}
