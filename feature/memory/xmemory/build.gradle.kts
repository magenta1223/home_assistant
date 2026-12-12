plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":feature:memory:api"))
    implementation(project(":feature:identity:api"))
    implementation(project(":feature:sourceimport:api"))

    implementation(libs.logback.classic)

    testImplementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.kotlin.test)
}
