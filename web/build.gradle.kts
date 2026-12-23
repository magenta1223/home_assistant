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

val buildWebApp = tasks.register<NpmTask>("buildWebApp") {
    group = "build"
    description = "Type-checks the web app and builds it into dist/ with Vite."
    dependsOn(tasks.npmInstall)
    npmCommand.set(listOf("run", "build"))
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
