plugins {
    id("com.android.application")
    id("com.google.gms.google-services") apply false
}
// Allows Gradle Sync and offline shopping features before Firebase setup.
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}
android {
    namespace = "com.example.smartshopping"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.example.smartshopping"
        minSdk = 26
        targetSdk = 34
        versionCode = 16
        versionName = "7.4.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    implementation(platform("com.google.firebase:firebase-bom:35.2.0"))
    implementation("com.google.firebase:firebase-ai")
    implementation("com.google.firebase:firebase-appcheck-debug")
    implementation("com.google.guava:guava:31.0.1-android")
}
