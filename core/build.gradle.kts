import java.util.Properties

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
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
 * Blank/missing values fall through to the next source. Values are trimmed,
 * so stray whitespace from a secret store or properties file is never baked.
 * Secrets are never hardcoded in this file or anywhere in the repository.
 */
fun credentialValue(name: String, default: String = ""): String =
    System.getenv(name)?.trim()?.takeIf { it.isNotEmpty() }
        ?: localProperties.getProperty(name)?.trim()?.takeIf { it.isNotEmpty() }
        ?: default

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
        // No FREEKZ_KEY_TOKEN field: nothing reads it since the plugin
        // key globals/host functions were closed (PluginSecurityPolicy),
        // so baking it would only put an unused credential in the binary.
        // Do not re-add without a host-side consumer and a security review.
        buildConfigField("String", "SUPABASE_URL", "\"${credentialValue("SUPABASE_URL", "")}\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"${credentialValue("SUPABASE_ANON_KEY", "")}\"")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${credentialValue("GOOGLE_WEB_CLIENT_ID", "")}\"")
        buildConfigField("String", "GIFT_RECEIPT_PUBLIC_KEY", "\"${credentialValue("GIFT_RECEIPT_PUBLIC_KEY", "")}\"")
        // Ownership: empty defaults — original-owner workers.dev/github.io hosts are NOT used.
        // STATIC_CATALOG_BASE_URL enables the static catalog CDN when a TAVRO-owned mirror is hosted.
        buildConfigField("String", "STATIC_CATALOG_BASE_URL", "\"${credentialValue("STATIC_CATALOG_BASE_URL", "")}\"")
        // No GIFT_WORKER_BASE_URL / IS_SIDELOAD_BUILD fields: repo-wide audit
        // found zero runtime readers for either (gift flow uses Supabase;
        // nothing gates on a sideload flag), and no workflow wires them.
        // Baking unused config only widens the binary's surface. Do not
        // re-add without a host-side consumer and a security review; a
        // future sideload flag should be a platform constant with a real
        // consumer, not an environment-fed credential-style field.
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

    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs = listOf("-Xskip-metadata-version-check")
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.all {
            it.maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(2)
        }
    }
}

dependencies {
    api(files("libs/quickjs-kt.jar"))
    compileOnly(files("libs/lib-nuvio-engine-android-0.1.6.aar"))
    testImplementation(files("libs/lib-nuvio-engine-android-0.1.6.aar"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.jsoup)
    implementation("com.fasterxml.jackson.module:jackson-module-kotlin:2.16.1")
    implementation("com.google.android.material:material:1.12.0")
    implementation("com.dylibso.chicory:runtime:1.0.0")
    compileOnly(platform(libs.androidx.compose.bom))
    compileOnly("androidx.compose.runtime:runtime")
    testImplementation("junit:junit:4.13.2")
}

// ---------------------------------------------------------------------------
// Production-release integrity: a release artifact must never bake blank,
// placeholder, or malformed OAuth/TMDB identifiers (they are injected at the
// release Assemble step only). Every message lists credential NAMES and a
// problem category only — never values, never lengths.
//
// How the guard triggers (task-name bypass closed):
//  * Fast path: an explicitly requested release-artifact task fails during
//    configuration, before anything runs.
//  * Catch-all: the resolved task graph is checked before execution, so
//    lifecycle routes (assemble, build, bundle), abbreviated task names, and
//    transitive routes (installRelease) are caught by the release-artifact
//    task they put in the graph — the requested spelling no longer matters.
//  * Debug/test/lint graphs contain no release-artifact task, so keyless PR
//    CI (testDebugUnitTest, assembleDebug, lintDebug) is untouched. The
//    keyless-CI placeholder in local.properties stays valid for those builds
//    and is refused only when a release artifact would bake it.
//  * Dry runs produce no artifact and are not blocked.
// Validity (a real-looking but wrong/expired key) is NOT proven here; that
// needs an API call and is a workflow/owner decision, not a Gradle check.
// Note: taskGraph.whenReady is incompatible with configuration cache; if
// that is ever enabled, move this check into a verify task wired as a
// dependency of the release-artifact tasks instead.
// ---------------------------------------------------------------------------

// BEGIN pure release-credential guard logic (no Gradle APIs; harness-tested verbatim)

/** True for known dummy values that must never ship in a release artifact. */
fun isPlaceholderCredentialValue(value: String): Boolean {
    val normalized = value.trim().lowercase()
    if (normalized.isEmpty()) return false
    if (normalized.contains("placeholder")) return true
    if (normalized.startsWith("your-") || normalized.startsWith("your_") ||
        normalized.startsWith("your ") || normalized.startsWith("insert-") ||
        normalized.startsWith("insert_") || normalized.startsWith("<") ||
        normalized.startsWith("\${")
    ) {
        return true
    }
    if (normalized.length >= 4 && normalized.all { it == normalized[0] }) return true
    return normalized in setOf(
        "changeme", "change-me", "change_me",
        "replaceme", "replace-me", "replace_me",
        "todo", "tbd", "null", "undefined", "none", "n/a",
        "example", "dummy", "test", "testing", "sample",
        "123456", "12345678", "123456789", "abcdef", "abcdefgh",
    )
}

/**
 * Problem category for a required release credential, or null when usable:
 * "missing" (blank), "placeholder" (known dummy), or "malformed" (contains
 * whitespace, a quote, a backslash, or a control character, which would
 * corrupt the generated BuildConfig string literal). Category only — the
 * value itself is never returned or logged.
 */
fun releaseCredentialProblem(value: String): String? = when {
    value.isBlank() -> "missing"
    isPlaceholderCredentialValue(value) -> "placeholder"
    value.any { it.isWhitespace() || it == '"' || it == '\\' || it.isISOControl() } -> "malformed"
    else -> null
}

/**
 * True for tasks that package or install the release variant (flavour infix
 * allowed for future product flavours). Deliberately not "any *Release task":
 * testReleaseUnitTest, lintRelease, compileReleaseKotlin and friends produce
 * no shipped artifact and must stay runnable keyless.
 */
fun isReleaseArtifactTaskName(taskName: String): Boolean {
    val simpleName = taskName.substringAfterLast(':')
    return Regex("^(assemble|bundle|install|package|sign)([A-Z][A-Za-z0-9]*)?Release(Bundle|UniversalApk|Aar)?$")
        .matches(simpleName)
}

// END pure release-credential guard logic

val requiredReleaseCredentials = listOf("TRAKT_CLIENT_ID", "SIMKL_CLIENT_ID", "TMDB_API_KEY")

fun enforceReleaseCredentials() {
    if (gradle.startParameter.isDryRun) return
    val problems = requiredReleaseCredentials.mapNotNull { name ->
        releaseCredentialProblem(credentialValue(name))?.let { problem -> "$name ($problem)" }
    }
    if (problems.isNotEmpty()) {
        throw GradleException(
            "Release build blocked: required credentials are missing, placeholder, or malformed " +
                "(names and category only): " + problems.joinToString(", ") +
                ". Provide real values via the release workflow secrets (Assemble step) or local.properties.",
        )
    }
}

if (gradle.startParameter.taskNames.any { task -> isReleaseArtifactTaskName(task) }) {
    enforceReleaseCredentials()
}
gradle.taskGraph.whenReady {
    if (allTasks.any { task -> isReleaseArtifactTaskName(task.name) }) {
        enforceReleaseCredentials()
    }
}
