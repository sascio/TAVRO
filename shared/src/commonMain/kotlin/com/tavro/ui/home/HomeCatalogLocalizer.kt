// TAVRO expert AD round7 (sascio): HomeCatalogLocalizer StringResource redesign.
// PR77 version type-broken in commonMain: Res.string (CMP StringResource) stored in
// Map<String, StringResource> + resolved via android Context.getString. Redesign: pure mapping to
// LocalizedCatalogText (Raw/Resource/Template) + composable stringResource resolution;
// maps/rules/regexes verbatim. rememberLocalizedCatalogHeader API kept for ContentRow/HomeScreen.
package com.tavro.ui.home

import tavro.generated.resources.Res
import tavro.generated.resources.catalog_addon_featured
import tavro.generated.resources.catalog_addon_new_releases
import tavro.generated.resources.catalog_addon_popular_anime
import tavro.generated.resources.catalog_addon_popular_series
import tavro.generated.resources.catalog_addon_top_series
import tavro.generated.resources.catalog_eyebrow_action
import tavro.generated.resources.catalog_eyebrow_adventure
import tavro.generated.resources.catalog_eyebrow_animation
import tavro.generated.resources.catalog_eyebrow_anime
import tavro.generated.resources.catalog_eyebrow_anime_films
import tavro.generated.resources.catalog_eyebrow_binge
import tavro.generated.resources.catalog_eyebrow_classics
import tavro.generated.resources.catalog_eyebrow_comedy
import tavro.generated.resources.catalog_eyebrow_crime
import tavro.generated.resources.catalog_eyebrow_curated
import tavro.generated.resources.catalog_eyebrow_cyberpunk
import tavro.generated.resources.catalog_eyebrow_documentary
import tavro.generated.resources.catalog_eyebrow_drama
import tavro.generated.resources.catalog_eyebrow_family
import tavro.generated.resources.catalog_eyebrow_fantasy
import tavro.generated.resources.catalog_eyebrow_heroes
import tavro.generated.resources.catalog_eyebrow_horror
import tavro.generated.resources.catalog_eyebrow_movies
import tavro.generated.resources.catalog_eyebrow_popular
import tavro.generated.resources.catalog_eyebrow_romance
import tavro.generated.resources.catalog_eyebrow_scifi
import tavro.generated.resources.catalog_eyebrow_series
import tavro.generated.resources.catalog_eyebrow_spotlight
import tavro.generated.resources.catalog_eyebrow_thriller
import tavro.generated.resources.catalog_eyebrow_top_rated
import tavro.generated.resources.catalog_eyebrow_trending
import tavro.generated.resources.catalog_eyebrow_tv_serials
import tavro.generated.resources.catalog_eyebrow_war
import tavro.generated.resources.catalog_eyebrow_web_series
import tavro.generated.resources.catalog_eyebrow_western
import tavro.generated.resources.catalog_in_action_masala
import tavro.generated.resources.catalog_in_bollywood_hits
import tavro.generated.resources.catalog_in_crime_detective
import tavro.generated.resources.catalog_in_family_drama
import tavro.generated.resources.catalog_in_kannada_cinema
import tavro.generated.resources.catalog_in_malayalam_cinema
import tavro.generated.resources.catalog_in_romantic_hits
import tavro.generated.resources.catalog_in_scifi_mythology
import tavro.generated.resources.catalog_in_south_action_hits
import tavro.generated.resources.catalog_in_south_thrillers
import tavro.generated.resources.catalog_in_sub_bollywood_hits
import tavro.generated.resources.catalog_in_sub_clean_family
import tavro.generated.resources.catalog_in_sub_detective_stories
import tavro.generated.resources.catalog_in_sub_edge_suspense
import tavro.generated.resources.catalog_in_sub_epic_mythology
import tavro.generated.resources.catalog_in_sub_heartwarming_love
import tavro.generated.resources.catalog_in_sub_high_octane
import tavro.generated.resources.catalog_in_sub_laugh_entertainers
import tavro.generated.resources.catalog_in_sub_pan_india
import tavro.generated.resources.catalog_in_sub_speculative_visuals
import tavro.generated.resources.catalog_in_sub_trending_regional
import tavro.generated.resources.catalog_in_tamil_cinema
import tavro.generated.resources.catalog_in_telugu_blockbusters
import tavro.generated.resources.catalog_in_telugu_cinema
import tavro.generated.resources.catalog_in_thrillers_mysteries
import tavro.generated.resources.catalog_prog_a24_indie
import tavro.generated.resources.catalog_prog_action_adventure
import tavro.generated.resources.catalog_prog_action_adventure_tv
import tavro.generated.resources.catalog_prog_animation_spotlight
import tavro.generated.resources.catalog_prog_anime_series
import tavro.generated.resources.catalog_prog_blockbuster_legends
import tavro.generated.resources.catalog_prog_bollywood_indian
import tavro.generated.resources.catalog_prog_comedy_hits
import tavro.generated.resources.catalog_prog_comedy_tv_series
import tavro.generated.resources.catalog_prog_coming_of_age
import tavro.generated.resources.catalog_prog_crime_mysteries
import tavro.generated.resources.catalog_prog_critically_acclaimed
import tavro.generated.resources.catalog_prog_cyberpunk_tech
import tavro.generated.resources.catalog_prog_documentaries
import tavro.generated.resources.catalog_prog_drama_series
import tavro.generated.resources.catalog_prog_epic_fantasy
import tavro.generated.resources.catalog_prog_family_movie_night
import tavro.generated.resources.catalog_prog_french_cinema
import tavro.generated.resources.catalog_prog_heist_con
import tavro.generated.resources.catalog_prog_hidden_gems
import tavro.generated.resources.catalog_prog_historical_epics
import tavro.generated.resources.catalog_prog_horror_nights
import tavro.generated.resources.catalog_prog_japanese_cinema
import tavro.generated.resources.catalog_prog_korean_dramas
import tavro.generated.resources.catalog_prog_martial_arts
import tavro.generated.resources.catalog_prog_mind_bending_thrillers
import tavro.generated.resources.catalog_prog_musical_dance
import tavro.generated.resources.catalog_prog_post_apocalyptic
import tavro.generated.resources.catalog_prog_romantic_stories
import tavro.generated.resources.catalog_prog_scifi_fantasy_tv
import tavro.generated.resources.catalog_prog_scifi_universes
import tavro.generated.resources.catalog_prog_space_exploration
import tavro.generated.resources.catalog_prog_spanish_cinema
import tavro.generated.resources.catalog_prog_superheroes_comics
import tavro.generated.resources.catalog_prog_time_travel
import tavro.generated.resources.catalog_prog_vampires_werewolves
import tavro.generated.resources.catalog_prog_war_military
import tavro.generated.resources.catalog_prog_western_classics
import tavro.generated.resources.catalog_region_adj_ar
import tavro.generated.resources.catalog_region_adj_br
import tavro.generated.resources.catalog_region_adj_de
import tavro.generated.resources.catalog_region_adj_es
import tavro.generated.resources.catalog_region_adj_fr
import tavro.generated.resources.catalog_region_adj_gb
import tavro.generated.resources.catalog_region_adj_global
import tavro.generated.resources.catalog_region_adj_id
import tavro.generated.resources.catalog_region_adj_india
import tavro.generated.resources.catalog_region_adj_it
import tavro.generated.resources.catalog_region_adj_jp
import tavro.generated.resources.catalog_region_adj_kannada
import tavro.generated.resources.catalog_region_adj_kr
import tavro.generated.resources.catalog_region_adj_latam
import tavro.generated.resources.catalog_region_adj_malayalam
import tavro.generated.resources.catalog_region_adj_nordic
import tavro.generated.resources.catalog_region_adj_north_india
import tavro.generated.resources.catalog_region_adj_pan_india
import tavro.generated.resources.catalog_region_adj_south_india
import tavro.generated.resources.catalog_region_adj_tamil
import tavro.generated.resources.catalog_region_adj_telugu
import tavro.generated.resources.catalog_region_adj_th
import tavro.generated.resources.catalog_region_adj_tr
import tavro.generated.resources.catalog_region_adj_us
import tavro.generated.resources.catalog_region_adj_zh
import tavro.generated.resources.catalog_region_place_ar
import tavro.generated.resources.catalog_region_place_br
import tavro.generated.resources.catalog_region_place_de
import tavro.generated.resources.catalog_region_place_es
import tavro.generated.resources.catalog_region_place_fr
import tavro.generated.resources.catalog_region_place_gb
import tavro.generated.resources.catalog_region_place_global
import tavro.generated.resources.catalog_region_place_id
import tavro.generated.resources.catalog_region_place_india
import tavro.generated.resources.catalog_region_place_it
import tavro.generated.resources.catalog_region_place_jp
import tavro.generated.resources.catalog_region_place_kannada
import tavro.generated.resources.catalog_region_place_kr
import tavro.generated.resources.catalog_region_place_latam
import tavro.generated.resources.catalog_region_place_malayalam
import tavro.generated.resources.catalog_region_place_nordic
import tavro.generated.resources.catalog_region_place_north_india
import tavro.generated.resources.catalog_region_place_pan_india
import tavro.generated.resources.catalog_region_place_south_india
import tavro.generated.resources.catalog_region_place_tamil
import tavro.generated.resources.catalog_region_place_telugu
import tavro.generated.resources.catalog_region_place_th
import tavro.generated.resources.catalog_region_place_tr
import tavro.generated.resources.catalog_region_place_us
import tavro.generated.resources.catalog_region_place_zh
import tavro.generated.resources.catalog_sub_acclaimed_anime_films
import tavro.generated.resources.catalog_sub_action_shonen_anime
import tavro.generated.resources.catalog_sub_binge_worthy_tv
import tavro.generated.resources.catalog_sub_comedy_sol_anime
import tavro.generated.resources.catalog_sub_fantasy_scifi_anime
import tavro.generated.resources.catalog_sub_popular_anime_movies
import tavro.generated.resources.catalog_sub_popular_movies
import tavro.generated.resources.catalog_sub_popular_tv_shows
import tavro.generated.resources.catalog_sub_top_rated_anime
import tavro.generated.resources.catalog_sub_top_rated_movies
import tavro.generated.resources.catalog_sub_trending_anime
import tavro.generated.resources.catalog_sub_trending_movies
import tavro.generated.resources.catalog_sub_trending_today
import tavro.generated.resources.catalog_title_acclaimed_anime_films
import tavro.generated.resources.catalog_title_action_shonen_anime
import tavro.generated.resources.catalog_title_binge_worthy_tv
import tavro.generated.resources.catalog_title_comedy_sol_anime
import tavro.generated.resources.catalog_title_fantasy_scifi_anime
import tavro.generated.resources.catalog_title_popular_anime_movies
import tavro.generated.resources.catalog_title_popular_movies
import tavro.generated.resources.catalog_title_popular_tv_shows
import tavro.generated.resources.catalog_title_top_rated_anime
import tavro.generated.resources.catalog_title_top_rated_movies
import tavro.generated.resources.catalog_title_trending_anime
import tavro.generated.resources.catalog_title_trending_movies
import tavro.generated.resources.catalog_title_trending_today
import tavro.generated.resources.catalog_tpl_action_blockbusters
import tavro.generated.resources.catalog_tpl_adventure_epic
import tavro.generated.resources.catalog_tpl_all_time_classics
import tavro.generated.resources.catalog_tpl_comedy_hits
import tavro.generated.resources.catalog_tpl_crime_mystery
import tavro.generated.resources.catalog_tpl_drama
import tavro.generated.resources.catalog_tpl_family_entertainment
import tavro.generated.resources.catalog_tpl_horror_supernatural
import tavro.generated.resources.catalog_tpl_popular_movies
import tavro.generated.resources.catalog_tpl_popular_series
import tavro.generated.resources.catalog_tpl_popular_web_series
import tavro.generated.resources.catalog_tpl_romantic_stories
import tavro.generated.resources.catalog_tpl_scifi_fantasy
import tavro.generated.resources.catalog_tpl_sub_action_blockbusters
import tavro.generated.resources.catalog_tpl_sub_adventure_epic
import tavro.generated.resources.catalog_tpl_sub_all_time_classics
import tavro.generated.resources.catalog_tpl_sub_comedy_hits
import tavro.generated.resources.catalog_tpl_sub_crime_mystery
import tavro.generated.resources.catalog_tpl_sub_drama
import tavro.generated.resources.catalog_tpl_sub_family_entertainment
import tavro.generated.resources.catalog_tpl_sub_horror_supernatural
import tavro.generated.resources.catalog_tpl_sub_popular_movies
import tavro.generated.resources.catalog_tpl_sub_popular_series
import tavro.generated.resources.catalog_tpl_sub_popular_web_series
import tavro.generated.resources.catalog_tpl_sub_romantic_stories
import tavro.generated.resources.catalog_tpl_sub_scifi_fantasy
import tavro.generated.resources.catalog_tpl_sub_thrillers_suspense
import tavro.generated.resources.catalog_tpl_sub_top_rated_cinema
import tavro.generated.resources.catalog_tpl_sub_top_rated_series
import tavro.generated.resources.catalog_tpl_sub_trending_in
import tavro.generated.resources.catalog_tpl_sub_trending_series
import tavro.generated.resources.catalog_tpl_sub_tv_serials
import tavro.generated.resources.catalog_tpl_thrillers_suspense
import tavro.generated.resources.catalog_tpl_top_rated_cinema
import tavro.generated.resources.catalog_tpl_top_rated_series
import tavro.generated.resources.catalog_tpl_trending_in
import tavro.generated.resources.catalog_tpl_trending_series
import tavro.generated.resources.catalog_tpl_tv_serials
import tavro.generated.resources.home_trending

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import com.tavro.core.model.CatalogRow

