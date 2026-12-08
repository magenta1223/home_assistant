plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    api(project(":shared-kernel"))
    implementation(project(":platform:config"))
    implementation(project(":platform:runtime"))

    api(libs.ktor.server.core)
    api(libs.ktor.server.auth)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)

    testImplementation(libs.kotlin.test)
}
