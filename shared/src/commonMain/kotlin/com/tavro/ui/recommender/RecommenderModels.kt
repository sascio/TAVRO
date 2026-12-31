// Expert EP round34 recommender models lane (sascio, 2026-12-31).
// Head a09eec4 (PR #40 kmp/shared-integration, draft); board +
// expert-dz-discover/REPORT.md plain-read, local tree plain-read only
// (no fetch/checkout/build). Compile UNVERIFIED. UNWIRED: no caller,
// screen, ViewModel, repository, DI (S6a held) or entry install
// (held) binds these yet; GiftModels/StreamModels/draft_* untouched.
//
// Safest slice per DZ census remainder order (models port first):
// shipped app data/recommender/GeminiModels.kt mood/filter/seed
// models + RecommenderViewModel pure state transitions, verbatim
// values/defaults/rules. CommonMain-safe transforms only:
// @Immutable dropped (landed-models precedent), Android
// @StringRes labelRes dropped — `label` kept verbatim and any
// localised label stays caller-resolved from landed
// recommender_* strings. Package moves data.recommender ->
// ui.recommender beside landed OrganicNoise + DZ
// DiscoverSlotAssembly; caller import rebind at wiring time.
//
// SECRET BOUNDARY: no Gemini key, vault, model catalog, client,
// repository or raw payload is bound or referenced here. Key
// presence crosses ONLY as the caller-supplied boolean in
// [RecommenderKeyPresence] (landed IntegrationsSettingsModels
// precedent: hasGeminiKey). Excluded deliberately:
// GeminiModelOption/GeminiVaultSnapshot (key/catalog-adjacent),
// CuratedPick/SeedEnrichedContext (MediaItem-bound, later slice),
// GeminiRaw* payload + KeyVerificationResult (client-bound).
package com.tavro.ui.recommender

import com.tavro.core.model.MediaType

enum class RecommenderSeason(val id: String, val label: String) {
    SAKURA("sakura", "Sakura"),
    WINTER("winter", "Winter");

    companion object {
        fun fromId(raw: String?): RecommenderSeason =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: SAKURA
    }
}

/**
 * Key presence ONLY. The caller (vault owner, secret-adjacent,
 * unlanded) supplies the boolean; the key itself, a masked form,
 * model ids and sync state never cross into commonMain here.
 */
data class RecommenderKeyPresence(
    val hasGeminiKey: Boolean = false,
) {
    /** Shipped gate parity: curate proceeds only with a key present. */
    val canCurate: Boolean get() = hasGeminiKey
}

enum class MediaFormatFilter(
    val label: String,
    val promptHint: String,
) {
    ALL("All", "a balanced mix of movies and series"),
    MOVIES("Movies", "feature films only (no TV series)"),
    SERIES("Series", "TV series or limited series only (no movies)"),
    ANIME("Anime", "anime movies or anime series only"),
}

enum class EraFilter(
    val label: String,
    val promptHint: String,
) {
    ANY("Any era", "any release year"),
    FRESH("2020s", "released in 2020 or newer"),
    MODERN("2010s", "released between 2010 and 2019"),
    NOSTALGIC("90s–00s", "released between 1990 and 2009"),
    CLASSIC("Classic", "released before 1990"),
}

enum class RuntimeFilter(
    val label: String,
    val promptHint: String,
) {
    ANY("Any length", "any runtime"),
    QUICK("Short", "under 100 minutes or short-episode series"),
    FEATURE("Standard", "around 100 to 140 minutes or tight seasons"),
    EPIC("Long", "over 140 minutes or deep multi-season sagas"),
}

enum class RefinementShift(val label: String, val promptInstruction: String) {
    DARKER("Darker", "Shift darker, more atmospheric, tense, and emotionally raw."),
    WARMER("Lighter", "Shift warmer, lighter, more uplifting, and humane."),
    DEEPER_CUTS("Hidden gems", "Go off the beaten path — overlooked international, indie, or cult gems."),
    FRESH_WAVE("Try again", "Keep the exact same mood, but give completely fresh, different titles."),
}

data class SeedMediaItem(
    val id: String,
    val title: String,
    val year: Int? = null,
    val type: MediaType = MediaType.MOVIE,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val rating: String? = null,
    val sourceHint: String? = null,
)

data class TasteTitle(
    val mediaId: String,
    val title: String,
    val year: Int? = null,
    val mediaType: String = "MOVIE",
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val isCompleted: Boolean = false,
)

data class UserTasteProfile(
    val recentWatched: List<TasteTitle> = emptyList(),
    val completedTitles: List<TasteTitle> = emptyList(),
    val savedWatchlist: List<TasteTitle> = emptyList(),
    val watchedNormalizedTitles: Set<String> = emptySet(),
    val watchedTmdbIds: Set<String> = emptySet(),
) {
    val totalHistorySignals: Int
        get() = recentWatched.size + completedTitles.size + savedWatchlist.size

    val quickSeedSuggestions: List<SeedMediaItem>
        get() {
            val seen = HashSet<String>()
            val combined = completedTitles + recentWatched + savedWatchlist
            val result = ArrayList<SeedMediaItem>(12)
            for (entry in combined) {
                val clean = entry.title.trim()
                if (clean.isBlank()) continue
                if (!seen.add(clean.lowercase())) continue
                val type = when {
                    entry.mediaType.equals("ANIME", ignoreCase = true) -> MediaType.ANIME
                    entry.mediaType.contains("TV", ignoreCase = true) -> MediaType.TV_SERIES
                    else -> MediaType.MOVIE
                }
                result.add(
                    SeedMediaItem(
                        id = entry.mediaId,
                        title = clean,
                        year = entry.year,
                        type = type,
                        posterUrl = entry.posterUrl,
                        backdropUrl = entry.backdropUrl,
                        sourceHint = if (entry.isCompleted) "Watched" else "Watchlist",
                    ),
                )
                if (result.size >= 12) break
            }
            return result
        }
}

