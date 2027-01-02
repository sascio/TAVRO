// CE round20: verbatim move from :core commonMain/commonTest (zero-import/kotlin-test) @84cce23, unwired.
package com.tavro.core.network

/**
 * Pure AniSkip wire-format pin (Wave 16).
 *
 * The Wave 1 networking slice moved this client's transport onto the
 * [TavroHttp] seam, but the client itself still lives in androidMain
 * (title cleaning, an in-memory id cache and a synchronized singleton
 * are still platform-shaped there). The iOS slice that brings skip
 * intro/outro to basic play therefore had no single place to read the
 * exact request shape from: two relative paths, their query parameter
 * names and order, the two segment type ids, and the response field
 * names the parser reads. A renamed parameter or type id fails
 * silently — no skip segment, no error the user can act on.
 *
 * This pin is names and format only. The service hosts stay with the
 * owner file and are deliberately not copied here, so there is no
 * second host list to drift and no host surface is widened by this
 * pin. Title cleaning, the id cache, the intro/outro mapping, the
 * skip UI and every playback decision also stay with their owners;
 * nothing here copies that behaviour.
 *
 * Two asymmetries are pinned so they are not flattened silently:
 *
 * - The skip-times lookup is by numeric id and sends no title text,
 *   while the title-search fallback sends cleaned title text to the
 *   search service ([TITLE_SEARCH_SENDS_TITLE_TEXT]). That split is a
 *   privacy boundary: a security or privacy change to what leaves the
 *   device wins over this pin, and the pin must never be used to
 *   widen what is sent.
 * - Neither request carries an auth header or an api key today
 *   ([SENDS_NO_AUTH_OR_KEY]). Adding one is a deliberate change with
 *   its own review, not a wiring detail.
 *
 * Nothing is wired to this object yet: the owner keeps its current
 * literals and behaviour, zero change. Wiring replaces the literals
 * with these constants and builders when the client moves to
 * commonMain.
 */
object TavroAniSkipWirePin {

    /** Relative skip-times path, before the numeric ids. Host stays with the owner. */
    const val SKIP_TIMES_PATH: String = "v2/skip-times"

    /** Relative title-search path. Host stays with the owner. */
    const val TITLE_SEARCH_PATH: String = "v4/anime"

    /** Repeated query parameter carrying one segment type id per occurrence. */
    const val TYPE_PARAM: String = "types"

    /** Query parameter carrying the episode-length hint, sent as zero today. */
    const val EPISODE_LENGTH_PARAM: String = "episodeLength"

    /** Query parameter carrying the already-encoded cleaned title text. */
    const val QUERY_PARAM: String = "q"

    /** Query parameter capping the title search to its first match. */
    const val LIMIT_PARAM: String = "limit"

    /** Opening segment type id, requested first. */
    const val OPENING_TYPE: String = "op"

    /** Ending segment type id, requested second. */
    const val ENDING_TYPE: String = "ed"

    /** Every requested segment type id, in request order. */
    val allTypes: List<String> = listOf(OPENING_TYPE, ENDING_TYPE)

    /** Episode-length hint value sent today: zero, never the real length. */
    const val EPISODE_LENGTH_QUERY_VALUE: Int = 0

    /** Title-search result cap sent today: first match only. */
    const val TITLE_SEARCH_LIMIT: Int = 1

    /** Skip-times query parameter names, in wire order, repeats included. */
    val skipTimesQueryParams: List<String> =
        listOf(TYPE_PARAM, TYPE_PARAM, EPISODE_LENGTH_PARAM)

    /** Title-search query parameter names, in wire order. */
    val titleSearchQueryParams: List<String> = listOf(QUERY_PARAM, LIMIT_PARAM)

    /** Response field: whether any segment was found. */
    const val FOUND_FIELD: String = "found"

    /** Response field: the segment list. */
    const val RESULTS_FIELD: String = "results"

    /** Response field: one segment's type id, [OPENING_TYPE] or [ENDING_TYPE]. */
    const val SKIP_TYPE_FIELD: String = "skipType"

    /** Response field: one segment's time interval. */
    const val INTERVAL_FIELD: String = "interval"

    /** Response field: the episode length the segment was timed against. */
    const val EPISODE_LENGTH_FIELD: String = "episodeLength"

    /** Response field: interval start, in seconds. */
    const val START_TIME_FIELD: String = "startTime"

    /** Response field: interval end, in seconds. */
    const val END_TIME_FIELD: String = "endTime"

    /** Title-search response field carrying the numeric id. */
    const val MAL_ID_FIELD: String = "mal_id"

    /**
     * Every skip-times response field name the parser reads, in model
     * declaration order. The title-search id field is separate:
     * [MAL_ID_FIELD].
     */
    val allSkipTimesResponseFields: List<String> = listOf(
        FOUND_FIELD,
        RESULTS_FIELD,
        SKIP_TYPE_FIELD,
        INTERVAL_FIELD,
        EPISODE_LENGTH_FIELD,
        START_TIME_FIELD,
        END_TIME_FIELD,
    )

    /** Neither request carries an auth header or an api key today. */
    const val SENDS_NO_AUTH_OR_KEY: Boolean = true

    /**
     * The title-search fallback sends cleaned title text; the
     * skip-times lookup by numeric id sends none. See the class note:
     * this split is a privacy boundary, not a detail to flatten.
     */
    const val TITLE_SEARCH_SENDS_TITLE_TEXT: Boolean = true

    /** True when [type] is one of the two pinned segment type ids. */
    fun isKnownSkipType(type: String): Boolean = type in allTypes

    /**
     * `v2/skip-times/<malId>/<episodeNumber>?types=op&types=ed&episodeLength=0`,
     * relative to the owner-held host.
     *
     * The owner does not validate its inputs today; refusing
     * non-positive ids here is a wiring guard so a malformed id can
     * never reach the path, not a behaviour change to the shipped
     * client, which is not wired to this builder yet.
     */
    fun skipTimesRelativeUrl(malId: Long, episodeNumber: Int): String {
        require(malId > 0L) { "Invalid AniSkip id: $malId" }
        require(episodeNumber > 0) { "Invalid AniSkip episode: $episodeNumber" }
        val types = allTypes.joinToString("&") { "$TYPE_PARAM=$it" }
        return "$SKIP_TIMES_PATH/$malId/$episodeNumber" +
            "?$types&$EPISODE_LENGTH_PARAM=$EPISODE_LENGTH_QUERY_VALUE"
    }

    /**
     * `v4/anime?q=<encodedQuery>&limit=1`, relative to the owner-held
     * host. [encodedQuery] must already be encoded by the owner; this
     * pin refuses raw whitespace, controls and query delimiters so an
     * unencoded title can never smuggle extra parameters into the
     * wire shape. Encoding itself stays with the owner until the
     * common encoding seam is wired.
     */
    fun titleSearchRelativeUrl(encodedQuery: String): String {
        require(encodedQuery.isNotBlank()) { "AniSkip title query must not be blank" }
        require(
            encodedQuery.none { it.isWhitespace() || it.isISOControl() || it in "&#?" },
        ) { "AniSkip title query must already be encoded" }
        return "$TITLE_SEARCH_PATH?$QUERY_PARAM=$encodedQuery&$LIMIT_PARAM=$TITLE_SEARCH_LIMIT"
    }
}
