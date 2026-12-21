plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.musicwallah.core.ui"
    compileSdk { version = release(37) { minorApiLevel = 1 } }

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:common"))
    implementation(project(":core:player"))

    api(platform(libs.androidx.compose.bom))
    api(libs.bundles.compose.ui)
    api(libs.coil.compose)
    api(libs.coil.network.okhttp)
    api(libs.androidx.palette.ktx)
    api(libs.media3.ui)
    api(libs.media3.exoplayer)
}
