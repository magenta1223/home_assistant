plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":platform:notification:api"))

    testImplementation(libs.kotlin.test)
}