data class LocalizedCatalogHeader(
    val title: String,
    val subtitle: String?,
    val eyebrow: String?,
)

/**
 * Presentation-layer localizer for Home Screen catalog row titles, subtitles, and eyebrows.
 *
 * Translates English catalog metadata coming from pre-generated JSON, [TmdbBridge], and common
 * Stremio/Nuvio addons into the active app locale across all 8 supported languages while
 * keeping raw English row identifiers intact for tab classification and deduplication.
 */
object HomeCatalogLocalizer {

    private data class RegionNameRes(
        val placeRes: StringResource,
        val adjRes: StringResource,
    )

    private val REGION_LOOKUP: Map<String, RegionNameRes> = mapOf(
        "global" to RegionNameRes(Res.string.catalog_region_place_global, Res.string.catalog_region_adj_global),
        "india" to RegionNameRes(Res.string.catalog_region_place_india, Res.string.catalog_region_adj_india),
        "indian" to RegionNameRes(Res.string.catalog_region_place_india, Res.string.catalog_region_adj_india),
        "pan-india" to RegionNameRes(Res.string.catalog_region_place_pan_india, Res.string.catalog_region_adj_pan_india),
        "south india" to RegionNameRes(Res.string.catalog_region_place_south_india, Res.string.catalog_region_adj_south_india),
        "south indian" to RegionNameRes(Res.string.catalog_region_place_south_india, Res.string.catalog_region_adj_south_india),
        "north india" to RegionNameRes(Res.string.catalog_region_place_north_india, Res.string.catalog_region_adj_north_india),
        "north indian" to RegionNameRes(Res.string.catalog_region_place_north_india, Res.string.catalog_region_adj_north_india),
        "telugu" to RegionNameRes(Res.string.catalog_region_place_telugu, Res.string.catalog_region_adj_telugu),
        "tamil" to RegionNameRes(Res.string.catalog_region_place_tamil, Res.string.catalog_region_adj_tamil),
        "malayalam" to RegionNameRes(Res.string.catalog_region_place_malayalam, Res.string.catalog_region_adj_malayalam),
        "kannada" to RegionNameRes(Res.string.catalog_region_place_kannada, Res.string.catalog_region_adj_kannada),
        "united states" to RegionNameRes(Res.string.catalog_region_place_us, Res.string.catalog_region_adj_us),
        "united kingdom" to RegionNameRes(Res.string.catalog_region_place_gb, Res.string.catalog_region_adj_gb),
        "south korea" to RegionNameRes(Res.string.catalog_region_place_kr, Res.string.catalog_region_adj_kr),
        "south korean" to RegionNameRes(Res.string.catalog_region_place_kr, Res.string.catalog_region_adj_kr),
        "korean" to RegionNameRes(Res.string.catalog_region_place_kr, Res.string.catalog_region_adj_kr),
        "japan" to RegionNameRes(Res.string.catalog_region_place_jp, Res.string.catalog_region_adj_jp),
        "japanese" to RegionNameRes(Res.string.catalog_region_place_jp, Res.string.catalog_region_adj_jp),
        "latin america" to RegionNameRes(Res.string.catalog_region_place_latam, Res.string.catalog_region_adj_latam),
        "latin american" to RegionNameRes(Res.string.catalog_region_place_latam, Res.string.catalog_region_adj_latam),
        "brazil" to RegionNameRes(Res.string.catalog_region_place_br, Res.string.catalog_region_adj_br),
        "brazilian" to RegionNameRes(Res.string.catalog_region_place_br, Res.string.catalog_region_adj_br),
        "spain" to RegionNameRes(Res.string.catalog_region_place_es, Res.string.catalog_region_adj_es),
        "spanish" to RegionNameRes(Res.string.catalog_region_place_es, Res.string.catalog_region_adj_es),
        "france" to RegionNameRes(Res.string.catalog_region_place_fr, Res.string.catalog_region_adj_fr),
        "french" to RegionNameRes(Res.string.catalog_region_place_fr, Res.string.catalog_region_adj_fr),
        "germany" to RegionNameRes(Res.string.catalog_region_place_de, Res.string.catalog_region_adj_de),
        "german" to RegionNameRes(Res.string.catalog_region_place_de, Res.string.catalog_region_adj_de),
        "italy" to RegionNameRes(Res.string.catalog_region_place_it, Res.string.catalog_region_adj_it),
        "italian" to RegionNameRes(Res.string.catalog_region_place_it, Res.string.catalog_region_adj_it),
        "nordic" to RegionNameRes(Res.string.catalog_region_place_nordic, Res.string.catalog_region_adj_nordic),
        "turkey" to RegionNameRes(Res.string.catalog_region_place_tr, Res.string.catalog_region_adj_tr),
        "turkish" to RegionNameRes(Res.string.catalog_region_place_tr, Res.string.catalog_region_adj_tr),
        "arabic" to RegionNameRes(Res.string.catalog_region_place_ar, Res.string.catalog_region_adj_ar),
        "chinese" to RegionNameRes(Res.string.catalog_region_place_zh, Res.string.catalog_region_adj_zh),
        "china" to RegionNameRes(Res.string.catalog_region_place_zh, Res.string.catalog_region_adj_zh),
        "thailand" to RegionNameRes(Res.string.catalog_region_place_th, Res.string.catalog_region_adj_th),
        "thai" to RegionNameRes(Res.string.catalog_region_place_th, Res.string.catalog_region_adj_th),
        "indonesia" to RegionNameRes(Res.string.catalog_region_place_id, Res.string.catalog_region_adj_id),
        "indonesian" to RegionNameRes(Res.string.catalog_region_place_id, Res.string.catalog_region_adj_id),
    )

