plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.kotlin.plugin.compose") // required with Kotlin 2.0 when compose = true
}

// Signing: CI provides the keystore via env vars (IDEAVAULT_STORE_FILE etc.);
// without them, release builds fall back to debug signing so local builds work.
// NB: named keystorePath (not storeFile) to avoid shadowing the SigningConfig
// property inside the create{} block.
val keystorePath = System.getenv("IDEAVAULT_STORE_FILE")

android {
    namespace = "com.example.ideavault"
    compileSdk = 35

    buildFeatures {
        compose = true
        buildConfig = true // used by the update checker for VERSION_NAME
    }

    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("IDEAVAULT_STORE_PASSWORD")
                keyAlias = System.getenv("IDEAVAULT_KEY_ALIAS")
                keyPassword = System.getenv("IDEAVAULT_KEY_PASSWORD")
            }
        }
    }

    defaultConfig {
        applicationId = "com.example.ideavault"
        minSdk = 26
        targetSdk = 35
        versionCode = 4
        versionName = "1.3"
    }

    buildTypes {
        release {
            signingConfig = if (keystorePath != null) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    // Compose compiler version is handled by Kotlin 2.x plugin; no composeOptions needed.
}

dependencies {
    // AndroidX core & Compose
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.4")

    // Compose BOM + Material3
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // Networking & serialization
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.1")

    // Coroutines (transitively available via lifecycle, but declare explicitly)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
}
