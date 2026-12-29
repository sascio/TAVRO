// TAVRO :shared — Kotlin Multiplatform spike module.
//
// Purpose: prove that TAVRO's pure core logic (models, hero trailer
// selection/policy, fuzzy search matching, search ranking/filters/groups)
// compiles and tests on iOS (iosArm64 + iosSimulatorArm64) without touching
// the Android app. The Android :app/:core modules do not depend on this
// module yet; the files here are copies of the pure originals with the
// java.* usages replaced by common-Kotlin equivalents (see each file).
//
// Toolchain: same Kotlin as the rest of the project (libs.versions.toml),
// no version bump for the spike.

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
}

// CI diagnostics: surface failure causes as GitHub annotations (job logs
// need sign-in; annotations are public). Remove once Phase 1 is green.
println("::notice::TAVRO shared script configuring")
gradle.buildFinished { result ->
    val failure = result.failure
    if (failure != null) {
        var current: Throwable? = failure
        val parts = mutableListOf<String>()
        while (current != null) {
            parts.add(current.javaClass.simpleName + ": " + (current.message ?: ""))
            current = current.cause
        }
        println("::error::BUILDFAIL " + parts.joinToString(" <- ").replace("\n", " | ").take(900))
    }
}

// --- MPVKit (LGPL) fetch -------------------------------------------------
// Downloads the pinned MPVKit LGPL XCFrameworks listed in
// mpvkit-lgpl.properties, verifies each zip against upstream's SPM sha256
// checksum, and normalises the layout under build/mpvkit/:
//   xcframeworks/<Name>.xcframework   (as downloaded)
//   frameworks/iosArm64/*.framework           (symlinks to device slices)
//   frameworks/iosSimulatorArm64/*.framework  (symlinks to simulator slices)
//   headers/mpv/*.h                   (libmpv client headers for cinterop)
// Nothing here is committed; build/ is gitignored. Only the LGPL product's
// targets are listed in the properties file — never add -GPL targets.
val mpvKitDir = layout.buildDirectory.dir("mpvkit")

