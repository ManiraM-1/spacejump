plugins { id("com.android.application") version "8.7.3" }

// A pretend video app for the emulator check: its pages come up empty and fill later, as slowly as it is told.
android {
    namespace = "com.example.standintube"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.example.standintube"
        minSdk = 30
        targetSdk = 35
        versionCode = 1
        versionName = "1"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
