// TAVRO :shared — Kotlin Multiplatform spike module.
//
// Purpose: prove that TAVRO's pure core logic (models, hero trailer
// selection/policy, fuzzy search matching, search ranking/filters/groups)
// compiles and tests on iOS (iosArm64 + iosSimulatorArm64) without touching
// the Android app. The Android :app/:core modules do not depend on this
// module yet; the files here are copies of the pure originals with the
// java.* usages replaced by common-Kotlin equivalents (see each file).
//
// Toolchain: same Kotlin as the rest of the project (libs.versions.toml),
// no version bump for the spike.

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    androidTarget {
        compilations.all {
            kotlinOptions {
                jvmTarget = "17"
            }
        }
    }

    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            // Spike: does quickjs-kt compile for iOS with the project's
            // current Kotlin version? See QuickJsSpike.kt.
            implementation(libs.quickjs.kt)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

// Spike diagnostic: commonTest also runs as Android unit tests on a desktop
// JVM, which cannot load quickjs-kt's Android native library (upstream
// documents needing the -jvm artifact for that). Exclude only that one test
// from the JVM unit-test task so this job still proves Android/JVM
// compilation; the test itself runs in the iOS simulator job.
tasks.withType<Test>().configureEach {
    filter {
        excludeTestsMatching("com.tavro.core.js.QuickJsSpikeTest")
    }
}

android {
    namespace = "com.tavro.shared"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
