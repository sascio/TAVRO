// Expert DF round27 settings lane (sascio): head e285e93, PR77 68c7dd0.
// Presence-only seam for IntegrationsSettingsPage (settings last). Key/token
// presence crosses only as booleans: debrid/Gemini API keys, Trakt/Simkl
// access+refresh tokens, OAuth codes/verifiers and the Trakt username never
// enter shared UI (no masked last-4, no @username label). Key editing, OAuth
// connect dialogs and Gemini key setup stay caller-side behind request*
// actions (auth lane); disconnect/sync/toggles are caller callbacks.
// Held GiftModels/StreamModels/entry/DI S6a/secret migration/draft_*
// untouched. Compile UNVERIFIED.
package com.tavro.ui.settings.models

/** Debrid providers (PR77 page options + VM ids, verbatim). */
enum class DebridProvider(val id: String, val label: String, val description: String) {
    REAL_DEBRID("realdebrid", "Real-Debrid", "High-speed multi-hoster & cloud cache"),
    ALL_DEBRID("alldebrid", "AllDebrid", "European premium cloud multi-downloader"),
    TOR_BOX("torbox", "TorBox", "Direct cloud seeding & Usenet caching");

    companion object {
        /** Unknown/blank ids fall back to the VM default provider. */
        fun fromId(id: String?): DebridProvider =
            entries.firstOrNull { it.id == id } ?: REAL_DEBRID
    }
}

/**
 * Caller-resolved integrations state. Defaults mirror PR77
 * IntegrationsSettingsViewModel initial values. [traktConnected] is the
 * caller's presence derivation (token or username present, caller-side);
 * [simklConnected] likewise (token present). Status/error strings are
 * display-only: the caller must not embed tokens or identity in them.
 */
data class IntegrationsPageState(
    val debridEnabled: Boolean = false,
    val activeDebridProvider: DebridProvider = DebridProvider.REAL_DEBRID,
    val hasRealDebridKey: Boolean = false,
    val hasAllDebridKey: Boolean = false,
    val hasTorBoxKey: Boolean = false,
    val simklConnected: Boolean = false,
    val simklScrobbleEnabled: Boolean = false,
    val simklSyncWatchlist: Boolean = true,
    val simklSyncHistory: Boolean = true,
    val simklLastSyncTimestamp: Long = 0L,
    val isSimklSyncing: Boolean = false,
    val isSimklValidating: Boolean = false,
    val simklStatusMessage: String? = null,
    val simklSyncError: String? = null,
    val traktConnected: Boolean = false,
    val traktScrobbleEnabled: Boolean = false,
    val traktSyncWatchlist: Boolean = true,
    val traktSyncPlayback: Boolean = true,
    val traktSyncHistory: Boolean = true,
    val traktSyncLists: Boolean = true,
    val traktLastSyncTimestamp: Long = 0L,
    val isTraktSyncing: Boolean = false,
    val isTraktValidating: Boolean = false,
    val traktStatusMessage: String? = null,
    val traktSyncError: String? = null,
    val hasGeminiKey: Boolean = false,
    /** Display-only model label; the masked key never crosses. */
    val geminiModelLabel: String? = null,
) {
    fun hasKeyFor(provider: DebridProvider): Boolean = when (provider) {
        DebridProvider.REAL_DEBRID -> hasRealDebridKey
        DebridProvider.ALL_DEBRID -> hasAllDebridKey
        DebridProvider.TOR_BOX -> hasTorBoxKey
    }

    val hasActiveDebridKey: Boolean get() = hasKeyFor(activeDebridProvider)
}

/** PR77 showed a masked last-4; presence-only shows configured or not. */
fun integrationsKeyRowSubtitle(hasKey: Boolean): String =
    if (hasKey) "Configured" else "Not configured"

fun geminiKeyRowSubtitle(state: IntegrationsPageState): String =
    if (state.hasGeminiKey) {
        listOfNotNull("Configured", state.geminiModelLabel?.ifBlank { null })
            .joinToString(" \u00b7 ")
    } else {
        "Bring your free Google AI Studio key (stored on-device only)"
    }

/** PR77 formatRelativeSyncTime, clock injected (commonMain has no System). */
fun formatRelativeSyncTime(timestamp: Long, nowMs: Long): String {
    val diff = (nowMs - timestamp).coerceAtLeast(0L)
    val mins = diff / 60_000L
    return when {
        mins < 1L -> "just now"
        mins < 60L -> "$mins min${if (mins == 1L) "" else "s"} ago"
        else -> {
            val hours = mins / 60L
            "$hours hr${if (hours == 1L) "" else "s"} ago"
        }
    }
}

/** PR77 Simkl telemetry derivation, verbatim strings. */
fun simklSyncTelemetry(state: IntegrationsPageState, nowMs: Long): String = when {
    !state.simklConnected ->
        "Automatic episode scrobbling, watchlist sync, and watch history for anime, series, and movies."
    state.isSimklSyncing ->
        state.simklStatusMessage ?: "Syncing watchlist and episode history with Simkl\u2026"
    state.simklLastSyncTimestamp > 0L ->
        "Last synced ${formatRelativeSyncTime(state.simklLastSyncTimestamp, nowMs)} \u2014 Two-way scrobbling and watchlist sync active."
    else -> "Account linked \u2014 Ready to sync watchlist and episode history."
}

/** PR77 Trakt telemetry derivation, verbatim strings. */
fun traktSyncTelemetry(state: IntegrationsPageState, nowMs: Long): String = when {
    !state.traktConnected ->
        "Automatic episode scrobbling, two-way watchlist sync, resume points, watch history, and custom lists."
    state.isTraktSyncing ->
        state.traktStatusMessage ?: "Syncing watchlist, resume points, and history with Trakt\u2026"
    state.traktLastSyncTimestamp > 0L ->
        "Last synced ${formatRelativeSyncTime(state.traktLastSyncTimestamp, nowMs)} \u2014 Resume points and scrobbling active."
    else -> "Ready to sync watchlist, resume points, and watch history."
}

/**
 * Every caller-owned action behind the integrations page. No-op defaults
 * match the landed settings pages; a caller with real integrations state
 * MUST supply these. request* actions open caller-owned secret/auth UI
 * (debrid key editor, Trakt/Simkl OAuth connect, Gemini key setup) so no
 * secret or identity value is typed, shown or returned in shared UI.
 */
data class IntegrationsPageActions(
    val setDebridEnabled: (Boolean) -> Unit = {},
    val setActiveDebridProvider: (DebridProvider) -> Unit = {},
    val requestEditDebridKey: (DebridProvider) -> Unit = {},
    val requestConnectSimkl: () -> Unit = {},
    val syncSimklNow: () -> Unit = {},
    val disconnectSimkl: () -> Unit = {},
    val setSimklScrobble: (Boolean) -> Unit = {},
    val setSimklSyncWatchlist: (Boolean) -> Unit = {},
    val setSimklSyncHistory: (Boolean) -> Unit = {},
    val requestConnectTrakt: () -> Unit = {},
    val syncTraktNow: () -> Unit = {},
    val disconnectTrakt: () -> Unit = {},
    val setTraktScrobble: (Boolean) -> Unit = {},
    val setTraktSyncWatchlist: (Boolean) -> Unit = {},
    val setTraktSyncPlayback: (Boolean) -> Unit = {},
    val setTraktSyncHistory: (Boolean) -> Unit = {},
    val setTraktSyncLists: (Boolean) -> Unit = {},
    val requestManageGeminiKey: () -> Unit = {},
)
