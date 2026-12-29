plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
}

// CI diagnostics (temporary): surface failure causes as annotations.
println("::notice::TAVRO root script configuring")
gradle.buildFinished { result ->
    val failure = result.failure
    if (failure != null) {
        var current: Throwable? = failure
        val parts = mutableListOf<String>()
        while (current != null) {
            parts.add(current.javaClass.simpleName + ": " + (current.message ?: ""))
            current = current.cause
        }
        val msg = "ROOTBUILDFAIL " + parts.joinToString(" <- ").replace("\n", " | ").take(2000)
        println("::error::" + msg)
        val summary = System.getenv("GITHUB_STEP_SUMMARY")
        if (summary != null) java.io.File(summary).appendText("\n## Diagnostics\n\n" + msg + "\n")
    } else {
        println("::notice::TAVRO build succeeded")
    }
}
gradle.taskGraph.whenReady {
    val summary = System.getenv("GITHUB_STEP_SUMMARY")
    if (summary != null) java.io.File(summary).appendText("\nTask graph: " + allTasks.joinToString(",") { it.path }.take(1000) + "\n")
}