    private val EXACT_TITLE_RES: Map<String, StringResource> = mapOf(
        // Global Core Feeds
        "trending today" to Res.string.catalog_title_trending_today,
        "trending movies" to Res.string.catalog_title_trending_movies,
        "popular movies" to Res.string.catalog_title_popular_movies,
        "popular tv shows" to Res.string.catalog_title_popular_tv_shows,
        "top rated movies" to Res.string.catalog_title_top_rated_movies,
        "binge-worthy tv series" to Res.string.catalog_title_binge_worthy_tv,

        // Anime Feeds
        "trending anime series" to Res.string.catalog_title_trending_anime,
        "top rated anime series" to Res.string.catalog_title_top_rated_anime,
        "popular anime movies" to Res.string.catalog_title_popular_anime_movies,
        "action & shonen anime" to Res.string.catalog_title_action_shonen_anime,
        "fantasy & sci-fi anime" to Res.string.catalog_title_fantasy_scifi_anime,
        "comedy & slice of life anime" to Res.string.catalog_title_comedy_sol_anime,
        "critically acclaimed anime films" to Res.string.catalog_title_acclaimed_anime_films,

        // Progressive / Curated Genre Rails (38)
        "action & adventure" to Res.string.catalog_prog_action_adventure,
        "sci-fi universes" to Res.string.catalog_prog_scifi_universes,
        "mind-bending thrillers" to Res.string.catalog_prog_mind_bending_thrillers,
        "horror nights" to Res.string.catalog_prog_horror_nights,
        "comedy hits" to Res.string.catalog_prog_comedy_hits,
        "animation spotlight" to Res.string.catalog_prog_animation_spotlight,
        "crime mysteries" to Res.string.catalog_prog_crime_mysteries,
        "epic fantasy & magic" to Res.string.catalog_prog_epic_fantasy,
        "romantic stories" to Res.string.catalog_prog_romantic_stories,
        "documentaries" to Res.string.catalog_prog_documentaries,
        "korean dramas & cinema" to Res.string.catalog_prog_korean_dramas,
        "anime series" to Res.string.catalog_prog_anime_series,
        "japanese cinema" to Res.string.catalog_prog_japanese_cinema,
        "bollywood & indian hits" to Res.string.catalog_prog_bollywood_indian,
        "spanish cinema" to Res.string.catalog_prog_spanish_cinema,
        "french cinema" to Res.string.catalog_prog_french_cinema,
        "sci-fi & fantasy tv" to Res.string.catalog_prog_scifi_fantasy_tv,
        "action & adventure tv" to Res.string.catalog_prog_action_adventure_tv,
        "drama series" to Res.string.catalog_prog_drama_series,
        "comedy tv series" to Res.string.catalog_prog_comedy_tv_series,
        "family movie night" to Res.string.catalog_prog_family_movie_night,
        "war & military" to Res.string.catalog_prog_war_military,
        "historical epics" to Res.string.catalog_prog_historical_epics,
        "musical & dance" to Res.string.catalog_prog_musical_dance,
        "western classics" to Res.string.catalog_prog_western_classics,
        "cyberpunk & tech" to Res.string.catalog_prog_cyberpunk_tech,
        "superheroes & comics" to Res.string.catalog_prog_superheroes_comics,
        "post-apocalyptic survival" to Res.string.catalog_prog_post_apocalyptic,
        "space exploration" to Res.string.catalog_prog_space_exploration,
        "heist & con artists" to Res.string.catalog_prog_heist_con,
        "martial arts legends" to Res.string.catalog_prog_martial_arts,
        "time travel" to Res.string.catalog_prog_time_travel,
        "vampires & werewolves" to Res.string.catalog_prog_vampires_werewolves,
        "coming of age" to Res.string.catalog_prog_coming_of_age,
        "a24 indie spotlight" to Res.string.catalog_prog_a24_indie,
        "critically acclaimed" to Res.string.catalog_prog_critically_acclaimed,
        "blockbuster legends" to Res.string.catalog_prog_blockbuster_legends,
        "hidden gems" to Res.string.catalog_prog_hidden_gems,

        // India / South India Named Rails
        "bollywood hits" to Res.string.catalog_in_bollywood_hits,
        "telugu cinema" to Res.string.catalog_in_telugu_cinema,
        "telugu blockbusters" to Res.string.catalog_in_telugu_blockbusters,
        "tamil cinema" to Res.string.catalog_in_tamil_cinema,
        "malayalam cinema" to Res.string.catalog_in_malayalam_cinema,
        "kannada cinema" to Res.string.catalog_in_kannada_cinema,
        "indian action & masala" to Res.string.catalog_in_action_masala,
        "indian thrillers & mysteries" to Res.string.catalog_in_thrillers_mysteries,
        "indian romantic hits" to Res.string.catalog_in_romantic_hits,
        "indian family drama" to Res.string.catalog_in_family_drama,
        "indian crime & detective series" to Res.string.catalog_in_crime_detective,
        "indian sci-fi & mythology" to Res.string.catalog_in_scifi_mythology,
        "south indian action hits" to Res.string.catalog_in_south_action_hits,
        "south indian thrillers" to Res.string.catalog_in_south_thrillers,

        // Common Stremio / Addon Rail Names
        "popular" to Res.string.catalog_title_popular_movies,
        "popular - movie" to Res.string.catalog_title_popular_movies,
        "popular - movies" to Res.string.catalog_title_popular_movies,
        "popular - series" to Res.string.catalog_addon_popular_series,
        "popular series" to Res.string.catalog_addon_popular_series,
        "popular anime" to Res.string.catalog_addon_popular_anime,
        "top" to Res.string.catalog_title_top_rated_movies,
        "top - movie" to Res.string.catalog_title_top_rated_movies,
        "top - movies" to Res.string.catalog_title_top_rated_movies,
        "top movies" to Res.string.catalog_title_top_rated_movies,
        "top - series" to Res.string.catalog_addon_top_series,
        "top series" to Res.string.catalog_addon_top_series,
        "top rated series" to Res.string.catalog_addon_top_series,
        "featured" to Res.string.catalog_addon_featured,
        "new" to Res.string.catalog_addon_new_releases,
        "new releases" to Res.string.catalog_addon_new_releases,
        "trending" to Res.string.catalog_title_trending_today,
        "trending now" to Res.string.home_trending,
    )

