// TAVRO expert AH round8 (sascio): details layout-style enums, base 973d080.
// Verbatim from app PreferencesRepository.kt (MediaDetailsLayoutStyle incl.
// legacy id aliases centered_cinema/glass_rail/poster_lockup + MONOGRAPH
// default; EpisodeLayoutStyle + HORIZONTAL default). com.tavro.core package
// per GlassStyle/SectionLabelStyle precedent in PreferencesApi.kt; PR77
// callers rebind data.preferences -> com.tavro.core at their landing.
// Unlocks MediaDetailsLayoutPresets/Appearance partial (rememberPosterTint
// still held). Compile UNVERIFIED; lead push + CI gate.
package com.tavro.core

enum class MediaDetailsLayoutStyle(
    val id: String,
    val label: String,
    val description: String
) {
    CLASSIC("classic", "Classic", "Current title header, metadata chips, and 5 action tiles"),
    MONOGRAPH("monograph", "Monograph", "Centered editorial serif rhythm with open ghost actions"),
    POSTER_LEDGER("poster_ledger", "Poster", "Flush 2:3 key art beside the title with a quiet utility strip"),
    SCREENING_ROOM("screening_room", "Screening", "Synopsis hook above Play with tonal Save and bare utility row"),
    KEY_ART_STAGE("key_art_stage", "Key-Art", "Poster hero that transitions to backdrop for trailers, plus 3-fact credits");

    companion object {
        fun fromId(id: String?): MediaDetailsLayoutStyle = when (id) {
            "centered_cinema" -> MONOGRAPH
            "poster_lockup" -> POSTER_LEDGER
            "glass_rail" -> SCREENING_ROOM
            else -> entries.firstOrNull { it.id == id } ?: MONOGRAPH
        }
    }
}

enum class EpisodeLayoutStyle(
    val id: String,
    val label: String,
    val description: String
) {
    HORIZONTAL("horizontal", "Horizontal", "Wide cards with liquid inline See all transition"),
    VERTICAL("vertical", "Vertical", "Classic stacked episode rows with descriptions");

    companion object {
        fun fromId(id: String?): EpisodeLayoutStyle =
            entries.firstOrNull { it.id == id } ?: HORIZONTAL
    }
}
