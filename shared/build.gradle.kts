// TAVRO :shared — Kotlin Multiplatform spike module.
//
// Purpose: prove that TAVRO's pure core logic (models, hero trailer
// selection/policy, fuzzy search matching, search ranking/filters/groups)
// compiles and tests on iOS (iosArm64 + iosSimulatorArm64) without touching
// the Android app. The Android :app/:core modules do not depend on this
// module yet; the files here are copies of the pure originals with the
// java.* usages replaced by common-Kotlin equivalents (see each file).
//
// Integration hand-merge (player #53 + shell #29): static TavroShared
// framework config from kmp/ios-shell-skeleton merged into the player
// engine build file. Static keeps sideload re-signing simple; bundle id
// deliberately differs from the app id (com.tavro.app) — identical nested
// bundle ids are rejected at install time (ITMS-90685 class).
//
// Toolchain: same Kotlin as the rest of the project (libs.versions.toml),
// no version bump for the spike.

import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.ZipInputStream

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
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

    // Bina inputs/outputs ke ye task har gradlew invocation par root delete
    // karke 28 XCFramework dobara download karta hai. Declared outputs se
    // successful fetch up-to-date rahega; properties badle to dobara fetch
    // hoga. Failed fetch up-to-date mark nahi hota.
    inputs.file(project.file("mpvkit-lgpl.properties"))
    outputs.dir(mpvKitDir)

    doLast {
      try {
        val manifestFile = project.file("mpvkit-lgpl.properties")
        val root = layout.buildDirectory.dir("mpvkit").get().asFile
        val xcDir = File(root, "xcframeworks")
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
            val zip = File(root, "downloads/" + name + ".xcframework.zip")
            zip.parentFile.mkdirs()
            println("MPVKit: downloading " + name)
            val client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.ALWAYS)
                .build()
            val request = HttpRequest.newBuilder()
                .uri(URI(urls[index]))
                .GET()
                .build()
            val response = client.send(
                request,
                HttpResponse.BodyHandlers.ofFile(zip.toPath())
            )
            if (response.statusCode() != 200) {
                throw GradleException(
                    "MPVKit download failed for " + name + ": HTTP " + response.statusCode()
                )
            }

            val digest = MessageDigest.getInstance("SHA-256")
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
                hex.append("%02x".format(byte))
            }
            if (hex.toString() != checksums[index]) {
                throw GradleException(
                    "MPVKit checksum mismatch for " + name +
                        ": expected " + checksums[index] + ", got " + hex.toString()
                )
            }

            val unzip = ZipInputStream(zip.inputStream())
            var entry = unzip.nextEntry
            while (entry != null) {
                val outFile = File(xcDir, entry.name).normalize()
                if (!outFile.path.startsWith(xcDir.normalize().path)) {
                    throw GradleException("Unsafe zip entry in " + name + ": " + entry.name)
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
            val frameworksDir = File(root, "frameworks/" + targetName)
            frameworksDir.mkdirs()
            for (name in names) {
                val xcframework = File(xcDir, name + ".xcframework")
                var slice: File? = null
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
                    throw GradleException("No " + targetName + " slice in " + name + ".xcframework")
                }
                var framework: File? = null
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
                    throw GradleException(
                        "No .framework or .a in " + name + " slice " + slice.name
                    )
                }
                Files.createSymbolicLink(
                    File(frameworksDir, framework.name).toPath(),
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

        val headersDir = File(root, "headers/mpv")
        headersDir.mkdirs()
        var clientHeader: File? = null
        val libmpvDir = File(xcDir, "Libmpv.xcframework")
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
            throw GradleException("mpv/client.h not found in Libmpv.xcframework")
        }
        val headerFiles = clientHeader.parentFile.listFiles()
        if (headerFiles != null) {
            for (header in headerFiles) {
                if (header.isFile && header.name.endsWith(".h")) {
                    header.copyTo(File(headersDir, header.name), overwrite = true)
                }
            }
        }
        if (!File(headersDir, "client.h").exists()) {
            throw GradleException("mpv/client.h was not staged")
        }
      } catch (e: Throwable) {
        throw e
      }
    }
}



