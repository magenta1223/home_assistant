plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    api(project(":application"))
    api(project(":domain"))

    implementation(project(":configuration"))
    implementation(project(":integration-llm"))
    implementation(project(":infrastructure"))
    implementation(project(":feature-identity"))
    implementation(project(":feature-finance"))
    implementation(project(":feature-sourceimport"))
    implementation(project(":feature-chat"))
    implementation(project(":feature-memory-xmemory"))
    implementation(project(":feature-todo"))
    implementation(project(":platform-notification"))


    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.schema.generator.json)
    implementation(libs.exposed.core)
    implementation(libs.exposed.jdbc)
    implementation(libs.sqlite.jdbc)
    implementation(libs.flyway.core)
    implementation(libs.logback.classic)
    implementation(libs.pdfbox)
    implementation(libs.webpush)

    testImplementation(libs.kotlin.test)
}
