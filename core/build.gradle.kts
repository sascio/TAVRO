import java.util.Properties

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

val localProperties = Properties().apply {
    val localPropertiesFile = rootProject.file("local.properties")
    if (localPropertiesFile.exists()) {
        localPropertiesFile.inputStream().use { stream ->
            load(stream)
        }
    }
}

/**
 * Credential resolution for BuildConfig fields:
 *   1. process environment (CI secrets such as GitHub Actions `TMDB_API_KEY`,
 *      `TRAKT_CLIENT_ID`, `SIMKL_CLIENT_ID`) — CI secrets MUST win over the
 *      keyless-test placeholder file, otherwise release APKs bake
 *      `ci-placeholder-client-id` / an empty Simkl id (device OAuth failure:
 *      Trakt `invalid_client`, Simkl `Your client_id is wrong.`)
 *   2. git-ignored `local.properties` (developer machines; also supplies the
 *      placeholder that keeps keyless CI tests green)
 *   3. supplied default (empty unless noted)
 * Blank/missing values fall through to the next source.
 * Secrets are never hardcoded in this file or anywhere in the repository.
 */
fun credentialValue(name: String, default: String = ""): String =
    System.getenv(name)?.takeIf { it.isNotBlank() }
        ?: localProperties.getProperty(name)?.takeIf { it.isNotBlank() }
        ?: default

// ---------------------------------------------------------------------------
// Kotlin Multiplatform conversion, Phase 0 (behaviour-preserving).
//
// :core itself is the shared module — there is no copied :shared twin.
// Every existing file still lives where it always lived: androidMain points
// at src/main/java and androidUnitTest at src/test/java, so this step moves
// nothing and changes no Android behaviour. Files graduate to commonMain in
// small batches as their imports become platform-clean; the source-set
// pointers below shrink as they do. iOS targets exist from day one so common
// code is compile-checked for iOS, but nothing Android-only is exposed to
// them. BuildConfig credentials and the release guard below stay Android-
// target concerns exactly as before.
// ---------------------------------------------------------------------------
kotlin {
    androidTarget {
        compilations.all {
            kotlinOptions {
                jvmTarget = "17"
                freeCompilerArgs = listOf("-Xskip-metadata-version-check")
            }
        }
    }

    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }
        androidMain {
            // Existing files stay in src/main/java for now; new Android-only
            // code (expect/actual implementations) goes in src/androidMain.
            // Phase 1 batch 1 moved the files below to commonMain; the old
            // copies are excluded here until their deletion lands, then this
            // exclude block is removed (no duplicate classes either way).
            kotlin {
                srcDirs("src/main/java", "src/androidMain/kotlin")
                exclude(
                    "com/tavro/core/addons/AddonModels.kt",
                    "com/tavro/core/addons/AddonManifestParser.kt",
                    "com/tavro/core/addons/AddonTransportUrls.kt",
                    "com/tavro/core/util/JsUnpacker.kt",
                    "com/tavro/core/trailer/HeroTrailerAudioState.kt",
                    "com/tavro/core/trailer/TrailerPlaybackSource.kt",
                    "com/tavro/core/model/PluginModels.kt",
                    "com/tavro/core/model/MatchHints.kt",
                )
            }
            dependencies {
                api(files("libs/quickjs-kt.jar"))
                compileOnly(files("libs/lib-nuvio-engine-android-0.1.6.aar"))
                implementation(libs.okhttp)
                implementation(libs.jsoup)
                // Annotation-only (@Immutable). Version pinned to the one
                // Compose BOM 2024.11.00 resolves; platform() notation is
                // not supported inside source-set dependencies.
                compileOnly("androidx.compose.runtime:runtime:1.7.5")
                // @VisibleForTesting was previously transitive via the
                // removed Material dependency; declare it explicitly.
                implementation("androidx.annotation:annotation:1.9.1")
            }
        }
        androidUnitTest {
            // Moved tests live in commonTest now; exclude the old copies
            // until their deletion lands (same batch as androidMain above).
            kotlin {
                srcDirs("src/test/java")
                exclude(
                    "com/tavro/core/addons/AddonManifestParserTest.kt",
                    "com/tavro/core/util/JsUnpackerTest.kt",
                )
            }
            dependencies {
                implementation(files("libs/lib-nuvio-engine-android-0.1.6.aar"))
                implementation("junit:junit:4.13.2")
            }
        }
    }
}

