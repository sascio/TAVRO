// CA round19: verbatim move from :core commonMain @ab0f8ce, unwired; rewire deletes :core original.
package com.tavro.core.storage

/**
 * Pure episode-data format pin (Wave 19).
 *
 * One string carries an episode from the details, library and
 * navigation builders to the stream resolvers, and it is persisted
 * as-is in playback history and playlist items: the media id, a
 * colon, the season number, a colon and the episode number
 * ([episodeData]). A movie carries the bare media id in the same
 * field, with no separator at all. An explicit anime marker may
 * appear as the infix [ANIME_INFIX_MARKER] or the prefix
 * [ANIME_PREFIX_MARKER]. Today every one of those facts is a bare
 * literal repeated at ten builder sites in three files and three
 * parser sites, with nothing tying the sides together: a separator
 * or segment-order drift on either side does not error, it silently
 * resolves streams for the wrong season or episode, or for none.
 *
 * This pin is names and format only. Stream resolution, provider
 * and plugin execution, download planning, history and playlist
 * storage and every screen decision stay with their owners; nothing
 * here copies that behaviour, and there is no host or path to copy.
 *
 * Three asymmetries are pinned so they are not flattened silently:
 *
 * - The movie form is the bare media id in the same field
 *   ([MOVIE_FORM_IS_BARE_MEDIA_ID]), so "no separator" is a valid
 *   value, not a malformed episode. Builders that lack a season or
 *   episode default both to one; the details builder writes the
 *   episode's own numbers verbatim.
 * - The parsers disagree on anchoring
 *   ([PARSERS_DISAGREE_FRONT_VS_TAIL_ANCHOR]): one parser reads the
 *   id, season and episode from the front segments, the other two
 *   read the season and episode from the last two segments and
 *   rejoin everything before them as the id. A media id that itself
 *   contains a colon therefore parses differently on each side.
 * - Stripping a known id prefix before parsing is not uniform
 *   ([TMDB_PREFIX_STRIP_NOT_UNIFORM]): two parsers strip it first,
 *   one does not, so the same prefixed value can yield a different
 *   id and season on that side. The prefix list itself already has
 *   one common home and is deliberately not copied here.
 *
 * Nothing is wired to this object yet: the owners keep their current
 * literals and behaviour, zero change. Wiring replaces the literals
 * with these constants when the builders and parsers move to
 * commonMain.
 */
object TavroEpisodeDataFormatPin {

    /** Separator between the id, season and episode segments. */
    const val SEPARATOR: String = ":"

    /** Explicit anime marker inside the value, separators included. */
    const val ANIME_INFIX_MARKER: String = ":anime:"

    /** Explicit anime marker at the start of the value. */
    const val ANIME_PREFIX_MARKER: String = "anime:"

    /** A movie is the bare media id; only episodes carry segments. */
    const val MOVIE_FORM_IS_BARE_MEDIA_ID: Boolean = true

    /** One parser anchors at the front, two anchor at the tail. */
    const val PARSERS_DISAGREE_FRONT_VS_TAIL_ANCHOR: Boolean = true

    /** Two parsers strip a known id prefix first, one does not. */
    const val TMDB_PREFIX_STRIP_NOT_UNIFORM: Boolean = true

    /**
     * The episode form for [mediaId]: the id verbatim (it may itself
     * contain the separator), then the season and episode numbers,
     * exactly as the builders write it.
     */
    fun episodeData(mediaId: String, seasonNumber: Int, episodeNumber: Int): String =
        mediaId + SEPARATOR + seasonNumber + SEPARATOR + episodeNumber

    /**
     * True when [value] is in episode form: at least three segments,
     * a non-blank id part before the last two segments, and integer
     * season and episode segments at the tail, which is the shape
     * the tail-anchored parsers accept. The bare movie form and any
     * value whose tail is not two integers are not episode form.
     */
    fun isWellFormedEpisodeData(value: String): Boolean {
        val segments = value.split(SEPARATOR)
        if (segments.size < 3) return false
        val idPart = segments.dropLast(2).joinToString(SEPARATOR)
        return idPart.isNotBlank() &&
            segments[segments.size - 2].toIntOrNull() != null &&
            segments[segments.size - 1].toIntOrNull() != null
    }

    /**
     * True when [value] carries the explicit anime marker, as an
     * infix or a prefix, exactly as the one parser that checks for
     * it tests today.
     */
    fun hasExplicitAnimeMarker(value: String): Boolean =
        value.contains(ANIME_INFIX_MARKER) || value.startsWith(ANIME_PREFIX_MARKER)

    /**
     * Returns [value] when it is in episode form, refusing anything
     * else. The owners accept any string today; refusing here is a
     * wiring guard so a value no tail-anchored parser can read as
     * an episode fails at the call site instead of silently
     * resolving as a movie, not a behaviour change to the shipped
     * code, which is not wired to this pin yet.
     */
    fun requireWellFormedEpisodeData(value: String): String {
        require(isWellFormedEpisodeData(value)) {
            "Episode data is not in id:season:episode form"
        }
        return value
    }
}
