plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":feature-finance-api"))

    testImplementation(libs.kotlin.test)
}
