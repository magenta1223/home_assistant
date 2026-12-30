plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":shared-kernel"))

    testImplementation(libs.kotlin.test)
}