    private val EXACT_SUBTITLE_RES: Map<String, StringResource> = mapOf(
        // Global Core
        "top trending titles today" to Res.string.catalog_sub_trending_today,
        "most popular movies this week" to Res.string.catalog_sub_trending_movies,
        "global box office hits" to Res.string.catalog_sub_popular_movies,
        "top television & web series" to Res.string.catalog_sub_popular_tv_shows,
        "highest rated by audiences" to Res.string.catalog_sub_top_rated_movies,
        "trending series this week" to Res.string.catalog_sub_binge_worthy_tv,

        // Anime
        "most popular anime series right now" to Res.string.catalog_sub_trending_anime,
        "highest rated anime by viewers" to Res.string.catalog_sub_top_rated_anime,
        "trending japanese animated feature films" to Res.string.catalog_sub_popular_anime_movies,
        "high-energy battles & adventure" to Res.string.catalog_sub_action_shonen_anime,
        "isekai, magic & futuristic worlds" to Res.string.catalog_sub_fantasy_scifi_anime,
        "lighthearted laughs & everyday stories" to Res.string.catalog_sub_comedy_sol_anime,
        "masterpieces of japanese animation" to Res.string.catalog_sub_acclaimed_anime_films,

        // Static Regional Subtitles
        "daily broadcast serials & television shows" to Res.string.catalog_tpl_sub_tv_serials,
        "popular broadcast television serials & daily soaps" to Res.string.catalog_tpl_sub_tv_serials,
        "suspenseful mysteries & investigations" to Res.string.catalog_tpl_sub_thrillers_suspense,
        "best comedies & lighthearted entertainment" to Res.string.catalog_tpl_sub_comedy_hits,
        "popular comedy movies" to Res.string.catalog_tpl_sub_comedy_hits,
        "love & romantic relationships" to Res.string.catalog_tpl_sub_romantic_stories,
        "powerful narratives & character drama" to Res.string.catalog_tpl_sub_drama,
        "entertaining stories for everyone" to Res.string.catalog_tpl_sub_family_entertainment,
        "dark mysteries & detective cases" to Res.string.catalog_tpl_sub_crime_mystery,
        "dark crime sagas & investigative thrillers" to Res.string.catalog_tpl_sub_crime_mystery,
        "speculative fiction & adventures" to Res.string.catalog_tpl_sub_scifi_fantasy,
        "spine-chilling terror & supernatural mysteries" to Res.string.catalog_tpl_sub_horror_supernatural,
        "spine-chilling thrillers & paranormal stories" to Res.string.catalog_tpl_sub_horror_supernatural,
        "exciting journeys & quest sagas" to Res.string.catalog_tpl_sub_adventure_epic,
        "timeless cinematic masterworks" to Res.string.catalog_tpl_sub_all_time_classics,

        // India / South India Specific Subtitles
        "bollywood & hindi blockbusters" to Res.string.catalog_in_sub_bollywood_hits,
        "trending regional blockbusters" to Res.string.catalog_in_sub_trending_regional,
        "pan-india trending releases" to Res.string.catalog_in_sub_pan_india,
        "high-octane mass action" to Res.string.catalog_in_sub_high_octane,
        "high energy action entertainers" to Res.string.catalog_in_sub_high_octane,
        "edge-of-the-seat suspense & crime" to Res.string.catalog_in_sub_edge_suspense,
        "suspense & crime investigations" to Res.string.catalog_in_sub_edge_suspense,
        "laugh-out-loud regional entertainers" to Res.string.catalog_in_sub_laugh_entertainers,
        "heartwarming love & romance" to Res.string.catalog_in_sub_heartwarming_love,
        "memorable love stories & romantic cinema" to Res.string.catalog_in_sub_heartwarming_love,
        "clean family drama & emotional stories" to Res.string.catalog_in_sub_clean_family,
        "family sagas & emotional drama" to Res.string.catalog_in_sub_clean_family,
        "detective stories & investigations" to Res.string.catalog_in_sub_detective_stories,
        "speculative fiction & visual spectacles" to Res.string.catalog_in_sub_speculative_visuals,
        "epic mythologies & speculative science fiction" to Res.string.catalog_in_sub_epic_mythology,
    )

