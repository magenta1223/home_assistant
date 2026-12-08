plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    implementation(project(":platform:config"))
    implementation(project(":platform:llm"))
    implementation(project(":platform:runtime"))
    implementation(project(":platform:persistence"))
    implementation(project(":feature:identity:impl"))
    implementation(project(":feature:finance:impl"))
    implementation(project(":feature:sourceimport:impl"))
    implementation(project(":feature:chat:impl"))
    implementation(project(":feature:memory:xmemory"))
    implementation(project(":feature:todo:impl"))
    implementation(project(":platform:notification:impl"))


    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.schema.generator.json)
    implementation(libs.exposed.core)
    implementation(libs.exposed.jdbc)
    implementation(libs.sqlite.jdbc)
    implementation(libs.logback.classic)
    implementation(libs.pdfbox)
    implementation(libs.webpush)

    testImplementation(libs.kotlin.test)
}
