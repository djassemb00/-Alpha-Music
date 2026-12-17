plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.djassemb00.alphamusic.wear"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.djassemb00.alphamusic.wear"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    // Watch ↔ phone data layer (R32).
    implementation("com.google.android.gms:play-services-wearable:18.1.0")
}
