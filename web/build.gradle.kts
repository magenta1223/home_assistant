import com.github.gradle.node.npm.task.NpmTask

plugins {
    `java-library`
    alias(libs.plugins.node)
}

// Gradle downloads its own Node, so a machine that builds the server needs no Node installed.
node {
    version.set("26.15.1")
    download.set(true)
    npmInstallCommand.set("ci")
}

// The version the app shows is the last commit that changed the app itself, so a commit to the server alone leaves the
// bundles, and with them the version, the same.
val lastWebCommit = providers.exec {
    workingDir(projectDir)
    commandLine("git", "log", "-1", "--date=format:%Y-%m-%d %H:%M", "--format=%cd (%h)", "--", ".")
}.standardOutput.asText.map(String::trim)

val buildWebApp = tasks.register<NpmTask>("buildWebApp") {
    group = "build"
    description = "Type-checks the web app and builds it into dist/ with Vite."
    dependsOn(tasks.npmInstall)
    npmCommand.set(listOf("run", "build"))
    environment.put("VITE_LAST_COMMIT", lastWebCommit)
    inputs.dir("src")
    inputs.files("index.html", "package.json", "package-lock.json", "tsconfig.json", "vite.config.ts")
    outputs.dir("dist")
}

val lintWebApp = tasks.register<NpmTask>("lintWebApp") {
    group = "verification"
    description = "Lints the web app with ESLint, failing on findings that are not frozen in eslint-suppressions.json."
    dependsOn(tasks.npmInstall)
    npmCommand.set(listOf("run", "lint"))
}

tasks.named("check") {
    dependsOn(lintWebApp)
}

// The built app joins the server's classpath under static/, where the server serves its pages.
tasks.processResources {
    from(buildWebApp) { into("static") }
}
