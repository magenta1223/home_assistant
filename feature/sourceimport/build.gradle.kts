plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":feature-sourceimport-api"))

    testImplementation(libs.kotlin.test)
}
