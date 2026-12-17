plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// The default is the developer's own computer, reached with "adb reverse tcp:8080 tcp:8080".
// Builds for testers need -Pharraf.gatewayUrl=https://...
val gatewayUrl = providers.gradleProperty("harraf.gatewayUrl").getOrElse("http://127.0.0.1:8080")

android {
    namespace = "ir.harraf.app"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "ir.harraf.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 4
        versionName = "0.1.2"
        buildConfigField("String", "GATEWAY_URL", "\"$gatewayUrl\"")
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // The last Compose and OkHttp releases that work with compileSdk 36.
    implementation(platform("androidx.compose:compose-bom:2026.06.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.12.4")
    implementation("com.squareup.okhttp3:okhttp:5.4.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver3:5.4.0")
}
