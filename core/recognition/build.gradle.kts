plugins { alias(libs.plugins.android.library); alias(libs.plugins.kotlin.serialization); alias(libs.plugins.ksp); alias(libs.plugins.hilt) }
android { namespace = "com.musicwallah.core.recognition"; compileSdk { version = release(37) { minorApiLevel = 1 } }; defaultConfig { minSdk = 26 }; compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 } }
dependencies {
    implementation(project(":core:model")); implementation(project(":core:common")); implementation(project(":core:domain")); implementation(project(":core:database")); implementation(project(":core:network")); implementation(project(":core:remote-config"))
    implementation(libs.androidx.core.ktx); implementation(libs.androidx.palette.ktx); implementation(libs.okhttp); implementation(libs.kotlinx.serialization.json); implementation(libs.kotlinx.coroutines.android)
    implementation(libs.hilt.android); ksp(libs.hilt.compiler)
}
