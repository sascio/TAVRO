package com.tavro.core.network

import com.tavro.core.aniskip.AniSkipClient
import com.tavro.core.subtitle.external.SubDlClient
import com.tavro.core.telemetry.FeedbackHubClient
import com.tavro.core.telemetry.FeedbackKind
import com.tavro.core.telemetry.FeedbackSubmitRequest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Wave 1 clients on a fake [TavroHttp]: proves the migrated parsing /
 * mapping / status handling is unchanged without touching the network.
 * Real transport (Ktor over the preconfigured OkHttp clients) is a
 * separate CI/device claim, not asserted here.
 */
class Wave1ClientsTest {

    private class FakeHttp(
        private val handler: (TavroHttpRequest) -> TavroHttpResponse,
    ) : TavroHttp {
        val requests = mutableListOf<TavroHttpRequest>()
        override suspend fun execute(request: TavroHttpRequest): TavroHttpResponse {
            requests += request
            return handler(request)
        }
    }

    private fun jsonResponse(status: Int, body: String) = TavroHttpResponse(
        statusCode = status,
        headers = mapOf("Content-Type" to listOf("application/json")),
        body = body.encodeToByteArray(),
        finalUrl = null,
    )

    @Test
    fun aniSkipParsesOpAndEdIntervals() = runBlocking {
        val http = FakeHttp {
            jsonResponse(
                200,
                """{"found":true,"results":[
                    {"skipType":"op","interval":{"startTime":12.5,"endTime":97.5},"episodeLength":1440.0},
                    {"skipType":"ed","interval":{"startTime":1350.0,"endTime":1440.0},"episodeLength":1440.0}
                ]}""",
            )
        }
        val result = AniSkipClient(http).getSkipTimes(malId = 123L, episodeNumber = 4)
        assertTrue(result.isSuccess)
        val stamps = result.getOrThrow()
        assertEquals(12.5, stamps.introStartSeconds!!, 0.01)
        assertEquals(97.5, stamps.introEndSeconds!!, 0.01)
        assertEquals(1350.0, stamps.outroStartSeconds!!, 0.01)
        assertEquals(1440.0, stamps.outroEndSeconds!!, 0.01)
        assertEquals(
            "https://api.aniskip.com/v2/skip-times/123/4?types=op&types=ed&episodeLength=0",
            http.requests.single().url,
        )
    }

    @Test
    fun aniSkipNonSuccessIsFailureWithStatus() = runBlocking {
        val http = FakeHttp { jsonResponse(404, """{"found":false,"results":[]}""") }
        val result = AniSkipClient(http).getSkipTimes(malId = 1L, episodeNumber = 1)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("404"))
    }

    @Test
    fun subDlMapsTracksAndBuildsSameQuery() = runBlocking {
        val http = FakeHttp {
            jsonResponse(
                200,
                """{"status":true,"subtitles":[
                    {"release_name":"Movie.2024.1080p","name":"a.srt","lang":"en",
                     "author":"x","url":"/subtitle/abc","hearing_impaired":false}
                ]}""",
            )
        }
        val result = SubDlClient(apiKey = "test-key", http = http)
            .searchSubtitles(tmdbId = "42", type = "movie", language = "en")
        assertTrue(result.isSuccess)
        val track = result.getOrThrow().single()
        assertEquals("https://dl.subdl.com/subtitle/abc", track.url)
        assertEquals("EN - Movie.2024.1080p", track.language)
        val url = http.requests.single().url
        assertTrue(url.startsWith("https://api.subdl.com/api/v1/subtitles?api_key=test-key"))
        assertTrue(url.contains("&tmdb_id=42"))
        assertTrue(url.contains("&type=movie"))
        assertTrue(url.contains("&languages=en"))
    }

    @Test
    fun subDlNonSuccessIsFailureWithStatus() = runBlocking {
        val http = FakeHttp { jsonResponse(429, "{}") }
        val result = SubDlClient(apiKey = "test-key", http = http)
            .searchSubtitles(tmdbId = "42")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("429"))
    }

    @Test
    fun feedbackHubStaysUnconfiguredWithoutWorkerUrl() = runBlocking {
        // WORKER_BASE_URL is blank in the shipped app: every entry point
        // must keep short-circuiting exactly as before the migration,
        // without any transport call.
        assertTrue(FeedbackHubClient.WORKER_BASE_URL.isBlank())
        val submit = FeedbackHubClient.submitFeedback(
            FeedbackSubmitRequest(kind = FeedbackKind.BUG.wireName, title = "t", body = "b"),
        )
        assertTrue(submit.isFailure)
        val links = FeedbackHubClient.fetchEcosystemLinks()
        assertEquals(links.discord, links.telegram) // shipped defaults
        assertTrue(links.githubIssues.contains("/issues"))
    }
}
