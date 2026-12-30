plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":feature:calendar:api"))
    implementation(project(":feature:identity:api"))
    implementation(project(":platform:liveupdate:api"))

    testImplementation(libs.kotlin.test)
}
