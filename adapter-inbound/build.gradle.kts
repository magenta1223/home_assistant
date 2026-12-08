plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    api(project(":application"))
    api(project(":domain"))

    implementation(project(":configuration"))
    implementation(project(":infrastructure"))
    implementation(project(":feature-memory-api"))
    implementation(project(":feature-chat-api"))
    implementation(project(":feature-todo-api"))
    implementation(project(":feature-finance-api"))
    implementation(project(":platform-notification-api"))
    implementation(project(":feature-sourceimport-api"))
    implementation(project(":feature-identity-api"))

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.logback.classic)
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.auth)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.poi.ooxml)
    implementation(libs.mcp.kotlin.sdk.server)

    testImplementation(project(":feature-identity"))
    testImplementation(project(":feature-sourceimport"))
    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.kotlin.test)
}
