plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "app.homesecondbrain.kakaoexporter"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.homesecondbrain.kakaoexporter"
        minSdk = 30
        targetSdk = 37
        versionCode = 1
        versionName = "0.1"
    }
}

kotlin {
    jvmToolchain(21)
    compilerOptions { allWarningsAsErrors.set(true) }
}
