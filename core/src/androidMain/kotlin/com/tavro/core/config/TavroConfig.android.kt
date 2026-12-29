package com.tavro.core.config

import com.tavro.core.BuildConfig

/**
 * Android actual: the generated BuildConfig fields, unchanged. The
 * values still come from the environment / local.properties via
 * `credentialValue` in core/build.gradle.kts; this file only re-exports
 * them behind the common [TavroConfig] surface.
 */
actual object TavroConfig {
    actual val subDlApiKey: String get() = BuildConfig.SUBDL_API_KEY
    actual val traktClientId: String get() = BuildConfig.TRAKT_CLIENT_ID
    actual val traktClientSecret: String get() = BuildConfig.TRAKT_CLIENT_SECRET
    actual val simklClientId: String get() = BuildConfig.SIMKL_CLIENT_ID
    actual val tmdbApiKey: String get() = BuildConfig.TMDB_API_KEY
    actual val tmdbApiBaseUrl: String get() = BuildConfig.TMDB_API_BASE_URL
    actual val freekzKeyToken: String get() = BuildConfig.FREEKZ_KEY_TOKEN
    actual val supabaseUrl: String get() = BuildConfig.SUPABASE_URL
    actual val supabaseAnonKey: String get() = BuildConfig.SUPABASE_ANON_KEY
    actual val googleWebClientId: String get() = BuildConfig.GOOGLE_WEB_CLIENT_ID
    actual val giftReceiptPublicKey: String get() = BuildConfig.GIFT_RECEIPT_PUBLIC_KEY
    actual val giftWorkerBaseUrl: String get() = BuildConfig.GIFT_WORKER_BASE_URL
    actual val staticCatalogBaseUrl: String get() = BuildConfig.STATIC_CATALOG_BASE_URL
    actual val isSideloadBuild: Boolean get() = BuildConfig.IS_SIDELOAD_BUILD
}
