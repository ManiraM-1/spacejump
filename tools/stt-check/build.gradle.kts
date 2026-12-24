// Runs SpaceJump's on-device speech code on a normal computer, against the real models and
// sample recordings, to check the models load and write the right words. Not part of the app.
plugins {
    kotlin("jvm") version "2.1.0"
    application
}

val app = "../../app/src/main/java/com/spacejump/app"

// The few text helpers the speech core uses, copied from the app so nothing Android comes along.
val agentCode = tasks.register<Sync>("agentCode") {
    from("$app/agent") { include("Telugu.kt", "Words.kt", "LanguageGuess.kt", "SpeechLanguage.kt", "AppMatch.kt", "FastPath.kt") }
    into(layout.buildDirectory.dir("agent"))
}

sourceSets {
    main {
        kotlin {
            srcDir("$app/stt/core")
            srcDir(agentCode)
            // Asks Google over the internet: not part of the on-device models checked here.
            exclude("**/GeminiEar.kt")
        }
    }
}

// The app's speech-core tests, run here too.
val coreTests = tasks.register<Sync>("coreTests") {
    from("../../app/src/test/java/com/spacejump/app") { include("SttCoreTest.kt") }
    into(layout.buildDirectory.dir("core-tests"))
}

sourceSets {
    test {
        kotlin { srcDir(coreTests) }
    }
}

dependencies {
    implementation("com.microsoft.onnxruntime:onnxruntime:1.32.0")
    testImplementation("junit:junit:4.13.2")
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

application {
    mainClass.set("SttCheckKt")
}