android {
    namespace = "com.tavro.core"
    compileSdk = 36

    defaultConfig {
        minSdk = 26

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")

        buildConfigField("String", "SUBDL_API_KEY", "\"${credentialValue("SUBDL_API_KEY", "")}\"")
        buildConfigField("String", "TRAKT_CLIENT_ID", "\"${credentialValue("TRAKT_CLIENT_ID", "")}\"")
        buildConfigField("String", "TRAKT_CLIENT_SECRET", "\"${credentialValue("TRAKT_CLIENT_SECRET", "")}\"")
        buildConfigField("String", "SIMKL_CLIENT_ID", "\"${credentialValue("SIMKL_CLIENT_ID", "")}\"")
        buildConfigField("String", "TMDB_API_KEY", "\"${credentialValue("TMDB_API_KEY", "")}\"")
        // Ownership: TAVRO routes TMDB traffic to the OFFICIAL public API by default.
        // The original project's private vault proxy must never be the default again;
        // a deployer may point this at their own proxy via local.properties.
        buildConfigField("String", "TMDB_API_BASE_URL", "\"${credentialValue("TMDB_API_BASE_URL", "https://api.themoviedb.org/3")}\"")
        buildConfigField("String", "FREEKZ_KEY_TOKEN", "\"${credentialValue("FREEKZ_KEY_TOKEN", "")}\"")
        buildConfigField("String", "SUPABASE_URL", "\"${credentialValue("SUPABASE_URL", "")}\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"${credentialValue("SUPABASE_ANON_KEY", "")}\"")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${credentialValue("GOOGLE_WEB_CLIENT_ID", "")}\"")
        buildConfigField("String", "GIFT_RECEIPT_PUBLIC_KEY", "\"${credentialValue("GIFT_RECEIPT_PUBLIC_KEY", "")}\"")
        // Ownership: empty defaults — original-owner workers.dev/github.io hosts are NOT used.
        // GIFT_WORKER_BASE_URL is retained for deployer overrides (currently unused at runtime);
        // STATIC_CATALOG_BASE_URL enables the static catalog CDN when a TAVRO-owned mirror is hosted.
        buildConfigField("String", "GIFT_WORKER_BASE_URL", "\"${credentialValue("GIFT_WORKER_BASE_URL", "")}\"")
        buildConfigField("String", "STATIC_CATALOG_BASE_URL", "\"${credentialValue("STATIC_CATALOG_BASE_URL", "")}\"")
        buildConfigField("boolean", "IS_SIDELOAD_BUILD", (credentialValue("IS_SIDELOAD_BUILD", "true").trim().lowercase() == "true").toString())
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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

    // libquickjs.so must keep shipping in the APK. Pin the jniLibs location
    // explicitly: with the multiplatform plugin the default Android source
    // set layout shifts, and a silently dropped .so would still assemble
    // green while breaking the JS plugin runtime on device.
    sourceSets {
        getByName("main") {
            jniLibs.srcDirs("src/main/jniLibs")
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.all {
            it.maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(2)
        }
    }
}

// Dependencies live in the kotlin source sets above. Removed in Phase 0 as
// unused (zero imports/usages in core or app sources): Jackson, Material,
// Chicory, OkHttp logging interceptor.

// ---------------------------------------------------------------------------
// Production-release integrity: a release APK must never bake blank OAuth or
// TMDB identifiers (they are injected at the release Assemble step only).
// Fail fast during release assembly when any required credential is missing.
// The message lists credential NAMES only — never values.
// ---------------------------------------------------------------------------
val releaseAssemblySuffixes = listOf("assembleRelease", "bundleRelease")
if (gradle.startParameter.taskNames.any { task ->
        releaseAssemblySuffixes.any { suffix -> task.endsWith(suffix) }
    }
) {
    val requiredReleaseCredentials = listOf("TRAKT_CLIENT_ID", "SIMKL_CLIENT_ID", "TMDB_API_KEY")
    val missingReleaseCredentials = requiredReleaseCredentials.filter { name -> credentialValue(name).isBlank() }
    if (missingReleaseCredentials.isNotEmpty()) {
        throw GradleException(
            "Release build blocked: missing non-blank credentials (names only): " +
                missingReleaseCredentials.joinToString(", ") +
                ". Provide them via the release workflow secrets (Assemble step) or local.properties.",
        )
    }
}
