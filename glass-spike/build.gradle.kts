// TAVRO glass spike — smallest proof for one question:
// can Compose Multiplatform + Haze glass blur compile (and render) for iOS
// over a moving, colourful surface, at the project's current toolchain?
//
// Versions are pinned to the current toolchain generation on purpose:
// Kotlin 2.0.21 (project-wide) + Compose Multiplatform 1.7.3 (the CMP
// release paired with Kotlin 2.0.21 / Jetpack Compose 1.7.x) + Haze 1.1.1
// (last Haze compiled with Kotlin 2.0.21; 1.2.0+ needs Kotlin 2.1.0 for
// iOS klibs). The app's Haze 1.7.2 is built against CMP 1.10 and needs
// the toolchain upgrade before iOS, so it is not used here.
//
// Targets: iOS device + simulator (the compile proof), JVM (fast local
// compile + offscreen render proof of the same common code). No Android
// target: the Android app already proves Haze on Android, and keeping this
// module out of the Android build means it cannot disturb :app.

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.jetbrains.compose)
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    jvm {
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
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.ui)
            implementation(libs.haze.spike)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
