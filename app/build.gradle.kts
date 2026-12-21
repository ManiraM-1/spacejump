import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.spacejump.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.spacejump.app"
        minSdk = 30
        targetSdk = 35
        versionCode = 100 + (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 0)
        versionName = "1.0.${System.getenv("GITHUB_RUN_NUMBER") ?: "0"}"
        manifestPlaceholders["appLabel"] = "@string/app_name"
        // The speech engine is native code; phones from the last several years are 64-bit ARM.
        ndk {
            abiFilters += "arm64-v8a"
        }

        // The speech test build installs beside the real app, under its own name.
        if (project.findProperty("sttTest") == "true") {
            applicationIdSuffix = ".stttest"
            versionNameSuffix = "-stt-test"
            manifestPlaceholders["appLabel"] = "SpaceJump STT Test"
        }
    }

    val keystorePath = System.getenv("SIGNING_KEYSTORE_PATH")
    signingConfigs {
        if (keystorePath != null) {
            create("ci") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("SIGNING_STORE_PASSWORD")
                keyAlias = System.getenv("SIGNING_KEY_ALIAS")
                keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // The speech test build is shrunk (unused code and resources removed) to keep it small.
            val shrink = project.findProperty("sttTest") == "true"
            isMinifyEnabled = shrink
            isShrinkResources = shrink
            if (shrink) proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (keystorePath != null) signingConfigs.getByName("ci") else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Store the speech engine's native library compressed: a smaller download (it is unpacked
    // once on install).
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }

    buildFeatures {
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.32.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
