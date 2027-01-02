// TAVRO secrets Slice B (LOCAL staging, sascio). Key NAMES only, no values.
// Canonical SecretStore keys = existing Android key strings where one exists
// (migration identity, see SECRET-KEYS.md for source file:line per key).
package com.tavro.core

object SecretKeys {
    // Debrid API keys — plain DataStore tavro_settings today (migrate).
    const val REAL_DEBRID_API_KEY = "real_debrid_api_key"
    const val ALL_DEBRID_API_KEY = "all_debrid_api_key"
    const val TORBOX_API_KEY = "torbox_api_key"

    // Trakt / Simkl OAuth — plain DataStore tavro_settings today (migrate).
    // NOTE: no simkl_refresh_token exists in core; do not invent one.
    const val TRAKT_ACCESS_TOKEN = "trakt_access_token"
    const val TRAKT_REFRESH_TOKEN = "trakt_refresh_token"
    const val TRAKT_CODE_VERIFIER = "trakt_code_verifier"
    const val SIMKL_ACCESS_TOKEN = "simkl_access_token"
    const val SIMKL_CODE_VERIFIER = "simkl_code_verifier"

    // Pending OAuth handshake — legacy SharedPrefs trakt_auth_prefs /
    // simkl_auth_prefs BOTH use bare "pending_code_verifier"/"pending_state";
    // canonical keys are namespaced to avoid collision in one store.
    const val TRAKT_PENDING_CODE_VERIFIER = "trakt_pending_code_verifier"
    const val TRAKT_PENDING_STATE = "trakt_pending_state"
    const val SIMKL_PENDING_CODE_VERIFIER = "simkl_pending_code_verifier"
    const val SIMKL_PENDING_STATE = "simkl_pending_state"

    // Supabase session — already Keystore-encrypted (v1. blob) in
    // tavro_settings on Android; Keychain on iOS. Android migration moves
    // the blob verbatim (same key alias), never decrypt+re-encrypt, and
    // only after every reader is rewired (see MIGRATION.md).
    const val SUPABASE_ACCESS_TOKEN = "supabase_access_token"
    const val SUPABASE_REFRESH_TOKEN = "supabase_refresh_token"

    // Gemini BYOK key — Android stays in its own encrypted vault
    // (tavro_ai_vault, alias tavro_gemini_byok_aes_v1; DO NOT migrate).
    // This canonical key is for iOS Keychain + common binding only.
    const val GEMINI_API_KEY = "gemini_api_key"

    /** Keys whose Android legacy value is plaintext and must migrate. */
    val ANDROID_PLAINTEXT_LEGACY: List<String> = listOf(
        REAL_DEBRID_API_KEY, ALL_DEBRID_API_KEY, TORBOX_API_KEY,
        TRAKT_ACCESS_TOKEN, TRAKT_REFRESH_TOKEN, TRAKT_CODE_VERIFIER,
        SIMKL_ACCESS_TOKEN, SIMKL_CODE_VERIFIER,
        TRAKT_PENDING_CODE_VERIFIER, TRAKT_PENDING_STATE,
        SIMKL_PENDING_CODE_VERIFIER, SIMKL_PENDING_STATE,
    )

    /** Keys whose Android legacy value is already a v1. encrypted blob. */
    val ANDROID_ENCRYPTED_LEGACY: List<String> = listOf(
        SUPABASE_ACCESS_TOKEN, SUPABASE_REFRESH_TOKEN,
    )
    // Deliberately absent: sync_token_<service> (SyncImpl draft invention —
    // map to TRAKT_/SIMKL_/SUPABASE_ keys at bind, never ship both),
    // tavro_session/launch_session_index (non-secret counter),
    // pin/pinHash (profile store), download headersJson (Download slice).
}
