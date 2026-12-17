plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.djassemb00.alphamusic"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.djassemb00.alphamusic"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    // Release signing comes from keystore/ (checked in for CI convenience —
    // this is an open-source sideload build, not a Play Store upload).
    signingConfigs {
        val keystorePropsFile = rootProject.file("keystore/keystore.properties")
        if (keystorePropsFile.exists()) {
            // Minimal key=value reader — keeps the DSL free of java.* references.
            val props = keystorePropsFile.readLines()
                .filter { it.contains('=') }
                .associate { line ->
                    val idx = line.indexOf('=')
                    line.substring(0, idx).trim() to line.substring(idx + 1).trim()
                }
            create("release") {
                storeFile = rootProject.file("keystore/release.p12")
                storePassword = props["storePassword"]
                keyAlias = props["keyAlias"]
                keyPassword = props["keyPassword"]
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.navigation:navigation-compose:2.8.5")

    // Artwork loading
    implementation("io.coil-kt:coil-compose:2.6.0")

    // Palette: extract accent colors from album artwork (Material You)
    implementation("androidx.palette:palette-ktx:1.0.0")

    // Playback (ExoPlayer + MediaSession: background service, notification,
    // headset / Bluetooth button support)
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-session:1.5.1")

    // Chromecast (R28).
    implementation("com.google.android.gms:play-services-cast-framework:21.4.0")
    implementation("androidx.mediarouter:mediarouter:1.6.0")
    // Wear OS data layer (R32): watch remote + state push — 18.1.0 is the
    // release line verified against this app's minSdk26.
    implementation("com.google.android.gms:play-services-wearable:18.1.0")
    // (#35) profileinstaller removed in R48: no baseline profile is bundled,
    // so the dependency was a no-op. Re-add together with real profile generation.

    // Unit tests: JSON parsing regression guards for the Audius catalog.
    // org.json is stubbed in android.jar, so tests use the real artifact.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")

    // Local database (favorites, playlists, streams)
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
}
