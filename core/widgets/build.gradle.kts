plugins { alias(libs.plugins.android.library) }
android { namespace = "com.musicwallah.core.widgets"; compileSdk { version = release(37) { minorApiLevel = 1 } }; defaultConfig { minSdk = 26 }; compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 } }
dependencies { implementation(project(":core:model")); implementation(libs.androidx.core.ktx) }
