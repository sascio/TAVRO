import java.util.zip.ZipFile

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

// Resolve the five SDKs exercised by the suite through Gradle before launching
// Robolectric workers. Its independent Maven downloader can repeatedly hit HTTP
// 429 across fresh workers. Each SDK needs a separate, non-transitive
// configuration because they share one Maven artifact ID. The pinned versions
// match Robolectric 4.14.1 DefaultSdkProvider (including the latest SDK used
// for resource loading). The CI workflow already caches this public SDK path.
val ciRobolectricSdkDir = file(
    "${System.getProperty("user.home")}/.m2/repository/org/robolectric/android-all-instrumented/tavro-ci-4.14.1"
)
val ciRobolectricSdkVersions = listOf(
    "8.0.0_r4-robolectric-r1-i7",
    "10-robolectric-5803371-i7",
    "13-robolectric-9030017-i7",
    "14-robolectric-10818077-i7",
    "15-robolectric-12650502-i7"
)
val ciRobolectricSdks = ciRobolectricSdkVersions.associateWith { version ->
    configurations.detachedConfiguration(
        dependencies.create("org.robolectric:android-all-instrumented:$version")
    ).apply { isTransitive = false }
}
val prepareCiRobolectricSdks = tasks.register("prepareCiRobolectricSdks") {
    inputs.property("sdkVersions", ciRobolectricSdkVersions)
    outputs.dir(ciRobolectricSdkDir)
    doLast {
        ciRobolectricSdkDir.mkdirs()
        ciRobolectricSdks.forEach { (version, configuration) ->
            val target = ciRobolectricSdkDir.resolve("android-all-instrumented-$version.jar")
            if (!target.isFile) {
                val resolved = configuration.singleFile
                val staged = ciRobolectricSdkDir.resolve(target.name + ".tmp")
                resolved.copyTo(staged, overwrite = true)
                ZipFile(staged).use { check(it.size() > 0) }
                check(staged.renameTo(target)) { "Could not stage Robolectric SDK $version" }
            }
            ZipFile(target).use { check(it.size() > 0) }
        }
    }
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
        freeCompilerArgs = listOf("-Xskip-metadata-version-check", "-nowarn")
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("robolectric.sqliteMode", "NATIVE")
            if (System.getenv("GITHUB_ACTIONS") == "true") {
                it.dependsOn(prepareCiRobolectricSdks)
                it.inputs.dir(ciRobolectricSdkDir)
                it.systemProperty("robolectric.dependency.dir", ciRobolectricSdkDir.absolutePath)
            }
            it.maxHeapSize = "2048m"
            // Robolectric reuses Android framework state inside a test worker.
            // Isolate each class to prevent AppOpsManager initialization failures
            // in UI tests after another class has used the same worker.
            it.forkEvery = 1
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
    debugImplementation("androidx.compose.ui:ui-test-manifest")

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
    implementation("org.jellyfin.media3:media3-ffmpeg-decoder:1.5.0+1")

    // Room Database
    val roomVersion = "2.6.1"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")

    // DataStore Preferences
    implementation("androidx.datastore:datastore-preferences:1.1.7")

    // Palette
    implementation("androidx.palette:palette-ktx:1.0.0")

    // Android YouTube Player
    implementation(libs.youtube.player)

    // Google Identity & Credentials
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.google.id)
    implementation("com.google.android.gms:play-services-auth:20.7.0")

    // Custom Tabs: OAuth authorization pages open in a real browser surface
    // (full CSS/JS/cookies) instead of any embedded WebView.
    implementation(libs.androidx.browser)

    // Device regression tests exercise real Media3 playback and artwork frames.
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")

    // Testing
    testImplementation("junit:junit:4.13.2")
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("org.robolectric:robolectric:4.14.1")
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
