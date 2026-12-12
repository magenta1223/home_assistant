plugins {
    alias(libs.plugins.kotlin.jvm)
    `java-test-fixtures`
}

dependencies {
    api(project(":shared-kernel"))
    api(project(":platform:runtime"))
    api(libs.mcp.kotlin.sdk.server)
    implementation(libs.ktor.server.core)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.logback.classic)
    testImplementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.ktor.server.test.host)

    testFixturesApi(libs.ktor.server.test.host)
    testFixturesImplementation(libs.ktor.server.content.negotiation)
    testFixturesImplementation(libs.ktor.serialization.kotlinx.json)
    testFixturesImplementation(libs.kotlinx.serialization.json)
}