// Cinterop needs the fetched headers/frameworks; JVM/Android builds don't.
val isMacOsHost = System.getProperty("os.name").lowercase().contains("mac")
tasks.configureEach {
    // Xcode framework embed/link also needs MPVKit fetched first (clean
    // Xcode build otherwise links before headers/frameworks exist).
    if (name == "embedAndSignAppleFrameworkForXcode" ||
        name.startsWith("linkReleaseFrameworkIos") ||
        name.startsWith("linkDebugFrameworkIos")
    ) {
        if (isMacOsHost) {
            dependsOn(fetchMpvKit)
        }
    }
    if (name.startsWith("cinterop")) {
        enabled = isMacOsHost
        if (isMacOsHost) {
            dependsOn(fetchMpvKit)
        }
    }
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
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
        // Shell #29: static framework the SwiftUI shell in iosApp/ embeds
        // via embedAndSignAppleFrameworkForXcode. MPVKit's 27 dynamic
        // frameworks are embedded by the app target separately (LGPL
        // relinkability) — see integration step list / IPA prep Option A.
        target.binaries.framework {
            baseName = "TavroShared"
            isStatic = true
            binaryOption("bundleId", "com.tavro.app.shared")
        }
    }

    // Plain JVM target so common code (including the player API design in
    // com.tavro.player) compiles and tests on the JVM without an Android
    // SDK or a Mac: ./gradlew :shared:jvmTest
    jvm {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(compose.materialIconsExtended)
            implementation(libs.haze.shared)
            // Coil 3 (catalog coil-shared=3.3.0, Kotlin 2.2/CMP-compatible;
            // :app stays on coil=3.5.0): compose in common,
            // network fetcher per platform (OkHttp has no iOS variant).
            implementation(libs.coil.shared.compose)
            // Room KMP build slice (Expert AQ, sascio): same Room 2.8.5
            // :app ships, now in commonMain so the shared entities carry
            // their annotations and KSP generates TavroDatabase per
            // target. sqlite-bundled = BundledSQLiteDriver, chosen over
            // NativeSQLiteDriver (would need -lsqlite3 on the static
            // TavroShared framework link line next to MPVKit) and over
            // AndroidSQLiteDriver (per-device SQLite divergence).
            // Nothing opens a database yet: no builder, no driver set,
            // no DAO accessor; :app AppDatabase stays sole owner of
            // tavro_database until the rewire slice.
            implementation(libs.room.runtime)
            implementation(libs.sqlite.bundled)
            // TavroHttp port (Expert CM, sascio): common Ktor API behind
            // the TavroHttp seam, same catalog pin :core ships (ktor
            // 3.0.3, no bump). Engines per platform below; iOS Darwin
            // already present. Unwired: no caller in :shared yet.
            implementation(libs.ktor.client.core)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            // Room builders slice (Expert AY, sascio): runTest for the
            // in-memory BundledSQLiteDriver DAO round-trips in
            // TavroDatabaseBuilderTest. Catalog pin already exists
            // (coroutines 1.10.2); test-only, no production surface.
            implementation(libs.kotlinx.coroutines.test)
            // TavroHttpTest MockEngine seam tests (Expert CM, sascio);
            // catalog pin already exists, test-only.
            implementation(libs.ktor.client.mock)
        }
        androidMain.dependencies {
            implementation(project(":security"))
            // ThemePlatform.android WindowCompat (androidx.core.view)
            implementation(libs.androidx.core.ktx)
            // PlatformBackHandler android actual: androidx.activity.compose.BackHandler
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.datastore.preferences)
            implementation(libs.coil.shared.network.okhttp)
            // TavroHttp Android actual (Expert CM, sascio): Ktor OkHttp
            // engine + OkHttpClient type for the injected-client seam
            // (createAndroidTavroHttp/asTavroHttp). Plain by default;
            // DohDns not in :shared yet, nothing binds it here.
            implementation(libs.ktor.client.okhttp)
            implementation(libs.okhttp)
            // Android player slice 1 (sascio): Media3 engine, androidMain
            // only. Catalog media3 1.5.0 already exists (same version :app
            // ships; jellyfin ffmpeg pin untouched). No media3-ui (raw
            // TextureView for Haze capture), no ffmpeg decoder (MAIN
            // slice decision), no datasource-okhttp (DefaultHttpDataSource
            // covers headers). HLS/DASH ride along: catalog hero streams
            // can be HLS and DefaultMediaSourceFactory picks their
            // factories up from the classpath.
            implementation(libs.media3.exoplayer)
            implementation(libs.media3.exoplayer.hls)
            implementation(libs.media3.exoplayer.dash)
        }
        // Pure phase/error mapping tests for the Android player slice;
        // no Robolectric. getByName: first androidUnitTest use in
        // :shared, avoids relying on a generated DSL accessor.
        getByName("androidUnitTest").dependencies {
            implementation(kotlin("test"))
        }
        iosMain.dependencies {
            implementation(libs.coil.shared.network.ktor3)
            implementation(libs.ktor.client.darwin)
        }
        jvmMain.dependencies {
            implementation(libs.coil.shared.network.okhttp)
            // TavroHttp JVM actual (Expert CM, sascio): OkHttp engine
            // so the common expect resolves on jvm; plain client.
            implementation(libs.ktor.client.okhttp)
            implementation(libs.okhttp)
        }
    }
}

