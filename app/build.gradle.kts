plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "com.nj.launcher"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.nj.launcher"
        minSdk = 29
        targetSdk = 29
        versionCode = 12
        versionName = "1.2.0"
    }
    buildTypes {
        // Debug-signed so it installs; use your own key before distributing.
        release { signingConfig = signingConfigs.getByName("debug") }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    lint { checkReleaseBuilds = false }
}
