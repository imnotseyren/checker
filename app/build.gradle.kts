plugins {
 id("com.android.application")
 id("org.jetbrains.kotlin.android")
}
android {
 namespace = "com.imnotseyren.checker"
 compileSdk = 35
 defaultConfig {
  applicationId = "com.imnotseyren.checker"
  minSdk = 26
  targetSdk = 35
  versionCode = 1
  versionName = "1.0.0"
  buildConfigField("String", "GEMINI_API_KEY", "\"" + (project.findProperty("GEMINI_API_KEY") ?: "") + "\"")
 }
 buildFeatures { buildConfig = true }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
 kotlinOptions { jvmTarget = "17" }
}
dependencies {
 implementation("androidx.core:core-ktx:1.15.0")
 implementation("com.google.mlkit:text-recognition:16.0.1")
}