data class RecommenderMoodState(
    /** 0f = Dark & tense, 1f = Light & warm */
    val warmth: Float = 0.45f,
    /** 0f = Slow & atmospheric, 1f = Fast & gripping */
    val pace: Float = 0.48f,
    /** True once the user intentionally sculpts the 2D mood pad (prevents default center from overriding seeds). */
    val moodFieldTouched: Boolean = false,
    /** 0f = Grounded, 1f = Mind-bending */
    val mindBend: Float = 0.35f,
    /** 0f = Popular classics, 1f = Hidden gems */
    val discoveryDepth: Float = 0.45f,
    val format: MediaFormatFilter = MediaFormatFilter.ALL,
    val era: EraFilter = EraFilter.ANY,
    val runtime: RuntimeFilter = RuntimeFilter.ANY,
    val seeds: List<SeedMediaItem> = emptyList(),
    val whisperPrompt: String = "",
    val blendWatchHistory: Boolean = true,
    val excludeAlreadyWatched: Boolean = true,
) {
    val activeFilterCount: Int
        get() {
            var count = 0
            if (format != MediaFormatFilter.ALL) count++
            if (era != EraFilter.ANY) count++
            if (runtime != RuntimeFilter.ANY) count++
            if (mindBend > 0.65f || mindBend < 0.15f) count++
            if (discoveryDepth > 0.68f || discoveryDepth < 0.18f) count++
            return count
        }
}

/** Shipped stage enum; DZ DiscoverStage mirrors it until wiring. */
enum class RecommenderStage {
    COMPOSER,
    LOADING,
    RESULTS,
    ERROR,
}

// ---- Pure transitions: shipped RecommenderViewModel rules verbatim,
// ---- StateFlow/update shell dropped; caller owns state holding.

fun RecommenderMoodState.withMoodField(warmth: Float, pace: Float): RecommenderMoodState =
    copy(
        warmth = warmth.coerceIn(0f, 1f),
        pace = pace.coerceIn(0f, 1f),
        moodFieldTouched = true,
    )

fun RecommenderMoodState.withMindBend(value: Float): RecommenderMoodState =
    copy(mindBend = value.coerceIn(0f, 1f))

fun RecommenderMoodState.withDiscoveryDepth(value: Float): RecommenderMoodState =
    copy(discoveryDepth = value.coerceIn(0f, 1f))

fun RecommenderMoodState.withWhisperPrompt(text: String): RecommenderMoodState =
    copy(whisperPrompt = text.take(160))

/** Shipped resetFilters: filters + sliders only; mood/seeds/whisper kept. */
fun RecommenderMoodState.withFiltersReset(): RecommenderMoodState =
    copy(
        format = MediaFormatFilter.ALL,
        era = EraFilter.ANY,
        runtime = RuntimeFilter.ANY,
        mindBend = 0.35f,
        discoveryDepth = 0.45f,
    )

/** Shipped addSeed: dedupe by id or trimmed-lowercase title, cap last 3. */
fun RecommenderMoodState.withSeedAdded(seed: SeedMediaItem): RecommenderMoodState {
    val cleanTitle = seed.title.trim().lowercase()
    if (seeds.any { it.id == seed.id || it.title.trim().lowercase() == cleanTitle }) {
        return this
    }
    return copy(seeds = (seeds + seed).takeLast(3))
}

fun RecommenderMoodState.withSeedRemoved(seedId: String): RecommenderMoodState =
    copy(seeds = seeds.filterNot { it.id == seedId })

/** Shipped applyRefinementNudgeToMood, verbatim deltas/clamps. */
fun RecommenderMoodState.withRefinementNudge(shift: RefinementShift): RecommenderMoodState =
    when (shift) {
        RefinementShift.DARKER ->
            copy(warmth = (warmth - 0.25f).coerceIn(0f, 1f), moodFieldTouched = true)
        RefinementShift.WARMER ->
            copy(warmth = (warmth + 0.25f).coerceIn(0f, 1f), moodFieldTouched = true)
        RefinementShift.DEEPER_CUTS ->
            copy(discoveryDepth = (discoveryDepth + 0.28f).coerceIn(0f, 1f))
        RefinementShift.FRESH_WAVE -> this
    }

/**
 * Shipped seed-search gate (onSeedQueryChange): trimmed query under
 * 2 chars means no search. Debounce/repository stay caller-side.
 */
fun seedSearchQueryOrNull(query: String): String? =
    query.trim().takeIf { it.length >= 2 }
