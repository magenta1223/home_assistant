import de.aaschmid.gradle.plugins.cpd.Cpd
import dev.detekt.gradle.extensions.DetektExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension

plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ktor) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.cpd)
}

allprojects {
    repositories {
        mavenCentral()
    }
}

cpd {
    language = "kotlin"
    minimumTokenCount = 100
}

tasks.named<Cpd>("cpdCheck") {
    source = files(subprojects.map { it.fileTree("src/main") }).asFileTree.matching { include("**/*.kt") }
}

tasks.register("setupEmbedding") {
    group = "application"
    description = "Installs the pinned Windows Ollama runtime and prepares the embedding model."
    dependsOn(":app:setupEmbedding")
}

tasks.register("setupRuntime") {
    group = "application"
    description = "Prepares all project-managed local runtimes."
    dependsOn("setupEmbedding")
}

val testDeploymentScripts = tasks.register<Exec>("testDeploymentScripts") {
    group = "verification"
    description = "Runs Windows deployment script regression tests."
    onlyIf { System.getProperty("os.name").startsWith("Windows", ignoreCase = true) }
    workingDir(rootDir)
    commandLine(
        "powershell.exe",
        "-NoLogo",
        "-NoProfile",
        "-NonInteractive",
        "-ExecutionPolicy",
        "Bypass",
        "-File",
        rootProject.file("scripts/test-deploy-runtime-control.ps1").absolutePath,
    )
}

tasks.register("test") {
    group = "verification"
    description = "Runs every project and deployment script test."
    dependsOn(testDeploymentScripts)
    dependsOn(subprojects.filter { it.buildFile.exists() }.map { "${it.path}:test" })
}

subprojects {
    // Module names repeat across folders (api, impl), so each module is identified by its parent path as well.
    group = "com.homeassistant" + parent!!.path.replace(':', '.').removeSuffix(".")
    version = "1.0.0"

    plugins.withId("org.jetbrains.kotlin.jvm") {
        extensions.configure<KotlinJvmProjectExtension> {
            jvmToolchain(21)
            compilerOptions { allWarningsAsErrors.set(true) }
        }
        apply(plugin = "dev.detekt")
        extensions.configure<DetektExtension> {
            buildUponDefaultConfig.set(true)
            baseline.set(file("detekt-baseline.xml"))
        }
        tasks.named("check") { dependsOn(":cpdCheck") }
    }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
    }

    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
    }

    plugins.withType<BasePlugin> {
        extensions.configure<BasePluginExtension> { archivesName.set(path.removePrefix(":").replace(':', '-')) }
    }
}
