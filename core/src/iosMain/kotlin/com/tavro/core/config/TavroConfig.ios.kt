package com.tavro.core.config

/**
 * iOS actual: blank defaults, matching the Android defaults when no
 * credential is configured (the feature that needs the value stays
 * disabled). The two non-blank values are the public defaults from
 * core/build.gradle.kts: the official TMDB API base URL and the
 * sideload-build flag.
 *
 * Real values must NOT be committed here. The IPA build will generate
 * this actual from the same source Android uses (environment secrets /
 * git-ignored local.properties) into a build directory, replacing this
 * file at build time — that generation step lands with the iOS app
 * wiring, and until then credential-backed features are simply off on
 * iOS rather than shipping with baked-in values.
 */
actual object TavroConfig {
    actual val subDlApiKey: String = ""
    actual val traktClientId: String = ""
    actual val traktClientSecret: String = ""
    actual val simklClientId: String = ""
    actual val tmdbApiKey: String = ""
    actual val tmdbApiBaseUrl: String = "https://api.themoviedb.org/3"
    actual val freekzKeyToken: String = ""
    actual val supabaseUrl: String = ""
    actual val supabaseAnonKey: String = ""
    actual val googleWebClientId: String = ""
    actual val giftReceiptPublicKey: String = ""
    actual val giftWorkerBaseUrl: String = ""
    actual val staticCatalogBaseUrl: String = ""
    actual val isSideloadBuild: Boolean = true
}
