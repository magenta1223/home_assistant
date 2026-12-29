plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":platform:liveupdate:api"))
    implementation(project(":platform:web"))
    implementation(libs.ktor.server.sse)
    implementation(libs.kotlinx.coroutines.core)

    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.kotlin.test)
}
