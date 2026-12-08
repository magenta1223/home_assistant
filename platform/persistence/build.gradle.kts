plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(libs.exposed.core)
    api(libs.exposed.jdbc)
    implementation(libs.sqlite.jdbc)
    implementation(libs.flyway.core)
    implementation(libs.logback.classic)

    testImplementation(libs.kotlin.test)
}
