plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    api(project(":platform:notification:api"))
    implementation(project(":platform:config"))
    implementation(project(":platform:persistence"))
    implementation(project(":platform:runtime"))
    implementation(project(":platform:web"))
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.webpush)
    implementation(libs.kotlinx.coroutines.core)

    testImplementation(libs.exposed.migration.jdbc)
    testImplementation(libs.kotlin.test)
}
