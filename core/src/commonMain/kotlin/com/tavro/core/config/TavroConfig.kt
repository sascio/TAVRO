package com.tavro.core.config

/**
 * Build-time configuration seam (Networking Wave 2).
 *
 * Common code cannot see Android's generated `BuildConfig`, which was
 * the blocker keeping BuildConfig-reading clients (Trakt, Simkl, SubDl,
 * and later Supabase/TmdbBridge/HostFunctions) out of commonMain. This
 * expect object is the single common surface for those values; each
 * platform supplies an actual:
 *
 * - Android: delegates to the generated `BuildConfig` fields, which
 *   `core/build.gradle.kts` fills from the environment (CI secrets) or
 *   the git-ignored `local.properties`, with empty defaults. Values are
 *   therefore exactly what the shipped app already reads.
 * - iOS: empty defaults (plus the public TMDB base URL default) until
 *   the build generates an actual from the same environment /
 *   local.properties source into a build directory — generated, never
 *   committed, so no credential value ever lands in the repository.
 *   An empty value disables the corresponding feature, matching the
 *   blank-default behaviour on Android.
 *
 * Field set mirrors every `buildConfigField` in `core/build.gradle.kts`
 * one for one. Adding a field means: gradle field + expect + both
 * actuals, in the same change.
 */
expect object TavroConfig {
    val subDlApiKey: String
    val traktClientId: String
    val traktClientSecret: String
    val simklClientId: String
    val tmdbApiKey: String
    val tmdbApiBaseUrl: String
    val freekzKeyToken: String
    val supabaseUrl: String
    val supabaseAnonKey: String
    val googleWebClientId: String
    val giftReceiptPublicKey: String
    val giftWorkerBaseUrl: String
    val staticCatalogBaseUrl: String
    val isSideloadBuild: Boolean
}
