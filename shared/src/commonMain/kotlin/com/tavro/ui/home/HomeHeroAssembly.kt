// Expert EV round36 home-hero lane (sascio, 2026-12-31). Head 41855d1
// (PR #40 kmp/shared-integration, draft). Compile UNVERIFIED. UNWIRED:
// this composes the DY HomeSlotAssembly heroSlot content only when a
// caller passes homeHeroSlot(...) into it; HomeSlotAssembly, TavroApp
// and ContentView are untouched, entry install is NOT bound (held),
// and no DI (S6a held), secret, GiftModels, StreamModels or draft_*
// reference is introduced. Identity nahi: no CatalogRow/MediaItem/
// PlaybackHistoryEntity/DownloadItem field is read here -- every entry
// carries a caller-resolved key, history/download items pass opaquely
// to the landed ContinueWatchingCard, top-10 cards are caller slots
// (TopTenRow + rememberPosterTint are still :app-only), and hero
// poster/metadata/actions are caller slots over the landed trailer
// seam. Trailer: landed AmbientBackdropPlayer (itself rebound onto
// HeroTrailerPlayer) with caller-resolved TrailerPlaybackSource
// candidates + caller factory; resolver/extraction, lifecycle/
// connectivity/power fold-in (canPlay), mute policy and hero
// selection/rotation stay caller-side, exactly as that seam expects.
// Section order mirrors :app HomeScreen: hero, continue-watching,
// then catalog rows (DY), with top-10 after the first rows there --
// here top-10 renders inside the hero slot only if the caller puts it
// there; callers wanting the :app position compose
// HomeTop10Assembly separately between row groups instead.
package com.tavro.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tavro.core.SectionLabelStyle
import com.tavro.core.trailer.TrailerPlaybackSource
import com.tavro.data.local.PlaybackHistoryEntity
import com.tavro.download.DownloadItem
import com.tavro.player.TavroPlayerFactory
import com.tavro.ui.components.SectionHeader
import com.tavro.ui.details.AmbientBackdropPlayer
import com.tavro.ui.library.components.ContinueWatchingCard

/** Sections this assembly can render, in render order. */
enum class HomeHeroSection { HERO, CONTINUE_WATCHING, TOP_10 }

/**
 * Which sections render: a section appears only when the caller
 * supplied content for it, so an empty continue/top-10 list never
 * leaves a dangling header. Pure for testability.
 */
fun homeHeroSections(
    hasHero: Boolean,
    continueCount: Int,
    top10Count: Int,
): List<HomeHeroSection> = buildList {
    if (hasHero) add(HomeHeroSection.HERO)
    if (continueCount > 0) add(HomeHeroSection.CONTINUE_WATCHING)
    if (top10Count > 0) add(HomeHeroSection.TOP_10)
}

/**
 * Top-10 cap, mirroring :app TopTenRow's take(10): first entries win,
 * caller order is rank order. Pure; reads no entry identity.
 */
fun <T> homeTop10Capped(entries: List<T>): List<T> = entries.take(10)

/**
 * One caller-resolved hero: [key] is the caller's identity for the
 * featured title (never derived here), [sources] are the already
 * resolved trailer candidates in failover order (empty = poster
 * only), [posterSlot] renders under the trailer, [overlaySlot] over
 * it (metadata/actions/scrims are the caller's composition).
 */
data class HomeHeroEntry(
    val key: String,
    val sources: List<TrailerPlaybackSource> = emptyList(),
    val posterSlot: @Composable () -> Unit = {},
    val overlaySlot: @Composable () -> Unit = {},
)

/**
 * One caller-resolved continue-watching entry: [key] is the caller's
 * LazyRow identity; [historyItem]/[downloadItem] pass opaquely to
 * the landed [ContinueWatchingCard] (which reads their fields, this
 * assembly does not). [cardModifier] carries the caller's card size.
 */
data class HomeContinueEntry(
    val key: String,
    val historyItem: PlaybackHistoryEntity,
    val downloadItem: DownloadItem? = null,
    val onPlay: () -> Unit,
    val onCardClick: (() -> Unit)? = null,
    val cardModifier: Modifier = Modifier,
)

