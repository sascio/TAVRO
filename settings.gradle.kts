pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // Google's Maven Central mirror first: repo1.maven.org rate-limits
        // CI runners (HTTP 429 on Robolectric nativeruntime downloads,
        // Build & Test failed twice 2027-01-01/02 with 0 test failures).
        // Same mirror already trusted for Robolectric's runtime fetcher
        // in app/build.gradle.kts. mavenCentral() stays as fallback.
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        mavenCentral()
        maven("https://jitpack.io")
    }
}
rootProject.name = "TAVRO"
include(":core", ":app", ":shared", ":security")
