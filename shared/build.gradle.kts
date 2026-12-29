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

val fetchMpvKit = tasks.register("fetchMpvKit") {
    description = "Fetch pinned MPVKit LGPL XCFrameworks for the iOS player engine."
    val manifestFile = project.file("mpvkit-lgpl.properties")

    doLast {
        val root = mpvKitDir.get().asFile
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
                throw GradleException("GPL MPVKit targets must never be fetched for TAVRO")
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
            val input = java.net.URI(urls[index]).toURL().openStream()
            val output = zip.outputStream()
            input.copyTo(output)
            output.close()
            input.close()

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
                throw GradleException(
                    "MPVKit checksum mismatch for " + name +
                        ": expected " + checksums[index] + ", got " + hex.toString()
                )
            }

        }

        println("MPVKit download+checksum done")
    }

}

// Cinterop needs the fetched headers/frameworks; JVM/Android builds don't.
tasks.configureEach {
    if (name.startsWith("cinterop")) {
        dependsOn(fetchMpvKit)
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
                extraOpts("-compiler-option", "-F$frameworksDir")
            }
        }
        // Framework search path (+ rpath for dynamic frameworks) for every
        // binary this target links, including the simulator test executable.
        target.binaries.all {
            linkerOpts("-F$frameworksDir", "-rpath", frameworksDir)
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
