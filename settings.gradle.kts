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
        mavenCentral()
        maven("https://jitpack.io")
    }
}
rootProject.name = "TAVRO"
include(":core", ":app", ":shared")

// CI diagnostics (temporary): settings evaluates first, so this catches
// failures in root/subproject script evaluation and plugin resolution.
val summaryPath = System.getenv("GITHUB_STEP_SUMMARY")
if (summaryPath != null) {
    java.io.File(summaryPath).appendText("\nSettings evaluated. Summary env present.\n")
}
gradle.buildFinished { result ->
    val failure = result.failure
    val msg = if (failure == null) {
        "BUILD OK"
    } else {
        var current: Throwable? = failure
        val parts = mutableListOf<String>()
        while (current != null) {
            parts.add(current.javaClass.name + ": " + (current.message ?: ""))
            current = current.cause
        }
        "SETTINGSBUILDFAIL " + parts.joinToString(" <- ").replace("\n", " | ").take(3000)
    }
    println("::error::" + msg)
    val summary = System.getenv("GITHUB_STEP_SUMMARY")
    if (summary != null) {
        java.io.File(summary).appendText("\n## Diagnostics\n\n" + msg + "\n")
    }
}
