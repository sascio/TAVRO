package com.tavro.player

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import platform.Foundation.NSTemporaryDirectory
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fwrite
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Phase 2 contract tests for the iOS engine skeleton. These run on the iOS
 * simulator in CI and deliberately avoid network/playback: they pin the
 * synchronous DRM gate, honest capabilities and release semantics that
 * failover and hero surfaces depend on.
 */
class IosTavroPlayerTest {

    @Test
    fun widevineSourceIsRejectedSynchronously() {
        val player = IosTavroPlayer(PlaybackMode.MAIN)
        val outcome = player.load(
            PlaybackRequest(
                url = "https://example.invalid/manifest.mpd",
                drm = PlayerDrm(scheme = DrmScheme.WIDEVINE, licenseUrl = "https://example.invalid/lic"),
            ),
        )
        val rejected = assertIs<PlayerLoadOutcome.Rejected>(outcome)
        assertEquals(PlayerErrorKind.DRM_UNSUPPORTED, rejected.error.kind)
        assertEquals(PlayerErrorAction.TRY_NEXT_SOURCE, rejected.error.suggestedAction)
        assertEquals(PlaybackPhase.ERROR, player.state.value.phase)
        player.release()
    }

    @Test
    fun playReadyAndClearKeySourcesAreRejectedSynchronously() {
        val player = IosTavroPlayer(PlaybackMode.HERO_HOME)
        listOf(DrmScheme.PLAYREADY, DrmScheme.CLEARKEY, DrmScheme.FAIRPLAY, DrmScheme.UNKNOWN)
            .forEach { scheme ->
                val outcome = player.load(
                    PlaybackRequest(
                        url = "https://example.invalid/stream",
                        drm = PlayerDrm(scheme = scheme, licenseUrl = "https://example.invalid/lic"),
                    ),
                )
                assertIs<PlayerLoadOutcome.Rejected>(outcome, "scheme $scheme must be rejected on iOS v1")
            }
        player.release()
    }

    @Test
    fun capabilitiesAreHonestForV1() {
        val caps = IosTavroPlayer(PlaybackMode.MAIN).capabilities
        assertFalse(caps.pictureInPicture)
        assertFalse(caps.dialogueBoost)
        assertFalse(caps.nightModeDrc)
        assertFalse(caps.subtitleStyling)
        assertTrue(caps.separateAudioStream)
        assertEquals(DrmCapabilities.NONE, caps.drm)
    }

    @Test
    fun releaseIsIdempotentAndLaterLoadsAreRejected() {
        val player = IosTavroPlayer(PlaybackMode.AMBIENT)
        player.release()
        player.release()
        val outcome = player.load(PlaybackRequest(url = "https://example.invalid/a.mp4"))
        assertIs<PlayerLoadOutcome.Rejected>(outcome)
        // Commands after release are no-ops, never crashes.
        player.play()
        player.pause()
        player.stop()
        assertFalse(player.requestPictureInPicture())
    }

    @Test
    fun factoryCreatesOneInstancePerSurface() {
        val factory = IosTavroPlayerFactory()
        val hero = factory.create(PlaybackMode.HERO_HOME)
        val main = factory.create(PlaybackMode.MAIN)
        assertEquals(PlaybackMode.HERO_HOME, hero.mode)
        assertEquals(PlaybackMode.MAIN, main.mode)
        hero.release()
        main.release()
    }

    @Test
    fun trackMappingBuildsAudioSubtitleAndQualityLists() {
        val mapped = MpvMapping.mapTracks(
            listOf(
                MpvTrackEntry(1, "video", demuxHeight = 720, demuxBitrate = 1_500_000, selected = true),
                MpvTrackEntry(2, "video", demuxHeight = 1080, demuxBitrate = 4_000_000),
                MpvTrackEntry(3, "audio", title = "Hindi", lang = "hi", selected = true),
                MpvTrackEntry(4, "audio", lang = "en"),
                MpvTrackEntry(5, "sub", lang = "en", external = true, selected = true),
            ),
        )
        assertEquals(listOf("3", "4"), mapped.audioTracks.map { it.id })
        assertEquals("Hindi", mapped.audioTracks[0].label)
        assertEquals(SubtitleOrigin.EXTERNAL, mapped.subtitleTracks.single().origin)
        assertEquals("5", mapped.selectedSubtitleId)
        assertEquals(PlayerVideoQuality.AUTO_ID, mapped.qualities.first().id)
        assertEquals(listOf(1080, 720), mapped.qualities.drop(1).map { it.height })
    }

