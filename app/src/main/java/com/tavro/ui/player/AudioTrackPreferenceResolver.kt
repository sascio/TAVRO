package com.tavro.ui.player

import com.tavro.core.util.LanguageMatching

/**
 * Pure decision logic for automatic audio-track selection from the
 * Preferred Audio Language setting — the audio-side counterpart of
 * [PlayerViewModel.resolveSubtitleModeSelection].
 *
 * Documented fallback (deterministic, never a random language):
 * 1. No preference configured (blank) → null: keep the player's current /
 *    source-default track untouched.
 * 2. Preference configured → best matching non-auto track (exact match beats
 *    primary-subtag match; ISO 639-1/2/B/T and regional variants normalized
 *    via [LanguageMatching]).
 * 3. Preference configured but no track matches → null: keep the current /
 *    source-default track; never switch to an unrelated language. The user can
 *    always pick manually, and a session manual pick (userPreferredAudioLanguage)
 *    takes precedence over the persisted preference — applied by the caller
 *    before invoking this resolver.
 */
internal object AudioTrackPreferenceResolver {

    /**
     * @param preferredLanguage effective preference: session manual override if
     *   present, otherwise the persisted Preferred Audio Language code.
     * @param detectedAudio tracks detected for the current source (auto +
     *   manual entries); auto entries are never chosen here.
     * @return the track to auto-select, or null to keep the current selection.
     */
    fun resolve(
        preferredLanguage: String?,
        detectedAudio: List<AudioTrackOption>,
    ): AudioTrackOption? {
        if (preferredLanguage.isNullOrBlank()) return null
        val eligible = detectedAudio.filter { !it.isAuto }
        if (eligible.isEmpty()) return null
        val bestIdx = LanguageMatching.bestIndex(
            preferredLanguage,
            eligible.map { it.language ?: it.isoCode },
        )
        return if (bestIdx >= 0) eligible[bestIdx] else null
    }
}