    private val EXACT_EYEBROW_RES: Map<String, StringResource> = mapOf(
        "spotlight" to Res.string.catalog_eyebrow_spotlight,
        "movies" to Res.string.catalog_eyebrow_movies,
        "movie" to Res.string.catalog_eyebrow_movies,
        "popular" to Res.string.catalog_eyebrow_popular,
        "series" to Res.string.catalog_eyebrow_series,
        "tv" to Res.string.catalog_eyebrow_series,
        "top rated" to Res.string.catalog_eyebrow_top_rated,
        "binge" to Res.string.catalog_eyebrow_binge,
        "trending" to Res.string.catalog_eyebrow_trending,
        "web series" to Res.string.catalog_eyebrow_web_series,
        "tv serials" to Res.string.catalog_eyebrow_tv_serials,
        "action" to Res.string.catalog_eyebrow_action,
        "thriller" to Res.string.catalog_eyebrow_thriller,
        "comedy" to Res.string.catalog_eyebrow_comedy,
        "romance" to Res.string.catalog_eyebrow_romance,
        "drama" to Res.string.catalog_eyebrow_drama,
        "family" to Res.string.catalog_eyebrow_family,
        "crime" to Res.string.catalog_eyebrow_crime,
        "sci-fi" to Res.string.catalog_eyebrow_scifi,
        "horror" to Res.string.catalog_eyebrow_horror,
        "adventure" to Res.string.catalog_eyebrow_adventure,
        "classics" to Res.string.catalog_eyebrow_classics,
        "anime" to Res.string.catalog_eyebrow_anime,
        "anime films" to Res.string.catalog_eyebrow_anime_films,
        "animation" to Res.string.catalog_eyebrow_animation,
        "fantasy" to Res.string.catalog_eyebrow_fantasy,
        "documentary" to Res.string.catalog_eyebrow_documentary,
        "war" to Res.string.catalog_eyebrow_war,
        "western" to Res.string.catalog_eyebrow_western,
        "cyberpunk" to Res.string.catalog_eyebrow_cyberpunk,
        "heroes" to Res.string.catalog_eyebrow_heroes,
        "curated" to Res.string.catalog_eyebrow_curated,
    )

