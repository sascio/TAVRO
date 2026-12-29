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
        println("::error::ROOTBUILDFAIL " + parts.joinToString(" <- ").replace("\n", " | ").take(900))
    } else {
        println("::notice::TAVRO build succeeded")
    }
}
gradle.taskGraph.whenReady {
    println("::notice::TAVRO task graph ready: " + allTasks.joinToString(",") { it.path }.take(500))
}
