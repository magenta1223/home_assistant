plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":feature:todo:api"))
    implementation(project(":feature:identity:api"))

    implementation(project(":platform:notification:api"))

    testImplementation(libs.kotlin.test)
}