val fetchMpvKit = tasks.register("fetchMpvKit") {
    description = "Fetch pinned MPVKit LGPL XCFrameworks for the iOS player engine."

    doLast {
      try {
        val manifestFile = project.file("mpvkit-lgpl.properties")
        val root = layout.buildDirectory.dir("mpvkit").get().asFile
        val xcDir = java.io.File(root, "xcframeworks")
        root.deleteRecursively()
        xcDir.mkdirs()

        val names = mutableListOf<String>()
        val urls = mutableListOf<String>()
        val checksums = mutableListOf<String>()
        for (rawLine in manifestFile.readLines()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val name = line.substringBefore('=')
            val rest = line.substringAfter('=')
            val url = rest.substringBefore('|')
            val sha256 = rest.substringAfter('|')
            if (name.contains("GPL") || name == "Libsmbclient") {
                throw org.gradle.api.GradleException("GPL MPVKit targets must never be fetched for TAVRO")
            }
            names.add(name)
            urls.add(url)
            checksums.add(sha256)
        }

        for (index in names.indices) {
            val name = names[index]
            val zip = java.io.File(root, "downloads/" + name + ".xcframework.zip")
            zip.parentFile.mkdirs()
            println("MPVKit: downloading " + name)
            val client = java.net.http.HttpClient.newBuilder()
                .followRedirects(java.net.http.HttpClient.Redirect.ALWAYS)
                .build()
            val request = java.net.http.HttpRequest.newBuilder()
                .uri(java.net.URI(urls[index]))
                .GET()
                .build()
            val response = client.send(
                request,
                java.net.http.HttpResponse.BodyHandlers.ofFile(zip.toPath())
            )
            if (response.statusCode() != 200) {
                throw org.gradle.api.GradleException(
                    "MPVKit download failed for " + name + ": HTTP " + response.statusCode()
                )
            }

            val digest = java.security.MessageDigest.getInstance("SHA-256")
            val zipInput = zip.inputStream()
            val buffer = ByteArray(65536)
            while (true) {
                val read = zipInput.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
            zipInput.close()
            val hex = StringBuilder()
            for (byte in digest.digest()) {
                hex.append(String.format("%02x", byte))
            }
            if (hex.toString() != checksums[index]) {
                throw org.gradle.api.GradleException(
                    "MPVKit checksum mismatch for " + name +
                        ": expected " + checksums[index] + ", got " + hex.toString()
                )
            }

            val unzip = java.util.zip.ZipInputStream(zip.inputStream())
            var entry = unzip.nextEntry
            while (entry != null) {
                val outFile = java.io.File(xcDir, entry.name).normalize()
                if (!outFile.path.startsWith(xcDir.normalize().path)) {
                    throw org.gradle.api.GradleException("Unsafe zip entry in " + name + ": " + entry.name)
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile.mkdirs()
                    val fileOut = outFile.outputStream()
                    unzip.copyTo(fileOut)
                    fileOut.close()
                }
                unzip.closeEntry()
                entry = unzip.nextEntry
            }
            unzip.close()
        }

        var deviceSliceBytes = 0L
        val targetNames = listOf("iosArm64", "iosSimulatorArm64")
        for (targetName in targetNames) {
            val frameworksDir = java.io.File(root, "frameworks/" + targetName)
            frameworksDir.mkdirs()
            for (name in names) {
                val xcframework = java.io.File(xcDir, name + ".xcframework")
                var slice: java.io.File? = null
                val children = xcframework.listFiles()
                if (children != null) {
                    for (child in children) {
                        if (!child.isDirectory) continue
                        if (targetName == "iosSimulatorArm64" &&
                            child.name == "ios-arm64_x86_64-simulator"
                        ) slice = child
                        if (targetName == "iosArm64" && child.name == "ios-arm64") {
                            slice = child
                        }
                    }
                }
                if (slice == null) {
                    throw org.gradle.api.GradleException("No " + targetName + " slice in " + name + ".xcframework")
                }
                var framework: java.io.File? = null
                val sliceChildren = slice.listFiles()
                if (sliceChildren != null) {
                    for (child in sliceChildren) {
                        if (child.isDirectory && child.name.endsWith(".framework")) {
                            framework = child
                        }
                    }
                    if (framework == null) {
                        // Some targets (MoltenVK) ship a static .a instead
                        // of a .framework in each slice.
                        for (child in sliceChildren) {
                            if (child.isFile && child.name.endsWith(".a")) {
                                framework = child
                            }
                        }
                    }
                }
                if (framework == null) {
                    throw org.gradle.api.GradleException(
                        "No .framework or .a in " + name + " slice " + slice.name
                    )
                }
                java.nio.file.Files.createSymbolicLink(
                    java.io.File(frameworksDir, framework.name).toPath(),
                    framework.toPath()
                )
                if (targetName == "iosArm64") {
                    val stack = mutableListOf(framework)
                    while (stack.isNotEmpty()) {
                        val current = stack.removeAt(stack.size - 1)
                        if (current.isFile) {
                            deviceSliceBytes += current.length()
                        } else {
                            val kids = current.listFiles()
                            if (kids != null) {
                                for (kid in kids) stack.add(kid)
                            }
                        }
                    }
                }
            }
        }
        println(
            "MPVKit LGPL: " + names.size + " XCFrameworks fetched; " +
                "device-slice frameworks total " + (deviceSliceBytes / (1024 * 1024)) +
                " MiB (" + deviceSliceBytes + " bytes, before app thinning/embedding)"
        )

        val headersDir = java.io.File(root, "headers/mpv")
        headersDir.mkdirs()
        var clientHeader: java.io.File? = null
        val libmpvDir = java.io.File(xcDir, "Libmpv.xcframework")
        val stack = mutableListOf(libmpvDir)
        while (stack.isNotEmpty()) {
            val current = stack.removeAt(stack.size - 1)
            if (current.isFile && current.name == "client.h" &&
                current.parentFile != null && current.parentFile.name == "mpv"
            ) {
                clientHeader = current
            } else if (current.isDirectory) {
                val kids = current.listFiles()
                if (kids != null) {
                    for (kid in kids) stack.add(kid)
                }
            }
        }
        if (clientHeader == null) {
            throw org.gradle.api.GradleException("mpv/client.h not found in Libmpv.xcframework")
        }
        val headerFiles = clientHeader.parentFile.listFiles()
        if (headerFiles != null) {
            for (header in headerFiles) {
                if (header.isFile && header.name.endsWith(".h")) {
                    header.copyTo(java.io.File(headersDir, header.name), overwrite = true)
                }
            }
        }
        if (!java.io.File(headersDir, "client.h").exists()) {
            throw org.gradle.api.GradleException("mpv/client.h was not staged")
        }
      } catch (e: Throwable) {
        println("::error::FETCHFAIL " + e.javaClass.simpleName + ": " + (e.message ?: ""))
        throw e
      }
    }
}

// Cinterop needs the fetched headers/frameworks; JVM/Android builds don't.
val isMacOsHost = System.getProperty("os.name").lowercase().contains("mac")
tasks.configureEach {
    if (name.startsWith("cinterop")) {
        // Apple cinterop can only run on a Mac host; on Linux (JVM test
        // job) the iOS targets are disabled and these tasks must not run
        // or pull in the MPVKit fetch.
        enabled = isMacOsHost
        if (isMacOsHost) {
            dependsOn(fetchMpvKit)
        }
    }
}

kotlin {
    androidTarget {
        compilations.all {
            kotlinOptions {
                jvmTarget = "17"
            }
        }
    }

    // iOS player engine (Phase 1 linking spike): cinterop against libmpv's
    // C API from the MPVKit LGPL product. The XCFrameworks are fetched into
    // build/mpvkit by the fetchMpvKit task below (pinned URLs + sha256 in
    // mpvkit-lgpl.properties); no binaries are committed to the repo.
    // Never point this at the MPVKit-GPL product.
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        val frameworksDir = mpvKitDir.get().dir("frameworks/${target.name}").asFile.absolutePath
        target.compilations.getByName("main") {
            val libmpv by cinterops.creating {
                defFile(project.file("src/nativeInterop/cinterop/libmpv.def"))
                packageName = "com.tavro.player.mpv"
                compilerOpts("-I${mpvKitDir.get().dir("headers").asFile.absolutePath}")
                extraOpts("-compiler-option", "-F$frameworksDir", "-libraryPath", frameworksDir)
            }
        }
        // Framework search path (+ rpath for dynamic frameworks) for every
        // binary this target links, including the simulator test executable.
        target.binaries.all {
            linkerOpts("-F$frameworksDir", "-L$frameworksDir", "-rpath", frameworksDir)
        }
    }

    // Plain JVM target so common code (including the player API design in
    // com.tavro.player) compiles and tests on the JVM without an Android
    // SDK or a Mac: ./gradlew :shared:jvmTest
    jvm {
        compilations.all {
            kotlinOptions {
                jvmTarget = "17"
            }
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

android {
    namespace = "com.tavro.shared"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
println("::notice::TAVRO shared script configured")

tasks.configureEach {
    if (name == "jvmTest" || name == "compileKotlinIosArm64" || name == "fetchMpvKit") {
        doFirst { println("::notice::TAVRO stage start " + name) }
    }
}