/**
 * One caller-resolved top-10 entry: [key] is the caller's LazyRow
 * identity and [cardSlot] renders the ranked card for the 1-based
 * rank this assembly assigns by position (rank is positional, never
 * read from the item). The ranked-card design itself stays caller
 * composition until TopTenRow lands in common.
 */
data class HomeTop10Entry(
    val key: String,
    val cardSlot: @Composable (rank: Int) -> Unit,
)

/**
 * Hero stage: caller poster, landed [AmbientBackdropPlayer] over it
 * when a [factory] and resolved [HomeHeroEntry.sources] exist
 * (poster-only otherwise -- no fabricated playback), caller overlay
 * on top. [canPlay] is the caller's folded lifecycle/connectivity/
 * power/scroll-focus signal, [isMuted]/[delaySeconds] forward to the
 * landed seam unchanged.
 */
@Composable
fun HomeHeroStage(
    entry: HomeHeroEntry,
    modifier: Modifier = Modifier,
    factory: TavroPlayerFactory? = null,
    canPlay: Boolean = false,
    isMuted: Boolean = true,
    delaySeconds: Int = 0,
    onPlaybackActive: (Boolean) -> Unit = {},
    onPlaybackError: () -> Unit = {},
    onPlaybackFinished: () -> Unit = {},
) {
    Box(modifier.fillMaxWidth()) {
        entry.posterSlot()
        if (factory != null && entry.sources.isNotEmpty()) {
            AmbientBackdropPlayer(
                sources = entry.sources,
                factory = factory,
                canPlay = canPlay,
                isMuted = isMuted,
                delaySeconds = delaySeconds,
                onPlaybackActive = onPlaybackActive,
                onPlaybackError = onPlaybackError,
                onPlaybackFinished = onPlaybackFinished,
                modifier = Modifier.fillMaxSize(),
            )
        }
        entry.overlaySlot()
    }
}

/**
 * Continue-watching rail: landed [SectionHeader] (caller [title])
 * over a LazyRow of landed [ContinueWatchingCard]s. Duplicate caller
 * keys drop after the first (landed DY homeDedupeByCallerKey), so a
 * key collision can never crash LazyRow keying. Empty = renders
 * nothing, header included.
 */
@Composable
fun HomeContinueWatchingAssembly(
    title: String,
    entries: List<HomeContinueEntry>,
    modifier: Modifier = Modifier,
    sectionLabelStyle: SectionLabelStyle = SectionLabelStyle.AccentBar,
    onSeeAll: (() -> Unit)? = null,
) {
    val deduped = remember(entries) {
        homeDedupeByCallerKey(entries) { it.key }
    }
    if (deduped.isEmpty()) return
    Column(modifier.fillMaxWidth()) {
        SectionHeader(
            title = title,
            style = sectionLabelStyle,
            onSeeAll = onSeeAll,
        )
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp),
        ) {
            items(
                items = deduped,
                key = { it.key },
                contentType = { "home_continue_card" },
            ) { entry ->
                ContinueWatchingCard(
                    historyItem = entry.historyItem,
                    downloadItem = entry.downloadItem,
                    onPlay = entry.onPlay,
                    modifier = entry.cardModifier,
                    onCardClick = entry.onCardClick ?: entry.onPlay,
                )
            }
        }
    }
}

/**
 * Top-10 rail: landed [SectionHeader] (caller [title]) over a
 * LazyRow of caller ranked cards, capped at ten, duplicate caller
 * keys dropped after the first. Empty = renders nothing.
 */
@Composable
fun HomeTop10Assembly(
    title: String,
    entries: List<HomeTop10Entry>,
    modifier: Modifier = Modifier,
    sectionLabelStyle: SectionLabelStyle = SectionLabelStyle.AccentBar,
    onSeeAll: (() -> Unit)? = null,
) {
    val capped = remember(entries) {
        homeTop10Capped(homeDedupeByCallerKey(entries) { it.key })
    }
    if (capped.isEmpty()) return
    Column(modifier.fillMaxWidth()) {
        SectionHeader(
            title = title,
            style = sectionLabelStyle,
            onSeeAll = onSeeAll,
        )
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp),
        ) {
            items(
                items = capped.withIndex().toList(),
                key = { it.value.key },
                contentType = { "home_top10_card" },
            ) { indexed ->
                indexed.value.cardSlot(indexed.index + 1)
            }
        }
    }
}

