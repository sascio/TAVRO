// Expert FB round38 curated pick lane (sascio, 2026-12-31).
// Head 7e54148 (PR #40 kmp/shared-integration, draft); board +
// expert-ey-rec2/REPORT.md plain-read, shipped GeminiModels /
// RecommenderRepository / RecommenderViewModel plain-read.
// Compile UNVERIFIED (local tree predates Big29-Big32 landings;
// destination absent there). UNWIRED: no caller, screen, ViewModel,
// repository, DI (S6a held) or entry install (held) binds this yet;
// GiftModels/StreamModels/draft_* untouched.
//
// Safest CuratedPick port (EY next-slice): shipped
// `CuratedPick(uid, mediaItem, reason, accentHex = null)` with
// @Immutable dropped (landed precedent) and package moved
// data.recommender -> ui.recommender beside EP models + EY assembly.
// ONE deliberate transform: the embedded MediaItem does NOT cross.
// Only its identity crosses ([PickMediaIdentity]: id + type + title,
// the exact fields shipped dedupe/dismiss/history key on); the
// caller resolves the full landed shared MediaItem (artwork, open,
// bookmark, seed fields) through [CuratedPickMediaResolver]. No
// url/poster/provider payload is duplicated into the pick.
//
// SECRET BOUNDARY: no key/secret, vault, catalog, client, repository
// or raw payload is bound or referenced. reason/accentHex arrive as
// plain caller-supplied strings; key presence stays the EP boolean
// and is not needed here at all.
package com.tavro.ui.recommender

import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType

/**
 * MediaItem identity only. [mediaId] + [type] form the shipped
 * dedupe key; [title] is the shipped dismiss/restore/history key.
 * Everything else about the item is caller-resolved.
 */
data class PickMediaIdentity(
    val mediaId: String,
    val type: MediaType,
    val title: String,
) {
    /** Shipped distinctBy key, verbatim: "${type.name}_${id}". */
    val dedupeKey: String get() = "${type.name}_$mediaId"
}

/** Caller-side conversion from the landed shared item. */
fun MediaItem.toPickMediaIdentity(): PickMediaIdentity =
    PickMediaIdentity(mediaId = id, type = type, title = title)

/**
 * Caller seam: identity in, full item out (or null if the caller no
 * longer holds it). Implementations stay caller-side with whatever
 * catalog/cache they own; nothing resolves here.
 */
fun interface CuratedPickMediaResolver {
    fun resolve(identity: PickMediaIdentity): MediaItem?
}

fun CuratedPickMediaResolver.resolve(pick: CuratedPick): MediaItem? =
    resolve(pick.identity)

/** Shipped CuratedPick, mediaItem replaced by [identity] (above). */
data class CuratedPick(
    val uid: String,
    val identity: PickMediaIdentity,
    val reason: String,
    val accentHex: String? = null,
)

/** Shipped uid for a resolved pick: "${type.name}_${id}_$index". */
fun curatedPickUid(identity: PickMediaIdentity, index: Int): String =
    "${identity.type.name}_${identity.mediaId}_$index"

/** Shipped uid for a seed-neighbour top-up pick ("..._tmdb_$idx"). */
fun curatedPickTmdbUid(identity: PickMediaIdentity, index: Int): String =
    "${identity.type.name}_${identity.mediaId}_tmdb_$index"

/**
 * Shipped accent sanitiser, verbatim: trimmed, must start with '#'
 * and be 7 (#RRGGBB) or 9 (#AARRGGBB) chars, else null. Colour
 * parsing itself stays caller-side (platform colour type).
 */
fun sanitizedAccentHex(raw: String?): String? =
    raw?.trim()?.takeIf { it.startsWith("#") && (it.length == 7 || it.length == 9) }

/**
 * Shipped reason cleaning, verbatim order: primary trimmed, else
 * fallback trimmed, else the shipped default line.
 */
fun cleanPickReason(primary: String, fallback: String): String =
    primary.trim()
        .ifBlank { fallback.trim() }
        .ifBlank { "A natural fit for tonight's mood." }

/** Shipped wave cap: at most 6 picks surface. */
const val CURATED_PICK_WAVE_CAP: Int = 6

/** Shipped dedupe + cap: distinctBy identity key, then take(6). */
fun List<CuratedPick>.distinctPicksCapped(): List<CuratedPick> =
    distinctBy { it.identity.dedupeKey }.take(CURATED_PICK_WAVE_CAP)

/**
 * Result of the shipped dismissPick transition, pure part only.
 * Persisting the dismissal (by [PickMediaIdentity.title]) and
 * holding lastDismissed/activeIndex stay caller-side.
 */
data class CuratedPickDismissal(
    val remaining: List<CuratedPick>,
    /** Shipped originalIndex: indexOfFirst uid, coerced at least 0. */
    val originalIndex: Int,
    /** COMPOSER when the wave empties; null = stage unchanged. */
    val stageAfter: RecommenderStage?,
)

fun List<CuratedPick>.dismissPick(pick: CuratedPick): CuratedPickDismissal {
    val remaining = filterNot { it.uid == pick.uid }
    return CuratedPickDismissal(
        remaining = remaining,
        originalIndex = indexOfFirst { it.uid == pick.uid }.coerceAtLeast(0),
        stageAfter = if (remaining.isEmpty()) RecommenderStage.COMPOSER else null,
    )
}

/**
 * Shipped undoLastDismiss, pure part: no-op if the uid is already
 * present, else reinsert at the coerced original index. Caller
 * restores the persisted dismissal and sets RESULTS/activeIndex.
 * Returns the new list, or null when nothing changed.
 */
fun List<CuratedPick>.restorePick(pick: CuratedPick, originalIndex: Int): List<CuratedPick>? {
    if (any { it.uid == pick.uid }) return null
    val insertAt = originalIndex.coerceIn(0, size)
    return toMutableList().apply { add(insertAt, pick) }
}

/**
 * Caller seams mirroring the shipped screen callbacks, all no-op
 * defaults so an unwired caller compiles. Opening/bookmarking need
 * the full item: caller resolves via [CuratedPickMediaResolver].
 */
data class CuratedPickCallbacks(
    val onOpenPick: (CuratedPick) -> Unit = {},
    val onMoreLikeThis: (CuratedPick) -> Unit = {},
    val onDismissPick: (CuratedPick) -> Unit = {},
    val onToggleBookmark: (CuratedPick) -> Unit = {},
)
