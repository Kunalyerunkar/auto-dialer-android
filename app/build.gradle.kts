plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.autodialer.helper"
    compileSdk = 35
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    defaultConfig {
        applicationId = "com.autodialer.helper"
        minSdk = 29
        targetSdk = 35
        versionCode = 5
        versionName = "0.4.0-ringflow-test"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
}