// Binary compose resources (png/jpg/ttf) are single-sourced from the Android
// app resources instead of duplicated in git. customDirectory replaces the
// default composeResources dir, so this merges the committed resources and
// the binary overlays into a generated dir; CMP wires the task dependency
// itself via directoryProvider (no implicit-dependency on src/).
val generatedCommonMainResources =
    layout.buildDirectory.dir("generated/composeResources/commonMain")

val syncBinaryResourcesForCommonMain by tasks.registering(Copy::class) {
    val appRes = rootProject.file("app/src/main/res")
    from(layout.projectDirectory.dir("src/commonMain/composeResources"))
    from(appRes.resolve("drawable")) {
        include(
            "app_logo.png", "avatar_anime_hero.jpg", "avatar_classic_director.jpg",
            "avatar_cyber_pilot.jpg", "avatar_noir.jpg", "avatar_phantom_warrior.jpg",
            "avatar_retro_cinephile.jpg", "qr_donation.png",
        )
        into("drawable")
    }
    from(appRes.resolve("drawable-nodpi")) {
        include("ic_imdb_logo_badge.png", "ic_simkl_wordmark.png")
        into("drawable")
    }
    from(appRes.resolve("font")) {
        include("*.ttf")
        into("font")
    }
    into(generatedCommonMainResources)
    duplicatesStrategy = org.gradle.api.file.DuplicatesStrategy.FAIL
}

compose.resources {
    publicResClass = true
    packageOfResClass = "tavro.generated.resources"
    customDirectory(
        sourceSetName = "commonMain",
        directoryProvider = syncBinaryResourcesForCommonMain.map {
            generatedCommonMainResources.get()
        },
    )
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

    // Expert EK fix (sascio, head a527239): the three commonTest Room
    // round-trip classes cannot execute on the Android host unit-test
    // task. Two stacked host limitations, neither a code defect:
    // (1) androidUnitTest has no Context and registers none, which is
    //     what threw IllegalStateException x8 via the old
    //     requireContext() in-memory actual (now context-free factory
    //     overload, TavroDatabaseBuilder.android.kt);
    // (2) even with a Context (Robolectric included), BundledSQLiteDriver
    //     loads libsqliteJni.so, which the sqlite-bundled AAR ships only
    //     as Android-ABI slices — a host JVM cannot load them
    //     (UnsatisfiedLinkError: no sqliteJni in java.library.path).
    // The same generated DAOs, driver and SQLite execute on jvmTest and
    // the iOS simulator tests, and the classes still compile for
    // Android; Android runtime proof belongs to an instrumented test.
    // Excluding exactly these three classes here — not skipping them in
    // commonTest — keeps every other target running them unchanged.
    testOptions {
        // Expert EL (sascio): mirror :core unit-test config; android.util.Log
        // stub throws unless default values returned. Test-only.
        unitTests.isReturnDefaultValues = true
        unitTests.all {
            it.filter.excludeTestsMatching("com.tavro.data.local.LibraryStorageRoomActualsTest")
            it.filter.excludeTestsMatching("com.tavro.data.local.LibrarySyncRoomActualsTest")
            it.filter.excludeTestsMatching("com.tavro.data.local.TavroDatabaseBuilderTest")
        }
    }
}

// Room KMP (Expert AQ, sascio): schema export pinned to shared/schemas
// (seed 8.json is a byte copy of :app's exported v8 schema; the first
// build's generated file must diff empty against it, identity hash
// included, or the mismatch is investigated, never re-pinned silently).
// KSP runs per declared target only (android/iosArm64/
// iosSimulatorArm64/jvm); no kspCommonMainMetadata, the generated
// TavroDatabaseConstructor actuals belong to each platform compilation.
room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    add("kspAndroid", libs.room.compiler)
    add("kspIosArm64", libs.room.compiler)
    add("kspIosSimulatorArm64", libs.room.compiler)
    add("kspJvm", libs.room.compiler)
}
