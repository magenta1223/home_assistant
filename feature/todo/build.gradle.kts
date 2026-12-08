plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":application"))
    api(project(":domain"))

    implementation(project(":platform-notification-api"))

    testImplementation(libs.kotlin.test)
}
