plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":feature-chat-api"))

    implementation(libs.logback.classic)

    testImplementation(libs.kotlin.test)
}
