plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.ktor)
    id("application")
}

application {
    mainClass.set("com.homeassistant.app.ApplicationKt")
    applicationDefaultJvmArgs = listOf("-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8")
}

// cmd.exe refuses a line longer than 8191 characters, and the jar-by-jar classpath of every module outgrew it.
tasks.named<CreateStartScripts>("startScripts") {
    doLast {
        windowsScript.writeText(
            windowsScript.readText().replace(Regex("(?m)^set CLASSPATH=.*$"), Regex.escapeReplacement("set CLASSPATH=%APP_HOME%\\lib\\*")),
        )
    }
}

tasks.named<JavaExec>("run") {
    workingDir = rootProject.projectDir
}

tasks.register<JavaExec>("setupEmbedding") {
    group = "application"
    description = "Installs the pinned Windows Ollama runtime and prepares the embedding model."
    mainClass.set("com.homeassistant.app.setup.OllamaSetupKt")
    classpath = sourceSets["main"].runtimeClasspath
    workingDir = rootProject.projectDir
}

dependencies {
    implementation(project(":platform:llm"))
    implementation(project(":platform:persistence"))
    implementation(project(":platform:runtime"))
    implementation(project(":platform:web"))
    implementation(project(":web"))
    implementation(project(":feature:identity:impl"))
    implementation(project(":feature:finance:impl"))
    implementation(project(":feature:sourceimport:impl"))
    implementation(project(":feature:chat:impl"))
    implementation(project(":feature:memory:xmemory"))
    implementation(project(":feature:todo:impl"))
    implementation(project(":feature:calendar:impl"))
    implementation(project(":platform:notification:impl"))
    implementation(project(":platform:liveupdate:impl"))

    // Ktor server
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.auth)
    implementation(libs.ktor.server.netty)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.ktor.server.config.yaml)
    implementation(libs.ktor.server.call.logging)
    implementation(libs.kotlinx.coroutines.core)

    // Logging
    implementation(libs.logback.classic)

    // Testing
    testImplementation(project(":platform:runtime"))
    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.kotlin.test)
}
