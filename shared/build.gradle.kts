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

val fetchMpvKit by tasks.registering {
    description = "Fetch pinned MPVKit LGPL XCFrameworks for the iOS player engine."
    val manifest = project.file("mpvkit-lgpl.properties")
    inputs.file(manifest)
    outputs.dir(mpvKitDir)

    doLast {
        val root = mpvKitDir.get().asFile
        val xcDir = root.resolve("xcframeworks")
        root.deleteRecursively()
        xcDir.mkdirs()

        val entries = manifest.readLines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .map { line ->
                val name = line.substringBefore('=')
                val (url, sha256) = line.substringAfter('=').split('|')
                Triple(name, url, sha256)
            }
        check(entries.none { it.first.contains("GPL") || it.first == "Libsmbclient" }) {
            "GPL MPVKit targets must never be fetched for TAVRO"
        }

        fun sha256Hex(file: java.io.File): String {
            val digest = java.security.MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        for ((name, url, expectedSha256) in entries) {
            val zip = root.resolve("downloads/$name.xcframework.zip")
            zip.parentFile.mkdirs()
            logger.lifecycle("MPVKit: downloading $name")
            java.net.URI(url).toURL().openStream().use { input ->
                zip.outputStream().use { output -> input.copyTo(output) }
            }
            val actualSha256 = sha256Hex(zip)
            check(actualSha256 == expectedSha256) {
                "MPVKit checksum mismatch for $name: expected $expectedSha256, got $actualSha256"
            }
            java.util.zip.ZipInputStream(zip.inputStream()).use { zipIn ->
                var entry = zipIn.nextEntry
                while (entry != null) {
                    val outFile = xcDir.resolve(entry.name).normalize()
                    check(outFile.path.startsWith(xcDir.normalize().path)) {
                        "Unsafe zip entry in $name: ${entry.name}"
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile.mkdirs()
                        outFile.outputStream().use { output -> zipIn.copyTo(output) }
                    }
                    zipIn.closeEntry()
                    entry = zipIn.nextEntry
                }
            }
        }

        // Normalise per-target framework dirs via symlinks to the right slice.
        val sliceByTarget = mapOf(
            "iosArm64" to { dir: java.io.File ->
                dir.name.startsWith("ios-") && !dir.name.contains("simulator")
            },
            "iosSimulatorArm64" to { dir: java.io.File ->
                dir.name.startsWith("ios-") && dir.name.contains("simulator")
            },
        )
        var deviceSliceBytes = 0L
        for ((targetName, sliceMatches) in sliceByTarget) {
            val frameworksDir = root.resolve("frameworks/$targetName")
            frameworksDir.mkdirs()
            for ((name, _, _) in entries) {
                val xcframework = xcDir.resolve("$name.xcframework")
                val slice = xcframework.listFiles()
                    ?.firstOrNull { it.isDirectory && sliceMatches(it) }
                    ?: error("No $targetName slice in $name.xcframework: " +
                        xcframework.listFiles()?.joinToString { it.name })
                val framework = slice.listFiles()
                    ?.firstOrNull { it.isDirectory && it.name.endsWith(".framework") }
                    ?: error("No .framework in $name slice ${slice.name}")
                java.nio.file.Files.createSymbolicLink(
                    frameworksDir.resolve(framework.name).toPath(),
                    framework.toPath(),
                )
                if (targetName == "iosArm64") {
                    deviceSliceBytes += framework.walkTopDown()
                        .filter { it.isFile }
                        .sumOf { it.length() }
                }
            }
        }
        logger.lifecycle(
            "MPVKit LGPL: ${entries.size} XCFrameworks fetched; " +
                "device-slice frameworks total ${deviceSliceBytes / (1024 * 1024)} MiB " +
                "($deviceSliceBytes bytes, before app thinning/embedding)",
        )

        // libmpv headers for cinterop: headers/mpv/client.h (+ render API).
        val headersDir = root.resolve("headers/mpv")
        headersDir.mkdirs()
        val clientHeader = xcDir.resolve("Libmpv.xcframework").walkTopDown()
            .firstOrNull { it.isFile && it.name == "client.h" && it.parentFile.name == "mpv" }
            ?: error("mpv/client.h not found in Libmpv.xcframework")
        clientHeader.parentFile.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".h") }
            ?.forEach { header -> header.copyTo(headersDir.resolve(header.name), overwrite = true) }
        check(headersDir.resolve("client.h").exists()) { "mpv/client.h was not staged" }
    }
}

// Cinterop needs the fetched headers/frameworks; JVM/Android builds don't.
tasks.matching { it.name.startsWith("cinterop") }.configureEach {
    dependsOn(fetchMpvKit)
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
        target.compilations.getByName("main").cinterops.create("libmpv") {
            defFile(project.file("src/nativeInterop/cinterop/libmpv.def"))
            packageName("com.tavro.player.mpv")
            compilerOpts("-I${mpvKitDir.get().dir("headers").asFile.absolutePath}")
            extraOpts("-compiler-option", "-F$frameworksDir")
        }
        // Framework search path (+ rpath for dynamic frameworks) for every
        // binary this target links, including the simulator test executable.
        target.binaries.all {
            linkerOpts("-F$frameworksDir", "-rpath", frameworksDir)
        }
        target.compilations.configureEach {
            kotlinOptions.freeCompilerArgs += listOf(
                "-linker-option", "-F$frameworksDir",
                "-linker-option", "-rpath",
                "-linker-option", frameworksDir,
            )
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
