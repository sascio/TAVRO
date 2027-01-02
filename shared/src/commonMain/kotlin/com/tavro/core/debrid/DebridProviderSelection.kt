// Debrid provider selection, secret-free (Expert BS, round 17, sascio).
// Compile UNVERIFIED in staging; exact-head CI is the gate.
//
// BO's named next candidate (downloads/debrid metadata ports), taken
// on the metadata half only: which provider WOULD be effective, given
// only whether a key is present per provider. No key value, account
// credential or token type exists anywhere in this file by
// construction, so secret migration stays held and nothing here can
// bind secret storage; the caller that owns the keys (shipped :app
// PreferencesRepository / SecretStore path) maps its values to the
// presence booleans and keeps the values.
//
// Mirrors shipped logic exactly:
//  - DebridProviderType + fromId verbatim from :core
//    com.tavro.core.debrid.DebridModels (same package on purpose, so
//    the rewire deletes the :core copy in the same change; until then
//    :shared does not depend on :core and nothing is wired).
//  - resolve() mirrors :app DownloadStreamResolver
//    resolveEffectiveDebridCredentials with key values replaced by
//    presence: disabled -> NONE; preferred provider with a key wins;
//    preferred without a key (including preferred NONE) falls back in
//    Real-Debrid -> AllDebrid -> TorBox order; no key anywhere ->
//    NONE. The shipped function additionally returns the key itself;
//    that half deliberately does not port here.
//
// PreferencesState already carries the non-secret inputs
// (debridEnabled, activeDebridProvider); this layer is what a future
// shared settings/downloads surface calls instead of re-deriving the
// fallback order. Nothing wired, :app sole owner meanwhile.
package com.tavro.core.debrid

/** Verbatim from shipped :core DebridModels, display names included. */
enum class DebridProviderType(val displayName: String) {
    NONE("Disabled"),
    REAL_DEBRID("Real-Debrid"),
    ALL_DEBRID("AllDebrid"),
    TORBOX("TorBox");

    companion object {
        fun fromId(id: String?): DebridProviderType {
            return entries.firstOrNull { it.name.equals(id, ignoreCase = true) } ?: NONE
        }
    }
}

/**
 * Whether a usable (non-blank, as shipped checks `isNotBlank`) key is
 * configured per provider. Booleans only: the key values never enter
 * this layer, so a selection result is always safe to log or render.
 */
data class DebridKeyPresence(
    val realDebrid: Boolean = false,
    val allDebrid: Boolean = false,
    val torBox: Boolean = false,
) {
    fun hasKey(provider: DebridProviderType): Boolean = when (provider) {
        DebridProviderType.REAL_DEBRID -> realDebrid
        DebridProviderType.ALL_DEBRID -> allDebrid
        DebridProviderType.TORBOX -> torBox
        DebridProviderType.NONE -> false
    }

    /** Configured providers in shipped fallback order. */
    fun configuredProviders(): List<DebridProviderType> =
        DebridProviderSelection.FALLBACK_ORDER.filter { hasKey(it) }

    val anyConfigured: Boolean get() = realDebrid || allDebrid || torBox
}

/**
 * Effective selection: [enabled] is true exactly when [provider] is a
 * real provider with a key present (shipped `active` rule). Carries
 * no credential, so UI/settings surfaces can hold it freely.
 */
data class DebridSelection(
    val enabled: Boolean,
    val provider: DebridProviderType,
) {
    companion object {
        val DISABLED = DebridSelection(enabled = false, provider = DebridProviderType.NONE)
    }
}

/**
 * Non-secret account metadata for display (premium/expiry/points),
 * mirroring shipped DebridAccountInfo minus username: account
 * identifiers stay with the credential-owning layer, same rule as
 * key values. [provider] is typed here where shipped is a raw String.
 */
data class DebridAccountMetadata(
    val provider: DebridProviderType,
    val isPremium: Boolean = false,
    val expirationDate: String? = null,
    val points: Long = 0L,
)

object DebridProviderSelection {

    /** Shipped fallback order when the preferred provider has no key. */
    val FALLBACK_ORDER: List<DebridProviderType> = listOf(
        DebridProviderType.REAL_DEBRID,
        DebridProviderType.ALL_DEBRID,
        DebridProviderType.TORBOX,
    )

    /**
     * resolveEffectiveDebridCredentials, presence-only. Note the
     * shipped quirk this preserves: preferred NONE with keys present
     * still falls back to the first configured provider (the shipped
     * key for NONE is ""), it does not mean "explicitly off" — only
     * [debridEnabled] = false turns debrid off.
     */
    fun resolve(
        debridEnabled: Boolean,
        activeProviderId: String?,
        presence: DebridKeyPresence,
    ): DebridSelection {
        if (!debridEnabled) return DebridSelection.DISABLED
        val preferred = DebridProviderType.fromId(activeProviderId)
        val provider = if (presence.hasKey(preferred)) {
            preferred
        } else {
            FALLBACK_ORDER.firstOrNull { presence.hasKey(it) }
                ?: DebridProviderType.NONE
        }
        val active = provider != DebridProviderType.NONE && presence.hasKey(provider)
        return if (active) {
            DebridSelection(enabled = true, provider = provider)
        } else {
            DebridSelection.DISABLED
        }
    }

    /**
     * True when turning debrid on would select [provider] (preferred
     * or via fallback) — settings UI hint without touching keys.
     */
    fun wouldSelect(
        activeProviderId: String?,
        presence: DebridKeyPresence,
        provider: DebridProviderType,
    ): Boolean = resolve(
        debridEnabled = true,
        activeProviderId = activeProviderId,
        presence = presence,
    ).provider == provider
}
