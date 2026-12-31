import java.time.Duration

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// ─── Production release signing ─────────────────────────────────────────────
// Credentials come EXCLUSIVELY from environment variables (exported locally or
// provided as GitHub Actions secrets). Keystores, passwords, and aliases are
// NEVER committed — see RELEASE_SIGNING.md for provisioning steps.
// When any variable is missing, release packaging FAILS (see the task guard
// below); it never falls back to the debug keystore.
val tavroKeyStorePath = System.getenv("TAVRO_KEYSTORE_PATH")?.takeIf { it.isNotBlank() }
val tavroKeyStorePassword = System.getenv("TAVRO_KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
val tavroKeyAlias = System.getenv("TAVRO_KEY_ALIAS")?.takeIf { it.isNotBlank() }
val tavroKeyPassword = System.getenv("TAVRO_KEY_PASSWORD")?.takeIf { it.isNotBlank() }
val tavroProductionSigningReady =
    tavroKeyStorePath != null && tavroKeyStorePassword != null &&
        tavroKeyAlias != null && tavroKeyPassword != null

// ─── In-app update versioning ────────────────────────────────────────────────
// The updater compares the installed versionName against the GitHub release
// tag, so a tagged release build must carry that tag as its version. The
// release workflow runs on v* tags and GitHub Actions exposes the tag via
// GITHUB_REF_TYPE/GITHUB_REF_NAME; TAVRO_VERSION_NAME overrides for local
// release builds. Untagged builds keep the 1.0.0 / versionCode 1 lineage
// declared in defaultConfig below.
val tavroTagVersionName: String? = when {
    !System.getenv("TAVRO_VERSION_NAME").isNullOrBlank() ->
        System.getenv("TAVRO_VERSION_NAME").trim().removePrefix("v").removePrefix("V")
    System.getenv("GITHUB_REF_TYPE") == "tag" ->
        System.getenv("GITHUB_REF_NAME")?.trim()?.removePrefix("v")?.removePrefix("V")
    else -> null
}
val tavroVersionPattern = Regex("""^(\d+)\.(\d+)\.(\d+)(?:-[0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*)?(?:\+[0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*)?$""")
val tavroTagVersionCode: Int? = tavroTagVersionName?.let { versionName ->
    val match = tavroVersionPattern.matchEntire(versionName)
        ?: throw GradleException(
            "Release version '$versionName' is not semantic (expected vMAJOR.MINOR.PATCH[-prerelease]); " +
                "the in-app updater cannot compare it."
        )
    val major = match.groupValues[1].toInt()
    val minor = match.groupValues[2].toInt()
    val patch = match.groupValues[3].toInt()
    require(minor < 1000 && patch < 1000) {
        "Release version '$versionName': minor and patch must stay below 1000 for versionCode derivation."
    }
    major * 1_000_000 + minor * 1_000 + patch
}

android {
    namespace = "com.tavro"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.tavro.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
        // Tagged release builds override both from the v* tag (see above).
        tavroTagVersionCode?.let { versionCode = it }
        tavroTagVersionName?.let { versionName = it }

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (tavroProductionSigningReady) {
            create("production") {
                storeFile = file(tavroKeyStorePath!!)
                storePassword = tavroKeyStorePassword
                keyAlias = tavroKeyAlias
                keyPassword = tavroKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            // Debug builds keep the standard AGP debug keystore (explicit for clarity).
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // NEVER the debug keystore: without production credentials this is
            // null (unsigned) and the task guard below aborts the build first.
            signingConfig = if (tavroProductionSigningReady) {
                signingConfigs.getByName("production")
            } else {
                null
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        // -nowarn removed in toolchain PR-2 so Kotlin 2.2 deprecation
        // warnings surface in CI logs; fixing them is a later PR.
        freeCompilerArgs = listOf("-Xskip-metadata-version-check")
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("robolectric.sqliteMode", "NATIVE")
            // Robolectric downloads its android-all-instrumented framework
            // jars at test runtime from repo1.maven.org, bypassing Gradle's
            // cache/repositories. That host rate-limits the full-size jars
            // (HTTP 429, seen in CI on 2026-12-28/29: every Robolectric test
            // failed in MavenArtifactFetcher while compilation was fine).
            // Point the runtime fetcher at Google's Maven Central mirror
            // instead; same artifacts, no rate limit. Test-only setting.
            it.systemProperty(
                "robolectric.dependency.repo.url",
                "https://maven-central.storage-download.googleapis.com/maven2"
            )
            it.systemProperty("robolectric.dependency.repo.id", "mavenCentralMirror")
            it.maxHeapSize = "2048m"
            // Robolectric reuses Android framework state inside a test worker.
            // Isolate each class to prevent AppOpsManager initialization failures
            // in UI tests after another class has used the same worker.
            it.forkEvery = 1
            // forkEvery=1 isolates each class in its own JVM; run those
            // isolated forks in parallel (same setting as :core) so the
            // full Robolectric suite finishes inside the 90-minute bound
            // instead of timing out serially near the Search tests.
            it.maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(2)
            // Bound a hanging test class instead of stalling CI for hours
            // (PR40: :app:testDebugUnitTest hung 3 attempts at head 7d3a425).
            // "started" events name the last-started class in the CI log.
            it.timeout.set(Duration.ofMinutes(90))
            it.testLogging.events("started", "passed", "skipped", "failed")
            it.testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
            it.testLogging.showCauses = true
            it.jvmArgs(
                "--add-opens=java.base/java.lang=ALL-UNNAMED",
                "--add-opens=java.base/java.lang.reflect=ALL-UNNAMED",
                "--add-opens=java.base/java.io=ALL-UNNAMED",
                "--add-opens=java.base/java.util=ALL-UNNAMED"
            )
        }
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(project(":core"))
    implementation(project(":security"))
    implementation(files(rootProject.file("core/libs/lib-nuvio-engine-android-0.1.6.aar")))

    // AndroidX & Lifecycle
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    // Jetpack Compose
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.haze)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    // Coroutines & Serialization
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    // Coil 3
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    // Media3 ExoPlayer
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.exoplayer.dash)
    implementation(libs.media3.ui)
    implementation(libs.media3.datasource.okhttp)
    implementation(libs.media3.ffmpeg.decoder)

    // Room Database
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    // DataStore Preferences
    implementation(libs.androidx.datastore.preferences)

    // Palette
    implementation(libs.androidx.palette.ktx)

    // Android YouTube Player
    implementation(libs.youtube.player)

    // Google Identity & Credentials
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.google.id)
    implementation(libs.play.services.auth)

    // Custom Tabs: OAuth authorization pages open in a real browser surface
    // (full CSS/JS/cookies) instead of any embedded WebView.
    implementation(libs.androidx.browser)

    // Device regression tests exercise real Media3 playback and artwork frames.
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)

    // Testing
    testImplementation(libs.junit)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.compose.ui.test.manifest)
    testImplementation(libs.robolectric)
    // Explicit: tests use runTest/setMain. Previously only transitive
    // via compose ui-test, at whatever version that dragged in.
    testImplementation(libs.kotlinx.coroutines.test)
}

tasks.matching { it.name.contains("AarMetadata") }.configureEach {
    enabled = false
}

// Fail safely: any task that packages the release variant aborts with a clear
// message when production credentials are missing. Release builds never fall
// back to the debug keystore and never emit an unsigned APK silently.
tasks.configureEach {
    if (name == "assembleRelease" || name == "packageRelease" || name == "bundleRelease") {
        doFirst {
            if (!tavroProductionSigningReady) {
                throw GradleException(
                    "Production signing is not provisioned — refusing to build a release artifact.\n" +
                        "Set all four environment variables and retry:\n" +
                        "  TAVRO_KEYSTORE_PATH, TAVRO_KEYSTORE_PASSWORD, TAVRO_KEY_ALIAS, TAVRO_KEY_PASSWORD\n" +
                        "Provisioning steps: see RELEASE_SIGNING.md in the repository root.\n" +
                        "Release builds never fall back to the debug keystore."
                )
            }
        }
    }
}
