plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":platform:runtime"))
    api(libs.mcp.kotlin.sdk.server)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.logback.classic)
    testImplementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.kotlin.test)
}