    @Test
    fun errorMappingClassifiesHttpNetworkAndContainer() {
        val http = MpvMapping.mapError(
            -13, listOf("HTTP error 403 Forbidden"), "https://x.invalid/v", "loading failed",
        )
        assertEquals(PlayerErrorKind.HTTP, http.kind)
        assertEquals(403, http.httpStatusCode)
        assertEquals(
            PlayerErrorKind.NETWORK,
            MpvMapping.mapError(-13, emptyList(), "https://x.invalid/v", "loading failed").kind,
        )
        assertEquals(
            PlayerErrorKind.CONTAINER_UNSUPPORTED,
            MpvMapping.mapError(-17, emptyList(), "https://x.invalid/v", "unknown format").kind,
        )
        assertEquals(
            PlayerErrorKind.CODEC_UNSUPPORTED,
            MpvMapping.mapError(-18, emptyList(), null, "unsupported").kind,
        )
    }

    @Test
    fun multipleHeroInstancesAreIsolated() {
        val home = IosTavroPlayer(PlaybackMode.HERO_HOME)
        val details = IosTavroPlayer(PlaybackMode.HERO_DETAILS)
        val rejected = home.load(
            PlaybackRequest(
                url = "https://example.invalid/m.mpd",
                drm = PlayerDrm(scheme = DrmScheme.WIDEVINE),
            ),
        )
        assertIs<PlayerLoadOutcome.Rejected>(rejected)
        assertEquals(PlaybackPhase.ERROR, home.state.value.phase)
        assertEquals(PlaybackPhase.IDLE, details.state.value.phase)
        home.release()
        // Releasing one hero must not disturb the other.
        details.setMuted(true)
        assertTrue(details.state.value.muted)
        details.release()
    }

    /**
     * Phase 3 adaptive pairing in the simulator: separate audio file paired
     * via `audio-file` must surface as its own audio track next to the main
     * file's track. Local silent WAVs, no network.
     */
    @OptIn(ExperimentalForeignApi::class)
    @Test
    fun separateAudioPairSurfacesAsAudioTrack() {
        val main = writeSilentWav("tavro-pair-main.wav", seconds = 30)
        val pair = writeSilentWav("tavro-pair-audio.wav", seconds = 30)
        val player = IosTavroPlayer(PlaybackMode.HERO_DETAILS)
        val outcome = player.load(
            PlaybackRequest.heroTrailer(url = main, audioUrl = pair),
        )
        if (outcome !is PlayerLoadOutcome.Accepted) {
            throw AssertionError("pair load not accepted: outcome=$outcome state=${player.state.value}")
        }
        runBlocking {
            repeat(100) {
                if (player.state.value.audioTracks.size >= 2) return@runBlocking
                delay(100)
            }
        }
        val state = player.state.value
        if (state.audioTracks.size < 2) {
            throw AssertionError("expected paired audio track (>=2), state=$state")
        }
        if (!state.muted) {
            throw AssertionError("hero trailer must stay muted, state=$state")
        }
        player.release()
    }

    /** Phase 5 hardening: repeated create/load/release must not leak or crash. */
    @Test
    fun createLoadReleaseCyclesAreStable() {
        val wav = writeSilentWav("tavro-cycle.wav", seconds = 30)
        repeat(10) {
            val player = IosTavroPlayer(PlaybackMode.HERO_HOME)
            assertIs<PlayerLoadOutcome.Accepted>(
                player.load(PlaybackRequest.heroTrailer(url = wav)),
            )
            player.detachSurface()
            player.release()
            player.release()
        }
    }


    private fun awaitState(
        player: IosTavroPlayer,
        timeoutMs: Long = 5_000,
        condition: (PlayerState) -> Boolean,
    ): PlayerState = runBlocking {
        var waited = 0L
        while (!condition(player.state.value) && waited < timeoutMs) {
            delay(100); waited += 100
        }
        player.state.value
    }

