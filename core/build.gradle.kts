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
            // Networking Wave 1: common Ktor API behind the TavroHttp seam.
            // Android runs the OkHttp engine over the existing preconfigured
            // clients (DohDns/pool/cache/interceptors unchanged); iOS runs
            // Darwin/NSURLSession (system DNS only, accepted feature loss).
            implementation(libs.ktor.client.core)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.ktor.client.mock)
            implementation(libs.kotlinx.coroutines.test)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        androidMain {
            // Remaining Android files stay in src/main/java for now; new
            // Android-only code (expect/actual implementations) goes in
            // src/androidMain. Phase 1 batch 1 moved the first pure files
            // (addon models/parser/transport URLs, JsUnpacker, hero trailer
            // audio state, plugin/match models) to commonMain.
            kotlin.srcDirs("src/main/java", "src/androidMain/kotlin")
            dependencies {
                api(files("libs/quickjs-kt.jar"))
                compileOnly(files("libs/lib-nuvio-engine-android-0.1.6.aar"))
                implementation(libs.okhttp)
                implementation(libs.ktor.client.okhttp)
                implementation(libs.jsoup)
                // Kept from integration pending a green compile: the tip
                // dropped these as unused (zero source imports found), but
                // removal is deferred until after this lands green rather
                // than bundled into the combine push.
                implementation(libs.okhttp.logging)
                implementation(libs.jackson.module.kotlin)
                implementation(libs.material)
                implementation(libs.chicory.runtime)
                // Annotation-only (@Immutable). Catalog version is pinned
                // to the one Compose BOM 2024.11.00 resolves; platform()
                // notation is not supported inside source-set dependencies.
                compileOnly(libs.androidx.compose.runtime)
                // @VisibleForTesting: declare explicitly instead of relying
                // on it arriving transitively via Material.
                implementation(libs.androidx.annotation)
            }
        }
        androidUnitTest {
            // Remaining JVM tests stay in src/test/java; moved tests live
            // in commonTest and run here too via the commonTest dependency.
            kotlin.srcDirs("src/test/java")
            dependencies {
                implementation(files("libs/lib-nuvio-engine-android-0.1.6.aar"))
                implementation(libs.junit)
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

// Dependencies live in the kotlin source sets above. Jackson, Material,
// Chicory and the OkHttp logging interceptor are kept in androidMain for
// now (zero source imports/usages found); drop them in a follow-up once
// this combine is green, not in the combine push itself.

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
