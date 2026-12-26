plugins {
    alias(libs.plugins.android.application) apply false
    // AGP 9 compiles Kotlin itself; this only raises the Kotlin Gradle plugin it uses to the catalog's version.
    alias(libs.plugins.kotlin.android) apply false
}