    private data class TemplateRule(
        val regex: Regex,
        val templateRes: StringResource,
        val usePlaceForm: Boolean = false,
    )

    private val REGIONAL_TITLE_RULES: List<TemplateRule> = listOf(
        TemplateRule(Regex("^trending in (.+)$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_trending_in, usePlaceForm = true),
        TemplateRule(Regex("^popular (.+) movies$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_popular_movies),
        TemplateRule(Regex("^popular (.+) web series$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_popular_web_series),
        TemplateRule(Regex("^trending (.+) web series$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_trending_series),
        TemplateRule(Regex("^trending (.+) series$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_trending_series),
        TemplateRule(Regex("^popular (.+) series$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_popular_series),
        TemplateRule(Regex("^top rated (.+) series$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_top_rated_series),
        TemplateRule(Regex("^(.+) television serials$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_tv_serials),
        TemplateRule(Regex("^top rated (.+) cinema$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_top_rated_cinema),
        TemplateRule(Regex("^(.+) action blockbusters$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_action_blockbusters),
        TemplateRule(Regex("^(.+) thrillers & suspense$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_thrillers_suspense),
        TemplateRule(Regex("^(.+) comedy hits$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_comedy_hits),
        TemplateRule(Regex("^(.+) romantic stories$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_romantic_stories),
        TemplateRule(Regex("^(.+) family entertainment$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_family_entertainment),
        TemplateRule(Regex("^(.+) crime & mystery$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_crime_mystery),
        TemplateRule(Regex("^(.+) sci-fi & fantasy$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_scifi_fantasy),
        TemplateRule(Regex("^(.+) horror & supernatural$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_horror_supernatural),
        TemplateRule(Regex("^(.+) adventure & epic stories$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_adventure_epic),
        TemplateRule(Regex("^all-time (.+) classics$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_all_time_classics),
        TemplateRule(Regex("^(.+) drama$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_drama),
    )

    private val REGIONAL_SUBTITLE_RULES: List<TemplateRule> = listOf(
        TemplateRule(Regex("^top trending (.+) releases$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_sub_trending_in, usePlaceForm = true),
        TemplateRule(Regex("^most watched (.+) films$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_sub_popular_movies),
        TemplateRule(Regex("^top rated (.+) ott originals & web series$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_sub_popular_web_series),
        TemplateRule(Regex("^trending (.+) ott originals & web series$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_sub_popular_web_series),
        TemplateRule(Regex("^trending (.+) web series right now$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_sub_trending_series),
        TemplateRule(Regex("^trending (.+) series right now$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_sub_trending_series),
        TemplateRule(Regex("^top rated (.+) television & series$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_sub_popular_series),
        TemplateRule(Regex("^highest rated (.+) web & tv series$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_sub_top_rated_series),
        TemplateRule(Regex("^highest rated (.+) series$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_sub_top_rated_series),
        TemplateRule(Regex("^critically acclaimed (.+) titles$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_sub_top_rated_cinema),
        TemplateRule(Regex("^critically acclaimed (.+) (?:films|cinema)$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_sub_top_rated_cinema),
        TemplateRule(Regex("^all-time highest rated (.+) films$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_sub_top_rated_cinema),
        TemplateRule(Regex("^highest rated (.+) movies$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_sub_top_rated_cinema),
        TemplateRule(Regex("^action & thrillers from (.+)$", RegexOption.IGNORE_CASE), Res.string.catalog_tpl_sub_action_blockbusters, usePlaceForm = true),
    )

    private val STATIC_REGIONAL_SUBTITLE_OVERRIDES: Map<String, Pair<StringResource, Pair<String, Boolean>>> = mapOf(
        "tollywood blockbusters & releases" to (Res.string.catalog_tpl_sub_popular_movies to ("telugu" to false)),
        "top telugu cinema & action hits" to (Res.string.catalog_tpl_sub_popular_movies to ("telugu" to false)),
        "kollywood celebrated cinema" to (Res.string.catalog_tpl_sub_popular_movies to ("tamil" to false)),
        "kollywood blockbusters & stories" to (Res.string.catalog_tpl_sub_popular_movies to ("tamil" to false)),
        "sandalwood hits & mass cinema" to (Res.string.catalog_tpl_sub_popular_movies to ("kannada" to false)),
        "regional ott originals & streaming series" to (Res.string.catalog_tpl_sub_popular_web_series to ("south indian" to false)),
    )

    private fun resolveRegionRes(
        rawRegion: String,
        usePlaceForm: Boolean,
    ): StringResource? {
        val key = rawRegion.trim().lowercase()
        val res = REGION_LOOKUP[key] ?: return null
        return if (usePlaceForm) res.placeRes else res.adjRes
    }

    internal fun titleText(rawTitle: String): LocalizedCatalogText {
        val trimmed = rawTitle.trim()
        if (trimmed.isEmpty()) return LocalizedCatalogText.Raw(rawTitle)
        val lower = trimmed.lowercase()

        EXACT_TITLE_RES[lower]?.let { return LocalizedCatalogText.Resource(it) }

        for (rule in REGIONAL_TITLE_RULES) {
            val match = rule.regex.matchEntire(trimmed) ?: continue
            val regionToken = match.groupValues[1]
            val regionRes = resolveRegionRes(regionToken, rule.usePlaceForm) ?: continue
            return LocalizedCatalogText.Template(rule.templateRes, regionRes)
        }
        return LocalizedCatalogText.Raw(rawTitle)
    }

    internal fun subtitleText(rawSubtitle: String?): LocalizedCatalogText? {
        val trimmed = rawSubtitle?.trim() ?: return null
        if (trimmed.isEmpty()) return LocalizedCatalogText.Raw(rawSubtitle)
        val lower = trimmed.lowercase()

        EXACT_SUBTITLE_RES[lower]?.let { return LocalizedCatalogText.Resource(it) }

        STATIC_REGIONAL_SUBTITLE_OVERRIDES[lower]?.let { (tplRes, regionSpec) ->
            val regionRes = resolveRegionRes(regionSpec.first, regionSpec.second)
            if (regionRes != null) return LocalizedCatalogText.Template(tplRes, regionRes)
        }

        for (rule in REGIONAL_SUBTITLE_RULES) {
            val match = rule.regex.matchEntire(trimmed) ?: continue
            val regionToken = match.groupValues[1]
            val regionRes = resolveRegionRes(regionToken, rule.usePlaceForm) ?: continue
            return LocalizedCatalogText.Template(rule.templateRes, regionRes)
        }
        return LocalizedCatalogText.Raw(rawSubtitle)
    }

    internal fun eyebrowText(rawEyebrow: String?): LocalizedCatalogText? {
        val trimmed = rawEyebrow?.trim() ?: return null
        if (trimmed.isEmpty()) return LocalizedCatalogText.Raw(rawEyebrow)
        val lower = trimmed.lowercase()
        EXACT_EYEBROW_RES[lower]?.let { return LocalizedCatalogText.Resource(it) }
        return LocalizedCatalogText.Raw(rawEyebrow)
    }
}

/** Pure localizer result: raw passthrough, plain resource, or template + region resource. */
internal sealed interface LocalizedCatalogText {
    data class Raw(val value: String) : LocalizedCatalogText
    data class Resource(val res: StringResource) : LocalizedCatalogText
    data class Template(val res: StringResource, val regionRes: StringResource) : LocalizedCatalogText
}

@Composable
private fun LocalizedCatalogText.resolve(): String = when (this) {
    is LocalizedCatalogText.Raw -> value
    is LocalizedCatalogText.Resource -> stringResource(res)
    // Templates without %1$s ignore the extra arg (same as Android getString(id, arg)).
    is LocalizedCatalogText.Template -> stringResource(res, stringResource(regionRes))
}

@Composable
fun rememberLocalizedCatalogHeader(row: CatalogRow): LocalizedCatalogHeader {
    val texts = remember(row.title, row.subtitle, row.eyebrow) {
        Triple(
            HomeCatalogLocalizer.titleText(row.title),
            HomeCatalogLocalizer.subtitleText(row.subtitle),
            HomeCatalogLocalizer.eyebrowText(row.eyebrow),
        )
    }
    return LocalizedCatalogHeader(
        title = texts.first.resolve(),
        subtitle = texts.second?.resolve(),
        eyebrow = texts.third?.resolve(),
    )
}
