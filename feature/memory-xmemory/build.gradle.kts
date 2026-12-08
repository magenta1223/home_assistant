plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":feature-memory-api"))

    implementation(libs.logback.classic)

    testImplementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.kotlin.test)
}