/**
 * Hero-slot content for DY HomeSlotAssembly: hero stage, then
 * continue-watching, then top-10, each only when supplied. Titles
 * are caller strings (localization stays caller-side, matching the
 * row localizer split). All state/callbacks caller-resolved.
 */
@Composable
fun HomeHeroAssembly(
    modifier: Modifier = Modifier,
    hero: HomeHeroEntry? = null,
    factory: TavroPlayerFactory? = null,
    canPlay: Boolean = false,
    isMuted: Boolean = true,
    delaySeconds: Int = 0,
    onPlaybackActive: (Boolean) -> Unit = {},
    onPlaybackError: () -> Unit = {},
    onPlaybackFinished: () -> Unit = {},
    continueTitle: String = "",
    continueEntries: List<HomeContinueEntry> = emptyList(),
    onContinueSeeAll: (() -> Unit)? = null,
    top10Title: String = "",
    top10Entries: List<HomeTop10Entry> = emptyList(),
    onTop10SeeAll: (() -> Unit)? = null,
    sectionLabelStyle: SectionLabelStyle = SectionLabelStyle.AccentBar,
) {
    val sections = homeHeroSections(
        hasHero = hero != null,
        continueCount = continueEntries.size,
        top10Count = top10Entries.size,
    )
    if (sections.isEmpty()) return
    Column(modifier.fillMaxWidth()) {
        for (section in sections) {
            when (section) {
                HomeHeroSection.HERO -> hero?.let { entry ->
                    HomeHeroStage(
                        entry = entry,
                        factory = factory,
                        canPlay = canPlay,
                        isMuted = isMuted,
                        delaySeconds = delaySeconds,
                        onPlaybackActive = onPlaybackActive,
                        onPlaybackError = onPlaybackError,
                        onPlaybackFinished = onPlaybackFinished,
                    )
                }
                HomeHeroSection.CONTINUE_WATCHING ->
                    HomeContinueWatchingAssembly(
                        title = continueTitle,
                        entries = continueEntries,
                        sectionLabelStyle = sectionLabelStyle,
                        onSeeAll = onContinueSeeAll,
                    )
                HomeHeroSection.TOP_10 -> HomeTop10Assembly(
                    title = top10Title,
                    entries = top10Entries,
                    sectionLabelStyle = sectionLabelStyle,
                    onSeeAll = onTop10SeeAll,
                )
            }
        }
    }
}

/**
 * Feeder for the DY seam:
 * `homeShellSlot(heroSlot = homeHeroSlot(...))`. Constructing the
 * shell/entry stays with the caller; this binds nothing by itself.
 */
fun homeHeroSlot(
    modifier: Modifier = Modifier,
    hero: HomeHeroEntry? = null,
    factory: TavroPlayerFactory? = null,
    canPlay: Boolean = false,
    isMuted: Boolean = true,
    delaySeconds: Int = 0,
    onPlaybackActive: (Boolean) -> Unit = {},
    onPlaybackError: () -> Unit = {},
    onPlaybackFinished: () -> Unit = {},
    continueTitle: String = "",
    continueEntries: List<HomeContinueEntry> = emptyList(),
    onContinueSeeAll: (() -> Unit)? = null,
    top10Title: String = "",
    top10Entries: List<HomeTop10Entry> = emptyList(),
    onTop10SeeAll: (() -> Unit)? = null,
    sectionLabelStyle: SectionLabelStyle = SectionLabelStyle.AccentBar,
): @Composable () -> Unit = {
    HomeHeroAssembly(
        modifier = modifier,
        hero = hero,
        factory = factory,
        canPlay = canPlay,
        isMuted = isMuted,
        delaySeconds = delaySeconds,
        onPlaybackActive = onPlaybackActive,
        onPlaybackError = onPlaybackError,
        onPlaybackFinished = onPlaybackFinished,
        continueTitle = continueTitle,
        continueEntries = continueEntries,
        onContinueSeeAll = onContinueSeeAll,
        top10Title = top10Title,
        top10Entries = top10Entries,
        onTop10SeeAll = onTop10SeeAll,
        sectionLabelStyle = sectionLabelStyle,
    )
}
