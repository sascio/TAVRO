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

    // Plain JVM target so common code (including the player API design in
    // com.tavro.player) compiles and tests on the JVM without an Android
    // SDK or a Mac: ./gradlew :shared:jvmTest
    jvm {
        compilations.all {
            kotlinOptions {
                jvmTarget = "17"
            }
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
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