    @Test
    fun failoverFromWidevineToPlayableSourceOnSameInstance() {
        val wav = writeSilentWav("tavro-failover.wav", seconds = 30)
        val player = IosTavroPlayer(PlaybackMode.MAIN)
        val rejected = assertIs<PlayerLoadOutcome.Rejected>(
            player.load(PlaybackRequest(
                url = "https://example.invalid/manifest.mpd",
                drm = PlayerDrm(scheme = DrmScheme.WIDEVINE, licenseUrl = "https://example.invalid/lic"),
            )),
        )
        assertEquals(PlayerErrorAction.TRY_NEXT_SOURCE, rejected.error.suggestedAction)
        assertIs<PlayerLoadOutcome.Accepted>(player.load(PlaybackRequest(url = wav, isLocalFile = true)))
        val state = awaitState(player) {
            it.phase == PlaybackPhase.PLAYING || it.phase == PlaybackPhase.BUFFERING
        }
        assertTrue(state.error == null, "failover must clear error, state=$state")
        assertTrue(
            state.phase == PlaybackPhase.PLAYING || state.phase == PlaybackPhase.BUFFERING,
            "fallback must start, state=$state",
        )
        player.release()
    }

    @Test
    fun drmRejectWhilePlayingStopsPreviousSource() {
        val wav = writeSilentWav("tavro-drm-stop.wav", seconds = 30)
        val player = IosTavroPlayer(PlaybackMode.MAIN)
        assertIs<PlayerLoadOutcome.Accepted>(player.load(PlaybackRequest(url = wav, isLocalFile = true)))
        awaitState(player) { it.phase == PlaybackPhase.PLAYING || it.phase == PlaybackPhase.BUFFERING }
        assertIs<PlayerLoadOutcome.Rejected>(
            player.load(PlaybackRequest(
                url = "https://example.invalid/m.mpd",
                drm = PlayerDrm(scheme = DrmScheme.PLAYREADY),
            )),
        )
        assertEquals(PlaybackPhase.ERROR, player.state.value.phase)
        assertFalse(player.state.value.playWhenReady)
        player.release()
    }

    @OptIn(ExperimentalForeignApi::class)
    private fun writeTextFile(name: String, content: String): String {
        val path = NSTemporaryDirectory() + name
        val bytes = content.encodeToByteArray()
        val fp = fopen(path, "wb") ?: error("cannot open $path")
        bytes.usePinned { fwrite(it.addressOf(0), 1uL, bytes.size.toULong(), fp) }
        fclose(fp)
        return path
    }

    @Test
    fun externalSubtitleAppIdSelectsWithoutDuplicates() {
        val wav = writeSilentWav("tavro-sub-main.wav", seconds = 30)
        val srt = writeTextFile("tavro-sub-en.srt", "1\n00:00:00,000 --> 00:00:05,000\nHello\n\n")
        val player = IosTavroPlayer(PlaybackMode.MAIN)
        assertIs<PlayerLoadOutcome.Accepted>(
            player.load(PlaybackRequest(
                url = wav, isLocalFile = true,
                externalSubtitles = listOf(
                    ExternalSubtitle(id = "en-1", url = srt, language = "en", label = "English"),
                ),
            )),
        )
        val loaded = awaitState(player) {
            it.subtitleTracks.any { t -> t.origin == SubtitleOrigin.EXTERNAL && t.id != "en-1" }
        }
        assertEquals(
            1, loaded.subtitleTracks.count { it.origin == SubtitleOrigin.EXTERNAL },
            "same sub must not appear twice, state=$loaded",
        )
        player.selectSubtitleTrack("en-1")
        assertEquals("en-1", player.state.value.selectedSubtitleId)
        player.selectSubtitleTrack(null)
        assertEquals(null, player.state.value.selectedSubtitleId)
        player.release()
    }

