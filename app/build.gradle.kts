plugins {
 id("com.android.application")
 id("org.jetbrains.kotlin.android")
 id("org.jetbrains.kotlin.plugin.compose")
}
android {
 namespace = "dk.ophav.app"
 compileSdk = 35
 defaultConfig { applicationId = "dk.ophav.app"; minSdk = 26; targetSdk = 35; versionCode = 6; versionName = "0.6.0" }
 buildFeatures { compose = true }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
dependencies {
 implementation("androidx.activity:activity-compose:1.10.1")
 implementation("androidx.browser:browser:1.8.0")
 implementation(platform("androidx.compose:compose-bom:2025.02.00"))
 implementation("androidx.compose.material3:material3")
 implementation("androidx.compose.ui:ui")
 implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
 testImplementation("junit:junit:4.13.2")
 testImplementation("org.json:json:20240303")
}

kotlin { jvmToolchain(17) }


