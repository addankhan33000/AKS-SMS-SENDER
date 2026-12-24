plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val textBeeApiKey = (System.getenv("TEXTBEE_API_KEY") ?: "").replace("\"", "\\\"")
val textBeeDeviceId = (System.getenv("TEXTBEE_DEVICE_ID") ?: "6b2d00147522d04abed9dac2").replace("\"", "\\\"")
val textBeeBaseUrl = (System.getenv("TEXTBEE_BASE_URL") ?: "https://api.textbee.dev/api/v1").replace("\"", "\\\"")

android {
    namespace = "com.aks.smssender"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.aks.smssender"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        buildConfigField("String", "TEXTBEE_API_KEY", "\"$textBeeApiKey\"")
        buildConfigField("String", "TEXTBEE_DEVICE_ID", "\"$textBeeDeviceId\"")
        buildConfigField("String", "TEXTBEE_BASE_URL", "\"$textBeeBaseUrl\"")
    }

    buildFeatures {
        compose = true
        buildConfig = true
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
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}