    @Test
    fun qualityAutoSelectionSurvivesTrackRefresh() {
        val entries = listOf(
            MpvTrackEntry(id = 1, type = "video", selected = true, demuxHeight = 720, demuxBitrate = 2_000_000),
            MpvTrackEntry(id = 2, type = "video", demuxHeight = 360, demuxBitrate = 800_000),
        )
        val auto = MpvMapping.mapTracks(entries, autoSelected = true)
        assertTrue(auto.qualities.single { it.isAuto }.isSelected, "AUTO selected: ${auto.qualities}")
        assertTrue(auto.qualities.none { !it.isAuto && it.isSelected })
        val manual = MpvMapping.mapTracks(entries, autoSelected = false)
        assertFalse(manual.qualities.single { it.isAuto }.isSelected)
        // F13: bare status lines + no false NETWORK on plain "Connection".
        assertEquals(403, MpvMapping.mapError(-13, listOf("HTTP/1.1 403 Forbidden"), null, "x").httpStatusCode)
        assertEquals(404, MpvMapping.mapError(-13, listOf("404 Not Found"), null, "x").httpStatusCode)
        assertEquals(
            PlayerErrorKind.UNKNOWN,
            MpvMapping.mapError(-13, listOf("Connection established"), null, "x").kind,
        )
    }

    @Test
    fun stopThenLateEventsDoNotResurrectState() {
        val wav = writeSilentWav("tavro-stop.wav", seconds = 30)
        val player = IosTavroPlayer(PlaybackMode.MAIN)
        assertIs<PlayerLoadOutcome.Accepted>(player.load(PlaybackRequest(url = wav, isLocalFile = true)))
        awaitState(player) { it.phase == PlaybackPhase.PLAYING || it.phase == PlaybackPhase.BUFFERING }
        player.stop()
        assertEquals(PlaybackPhase.IDLE, player.state.value.phase)
        runBlocking { delay(800) }
        assertEquals(
            PlaybackPhase.IDLE, player.state.value.phase,
            "late events must not resurrect, state=${player.state.value}",
        )
        assertFalse(player.state.value.playWhenReady)
        player.release()
    }

    @Test
    fun pauseFromIdleIsNoOp() {
        val player = IosTavroPlayer(PlaybackMode.MAIN)
        player.pause()
        assertEquals(PlaybackPhase.IDLE, player.state.value.phase)
        player.release()
    }

    @Test
    fun staleHeadersClearedOnSecondLoad() {
        val wav = writeSilentWav("tavro-headers.wav", seconds = 30)
        val player = IosTavroPlayer(PlaybackMode.MAIN)
        assertIs<PlayerLoadOutcome.Accepted>(
            player.load(PlaybackRequest(
                url = wav, isLocalFile = true,
                headers = mapOf("Referer" to "https://example.invalid/", "Authorization" to "Bearer secret"),
            )),
        )
        assertTrue(
            player.debugHttpHeaderFields()?.contains("secret") == true,
            "first load headers set, got=${player.debugHttpHeaderFields()}",
        )
        assertIs<PlayerLoadOutcome.Accepted>(player.load(PlaybackRequest(url = wav, isLocalFile = true)))
        val cleared = player.debugHttpHeaderFields()
        assertTrue(
            cleared.isNullOrEmpty() || !cleared.contains("secret"),
            "second load must not inherit auth, got=$cleared",
        )
        player.release()
    }

    @OptIn(ExperimentalForeignApi::class)
    private fun writeSilentWav(name: String, seconds: Int = 1): String {
        val sampleRate = 8000
        val dataSize = sampleRate * 2 * seconds // mono 16-bit silence
        val bytes = ByteArray(44 + dataSize)
        fun putAscii(offset: Int, text: String) {
            text.forEachIndexed { i, c -> bytes[offset + i] = c.code.toByte() }
        }
        fun putInt(offset: Int, value: Int) {
            for (i in 0..3) bytes[offset + i] = (value shr (8 * i)).toByte()
        }
        fun putShort(offset: Int, value: Int) {
            for (i in 0..1) bytes[offset + i] = (value shr (8 * i)).toByte()
        }
        putAscii(0, "RIFF"); putInt(4, 36 + dataSize); putAscii(8, "WAVE")
        putAscii(12, "fmt "); putInt(16, 16); putShort(20, 1); putShort(22, 1)
        putInt(24, sampleRate); putInt(28, sampleRate * 2); putShort(32, 2); putShort(34, 16)
        putAscii(36, "data"); putInt(40, dataSize)
        val path = NSTemporaryDirectory() + name
        val file = fopen(path, "wb")
        assertTrue(file != null, "could not open $path")
        val written = bytes.usePinned {
            fwrite(it.addressOf(0), 1uL, bytes.size.toULong(), file)
        }
        fclose(file)
        assertEquals(bytes.size.toULong(), written, "short write to $path")
        return path
    }
}
