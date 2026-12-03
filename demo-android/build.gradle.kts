plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

kotlin {
    jvmToolchain(21)
    compilerOptions { optIn.add("dev.kiyoshi.braccato.types.internal.InternalBraccatoApi") }
}

android {
    namespace = "braccato.demo.android"
    compileSdk = 37

    defaultConfig {
        applicationId = "braccato.demo.android"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
    }
}

dependencies {
    implementation(project(":braccato-compose"))
    implementation(project(":braccato-parsers"))
    implementation(libs.compose.foundation)
    implementation(libs.androidx.activity)
    implementation(libs.coroutines.android)
}
