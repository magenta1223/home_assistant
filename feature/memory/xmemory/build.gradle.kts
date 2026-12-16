plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    api(project(":feature:memory:api"))
    implementation(project(":feature:identity:api"))
    implementation(project(":feature:sourceimport:api"))
    implementation(project(":platform:config"))
    implementation(project(":platform:llm"))
    implementation(project(":platform:persistence"))
    implementation(project(":platform:runtime"))

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.schema.generator.json)
    implementation(libs.sqlite.jdbc)
    implementation(libs.logback.classic)

    testImplementation(testFixtures(project(":platform:llm")))
    testImplementation(libs.exposed.migration.jdbc)
    testImplementation(libs.kotlin.test)
}
