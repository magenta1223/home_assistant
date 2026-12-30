plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    api(project(":feature:calendar:api"))
    implementation(project(":feature:identity:api"))
    implementation(project(":platform:liveupdate:api"))
    implementation(project(":platform:notification:api"))
    implementation(project(":platform:llm"))
    implementation(project(":platform:persistence"))
    implementation(project(":platform:runtime"))
    implementation(project(":platform:web"))
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)

    testImplementation(libs.ktor.server.content.negotiation)
    testImplementation(libs.ktor.serialization.kotlinx.json)
    testImplementation(libs.ktor.server.test.host)
    testImplementation(testFixtures(project(":platform:llm")))
    testImplementation(libs.exposed.migration.jdbc)
    testImplementation(libs.kotlin.test)
}
