plugins { id("com.android.application") version "8.7.3" }

// A pretend payment app for the emulator check: it answers UPI links and watches the Accessibility switch.
android {
    namespace = "com.example.standinpay"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.example.standinpay"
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
