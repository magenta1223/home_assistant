plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    implementation(project(":platform:config"))
    implementation(project(":platform:runtime"))
    implementation(project(":platform:web"))
    implementation(project(":feature:memory:api"))
    implementation(project(":feature:chat:api"))
    implementation(project(":feature:todo:api"))
    implementation(project(":feature:finance:api"))
    implementation(project(":platform:notification:api"))
    implementation(project(":feature:sourceimport:api"))
    implementation(project(":feature:identity:api"))

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.logback.classic)
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.auth)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.poi.ooxml)
    implementation(libs.mcp.kotlin.sdk.server)

    testImplementation(project(":feature:identity:impl"))
    testImplementation(project(":feature:sourceimport:impl"))
    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.kotlin.test)
}
