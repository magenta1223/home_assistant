plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":feature-identity-api"))

    testImplementation(libs.kotlin.test)
}
