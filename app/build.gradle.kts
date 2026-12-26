plugins { id("com.android.application") version "8.7.3" }

// Two pretend apps: one records like a screen recorder, camera or call, the other listens as an accessibility service.
android {
    namespace = "com.example.miccheck"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.example.miccheck"
        minSdk = 30
        targetSdk = 35
        versionCode = 1
        versionName = "1"
    }
    flavorDimensions += "who"
    productFlavors {
        create("rec") { applicationIdSuffix = ".rec" }
        create("ear") { applicationIdSuffix = ".ear" }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
