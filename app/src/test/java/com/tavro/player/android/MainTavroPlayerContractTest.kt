package com.tavro.player.android

import com.tavro.player.BufferingProfile
import com.tavro.player.DialogueBoostLevel
import com.tavro.player.DrmScheme
import com.tavro.player.ExternalSubtitle
import com.tavro.player.PlaybackMetadata
import com.tavro.player.PlaybackRequest
import com.tavro.player.PlayerDrm
import com.tavro.player.PlayerContainer
import com.tavro.player.PlayerErrorAction
import com.tavro.player.PlayerErrorKind
import com.tavro.player.PlayerLoadGenerationGuard
import com.tavro.player.PlayerLoadHandler
import com.tavro.player.PlayerLoadOutcome
import com.tavro.player.PlayerLoadTicket
import com.tavro.player.SubtitleOrigin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contract tests for slices S3a/S3b (main player behind the contract).
 *
 * S3a wraps the ViewModel-owned engine for surface binding, play/pause,
 * speed, aspect state and the state snapshot. S3b routes the final seek
 * dispatch through the adapter, with the ViewModel's duration-fallback
 * chain carried into the clamp; debounce, pending-target accumulation and
 * resume guard stay in the ViewModel. Everything else — load, tracks,
 * qualities, subtitles, PiP, dialogue boost, night DRC, decoder mode —
 * still lives in the ViewModel/activity, so these tests pin the honesty
 * boundary (no capability true before its slice implements it, contract
 * load rejected untouched without suggesting failover), the seek
 * arithmetic parity (fallback precedence, clamp, relative accumulation)
 * and the S3c tracks/qualities dispatch parity (override, clear, stale
 * index, height window, language fallback, server-switch refusal) and
 * the S3d subtitle dispatch parity (disable, embedded override,
 * unsupported refusal, preferred-language fallback, state mirror,
 * delay sign), the S3b-load load dispatch (generation guard,
 * stale-outcome rejection, deferred-seek plan, request mirror) and
 * the load-binding slice (construction-bound bare load accept/reject
 * boundary, generation-at-dispatch decision) and the state-ownership
 * first step (screen reads video size from PlayerState, surface gate
 * on instance version, getPlayer() gone — keep-last-size and
 * stays-mounted quirks pinned, not fixed), the S3e DSP slice
 * (dialogue boost / night DRC dispatch through a construction-bound
 * handler, capability flags true only on a bound instance) and the
 * PiP activity-result slice (handler bound only behind the system
 * feature gate, platform result returned verbatim, actual mode
 * mirrored into PlayerState on change only; decoder still false —
 * its shipped shape does not fit the contract yet, pinned in the
 * plan doc, not forced).
 * Extraction, labels, preference auto-select, the unified
 * quality list, the subtitle-mode resolver, the cue engine and all
 * styling stay ViewModel policy; subtitleStyling stays false. Engine
 * playback itself is device
 * verification, not a unit test.
 */
class MainTavroPlayerContractTest {

    @Test
    fun capabilitiesDeclareNothingNotYetImplemented() {
        val capabilities = MainTavroPlayer.MAIN_CAPABILITIES
        assertFalse(capabilities.pictureInPicture)
        assertFalse(capabilities.dialogueBoost)
        assertFalse(capabilities.nightModeDrc)
        assertFalse(capabilities.decoderModeSelection)
        assertFalse(capabilities.subtitleStyling)
        assertFalse(capabilities.separateAudioStream)
        assertFalse(capabilities.drm.widevine)
        assertFalse(capabilities.drm.playReady)
        assertFalse(capabilities.drm.fairPlay)
        assertFalse(capabilities.drm.clearKeyLocalKeys)
        assertFalse(capabilities.drm.clearKeyLicenseUrl)
        assertFalse(capabilities.drm.clearKeyInHls)
    }

    @Test
    fun dspCapabilitiesFlipOnlyOnHandlerBoundInstance() {
        // S3e: binding the DSP handler is the implementation, so the
        // two flags are true exactly there — and nothing else flips.
        val bound = mainCapabilities(dspBound = true)
        assertTrue(bound.dialogueBoost)
        assertTrue(bound.nightModeDrc)
        assertFalse(bound.pictureInPicture)
        assertFalse(bound.decoderModeSelection)
        assertFalse(bound.subtitleStyling)
        assertFalse(bound.separateAudioStream)
        assertFalse(bound.drm.widevine)
        assertFalse(bound.drm.playReady)
        assertFalse(bound.drm.fairPlay)
        assertFalse(bound.drm.clearKeyLocalKeys)
        assertFalse(bound.drm.clearKeyLicenseUrl)
        assertFalse(bound.drm.clearKeyInHls)
        // The unbound value the companion exposes stays all-false.
        assertEquals(mainCapabilities(dspBound = false), MainTavroPlayer.MAIN_CAPABILITIES)
    }

    @Test
    fun dspDispatchForwardsVerbatimOnceWhenBoundAndLive() {
        val calls = mutableListOf<String>()
        val handler = object : MainDspHandler {
            override fun setDialogueBoost(level: DialogueBoostLevel) {
                calls += "boost:$level"
            }

            override fun setNightModeDrc(enabled: Boolean) {
                calls += "night:$enabled"
            }
        }
        assertTrue(dispatchMainDialogueBoost(false, handler, DialogueBoostLevel.MEDIUM))
        assertTrue(dispatchMainNightModeDrc(false, handler, true))
        assertTrue(dispatchMainDialogueBoost(false, handler, DialogueBoostLevel.OFF))
        assertTrue(dispatchMainNightModeDrc(false, handler, false))
        assertEquals(
            listOf("boost:MEDIUM", "night:true", "boost:OFF", "night:false"),
            calls,
        )
    }

    @Test
    fun dspDispatchIsHonestNoOpWhenReleasedOrUnbound() {
        var calls = 0
        val handler = object : MainDspHandler {
            override fun setDialogueBoost(level: DialogueBoostLevel) {
                calls++
            }

            override fun setNightModeDrc(enabled: Boolean) {
                calls++
            }
        }
        assertFalse(dispatchMainDialogueBoost(true, handler, DialogueBoostLevel.HIGH))
        assertFalse(dispatchMainNightModeDrc(true, handler, true))
        assertFalse(dispatchMainDialogueBoost(false, null, DialogueBoostLevel.HIGH))
        assertFalse(dispatchMainNightModeDrc(false, null, true))
        assertEquals(0, calls)
    }

    @Test
    fun dialogueBoostLevelsKeepShippedGains() {
        // Shipped UI levels are 0/+3/+6/+9 dB (gainMb 0/300/600/900);
        // the contract enum must keep carrying exactly those gains so
        // the ViewModel mapping cannot drift from the DSP math.
        assertEquals(0, DialogueBoostLevel.OFF.gainDb)
        assertEquals(3, DialogueBoostLevel.LOW.gainDb)
        assertEquals(6, DialogueBoostLevel.MEDIUM.gainDb)
        assertEquals(9, DialogueBoostLevel.HIGH.gainDb)
        assertEquals(4, DialogueBoostLevel.entries.size)
    }

    @Test
    fun pipCapabilityFlipsOnlyOnFeatureGatedBoundInstance() {
        // PiP slice: the feature gate decides binding, binding flips
        // the flag, and nothing else flips with it.
        assertTrue(mainPipFeatureGate(systemFeatureSupported = true))
        assertFalse(mainPipFeatureGate(systemFeatureSupported = false))
        val bound = mainCapabilities(dspBound = false, pipBound = true)
        assertTrue(bound.pictureInPicture)
        assertFalse(bound.dialogueBoost)
        assertFalse(bound.nightModeDrc)
        assertFalse(bound.decoderModeSelection)
        assertFalse(bound.subtitleStyling)
        assertFalse(bound.separateAudioStream)
        assertFalse(bound.drm.widevine)
        // DSP binding alone never claims PiP, and vice versa.
        assertFalse(mainCapabilities(dspBound = true).pictureInPicture)
        assertEquals(
            mainCapabilities(dspBound = false, pipBound = false),
            MainTavroPlayer.MAIN_CAPABILITIES,
        )
    }

    @Test
    fun pipDispatchReturnsPlatformResultVerbatimOnce() {
        var calls = 0
        var platformAnswer = true
        val handler = object : MainPipHandler {
            override fun requestPictureInPicture(): Boolean {
                calls++
                return platformAnswer
            }
        }
        assertTrue(dispatchMainPictureInPicture(false, handler))
        // A refused entry stays refused — never invented into success.
        platformAnswer = false
        assertFalse(dispatchMainPictureInPicture(false, handler))
        assertEquals(2, calls)
    }

    @Test
    fun pipDispatchIsHonestFalseWhenReleasedOrUnbound() {
        var calls = 0
        val handler = object : MainPipHandler {
            override fun requestPictureInPicture(): Boolean {
                calls++
                return true
            }
        }
        assertFalse(dispatchMainPictureInPicture(true, handler))
        assertFalse(dispatchMainPictureInPicture(false, null))
        assertEquals(0, calls)
    }

    @Test
    fun pipStateMirrorPublishesOnlyOnActualModeChange() {
        // Entry and exit publish; repeats do not. A successful
        // request alone publishes nothing — only the activity's
        // reported mode change reaches this plan.
        assertTrue(mainPictureInPictureMirror(current = false, reported = true))
        assertTrue(mainPictureInPictureMirror(current = true, reported = false))
        assertFalse(mainPictureInPictureMirror(current = false, reported = false))
        assertFalse(mainPictureInPictureMirror(current = true, reported = true))
    }

    @Test
    fun pipControllerSeamReturnsResultAndPlayerClearKeepsActivityCallback() {
        val controller = com.tavro.ui.player.PipController
        try {
            controller.clearCallbacks()
            // No activity registered: honest false, not invented.
            assertFalse(controller.requestPip())
            controller.onRequestPip = { true }
            assertTrue(controller.requestPip())
            controller.onRequestPip = { false }
            assertFalse(controller.requestPip())
            // Screen dispose clears player callbacks only; the
            // activity request seam survives play/pause toggles.
            controller.onTogglePlayPause = {}
            controller.isPlaying = { true }
            controller.clearPlayerCallbacks()
            assertEquals(null, controller.onTogglePlayPause)
            assertFalse(controller.isPlaying())
            assertFalse(controller.requestPip())
            // Activity destroy path clears everything.
            controller.clearCallbacks()
            assertEquals(null, controller.onRequestPip)
            assertFalse(controller.requestPip())
        } finally {
            controller.clearCallbacks()
            controller.setInPipMode(false)
        }
    }

    @Test
    fun loadRejectionNeverSuggestsFailover() {
        val error = mainLoadNotYetBehindContract()
        assertEquals(PlayerErrorKind.UNKNOWN, error.kind)
        assertEquals(PlayerErrorAction.SHOW_MESSAGE, error.suggestedAction)
        assertEquals("main_load_not_behind_contract", error.platformCode)
    }

    @Test
    fun seekTargetClampsToKnownDuration() {
        assertEquals(0L, clampMainSeekTarget(-5_000L, 60_000L))
        assertEquals(30_000L, clampMainSeekTarget(30_000L, 60_000L))
        assertEquals(60_000L, clampMainSeekTarget(90_000L, 60_000L))
    }

    @Test
    fun seekTargetWithUnknownDurationOnlyFloorsAtZero() {
        // No duration anywhere: the clamp must not invent an upper bound.
        assertEquals(0L, clampMainSeekTarget(-1L, null))
        assertEquals(123_456L, clampMainSeekTarget(123_456L, null))
        assertEquals(123_456L, clampMainSeekTarget(123_456L, 0L))
    }

    @Test
    fun effectiveSeekDurationPrefersEngineThenFallback() {
        // Historical ViewModel chain: engine duration, then progress/UI.
        assertEquals(60_000L, effectiveMainSeekDurationMs(60_000L, 90_000L))
        assertEquals(90_000L, effectiveMainSeekDurationMs(null, 90_000L))
        assertEquals(90_000L, effectiveMainSeekDurationMs(0L, 90_000L))
        assertEquals(null, effectiveMainSeekDurationMs(null, null))
        assertEquals(null, effectiveMainSeekDurationMs(0L, 0L))
        assertEquals(null, effectiveMainSeekDurationMs(-1L, -5L))
    }

    @Test
    fun seekClampsToFallbackWhenEngineReportsNoDuration() {
        // The S3a gap S3b closes: sequential/live engine duration unknown,
        // ViewModel fallback known — routing through the adapter must land
        // on the same target the ViewModel clamp produced.
        val effective = effectiveMainSeekDurationMs(null, 3_600_000L)
        assertEquals(3_600_000L, clampMainSeekTarget(7_200_000L, effective))
        assertEquals(1_800_000L, clampMainSeekTarget(1_800_000L, effective))
    }

    @Test
    fun relativeSeekAccumulatesFromPendingTargetAndClamps() {
        // Rapid skip taps accumulate from the pending target, not the
        // engine position; the 300 ms debounce itself stays ViewModel-side.
        assertEquals(40_000L, mainSeekRelativeTarget(30_000L, 10_000L, 60_000L))
        assertEquals(60_000L, mainSeekRelativeTarget(55_000L, 10_000L, 60_000L))
        assertEquals(0L, mainSeekRelativeTarget(5_000L, -10_000L, 60_000L))
        assertEquals(123_456L, mainSeekRelativeTarget(113_456L, 10_000L, null))
    }

    // S3c tracks/qualities parity. Group shapes: 0=video(3), 1=audio(2),
    // 2=text(1), as a typical adaptive source reports them.
    private val groups = listOf(
        MainTrackGroupShape(isAudio = false, isVideo = true, length = 3),
        MainTrackGroupShape(isAudio = true, isVideo = false, length = 2),
        MainTrackGroupShape(isAudio = false, isVideo = false, length = 1),
    )

    @Test
    fun audioValidIndexOverridesWithPreferredLanguage() {
        val plan = mainAudioTrackPlan(
            MainAudioTrackDescriptor(
                id = "audio_1_1", label = "Hindi", language = "hi",
                isoCode = "hi", groupIndex = 1, trackIndex = 1,
            ),
            groups,
        )
        assertEquals(MainAudioPlan.Override(1, 1, "hi"), plan)
    }

    @Test
    fun audioStaleOrWrongTypeIndexFallsBackToLanguage() {
        // Index past the group, and an index into the video group: the
        // historical code type-checked audio and fell through to the
        // preferred-language branch in both cases.
        val stale = mainAudioTrackPlan(
            MainAudioTrackDescriptor(
                id = "audio_1_9", label = "Hindi", language = "hi",
                isoCode = "hi", groupIndex = 1, trackIndex = 9,
            ),
            groups,
        )
        assertEquals(MainAudioPlan.PreferredLanguage("hi"), stale)
        val wrongType = mainAudioTrackPlan(
            MainAudioTrackDescriptor(
                id = "audio_0_0", label = "Hindi", language = "hi",
                isoCode = "hi", groupIndex = 0, trackIndex = 0,
            ),
            groups,
        )
        assertEquals(MainAudioPlan.PreferredLanguage("hi"), wrongType)
    }

    @Test
    fun audioAutoOptionReachesLanguageBranchWithHistoricalIsoDefault() {
        // Pinned shipped behaviour, not an endorsement: the ViewModel's
        // Auto option isoCode defaults to "en", so selecting Auto has
        // always preferred English instead of clearing. S3c must not
        // silently change that; flipping it is a product decision.
        val plan = mainAudioTrackPlan(
            MainAudioTrackDescriptor(
                id = "auto", label = "Auto (Default)", isoCode = "en", isAuto = true,
            ),
            groups,
        )
        assertEquals(MainAudioPlan.PreferredLanguage("en"), plan)
    }

    @Test
    fun audioUndOrAutoIsoClearsToAuto() {
        val und = mainAudioTrackPlan(
            MainAudioTrackDescriptor(id = "audio_9_0", label = "?", isoCode = "und"),
            groups,
        )
        assertEquals(MainAudioPlan.ClearAuto, und)
        assertEquals(MainAudioPlan.ClearAuto, mainAudioLanguagePlan("auto"))
        assertEquals(MainAudioPlan.ClearAuto, mainAudioLanguagePlan(""))
        assertEquals(
            MainAudioPlan.PreferredLanguage("hi"),
            mainAudioLanguagePlan("hi"),
        )
    }

    @Test
    fun qualityAutoAndIndexlessClearVideo() {
        assertEquals(
            MainQualityPlan.ClearVideo,
            mainQualityPlan(
                MainQualityDescriptor(id = "auto", label = "Auto (Adaptive)", isAuto = true),
                groups,
            ),
        )
        assertEquals(
            MainQualityPlan.ClearVideo,
            mainQualityPlan(
                MainQualityDescriptor(id = "x", label = "x"),
                groups,
            ),
        )
    }

    @Test
    fun qualityValidIndexOverridesStaleIndexClears() {
        assertEquals(
            MainQualityPlan.Override(0, 2),
            mainQualityPlan(
                MainQualityDescriptor(
                    id = "video_0_2", label = "720p (HD)", height = 720,
                    groupIndex = 0, trackIndex = 2,
                ),
                groups,
            ),
        )
        assertEquals(
            MainQualityPlan.ClearVideo,
            mainQualityPlan(
                MainQualityDescriptor(
                    id = "video_0_9", label = "720p (HD)", height = 720,
                    groupIndex = 0, trackIndex = 9,
                ),
                groups,
            ),
        )
        assertEquals(
            MainQualityPlan.ClearVideo,
            mainQualityPlan(
                MainQualityDescriptor(
                    id = "video_9_0", label = "720p (HD)", height = 720,
                    groupIndex = 9, trackIndex = 0,
                ),
                groups,
            ),
        )
    }

    @Test
    fun qualityHeightOnlyUsesHistoricalWindow() {
        // Current-resolution entry: no indices, height window max=h,
        // min=h-100 floored at 0, exactly as applyQuality computed it.
        assertEquals(
            MainQualityPlan.HeightConstraint(1080, 980),
            mainQualityPlan(
                MainQualityDescriptor(
                    id = "current_res_1080", label = "1080p (Current)", height = 1080,
                ),
                groups,
            ),
        )
        assertEquals(
            MainQualityPlan.HeightConstraint(80, 0),
            mainQualityPlan(
                MainQualityDescriptor(id = "current_res_80", label = "80p", height = 80),
                groups,
            ),
        )
    }

    @Test
    fun qualityServerSwitchAndNoBranchShapeRefuseEngineDispatch() {
        assertEquals(
            MainQualityPlan.ServerSwitch,
            mainQualityPlan(
                MainQualityDescriptor(
                    id = "server_res_720", label = "720p", height = 720,
                    isServerSwitch = true,
                ),
                groups,
            ),
        )
        // One index set and no height: historical applyQuality had no
        // branch for this shape and touched nothing.
        assertEquals(
            MainQualityPlan.NoOp,
            mainQualityPlan(
                MainQualityDescriptor(
                    id = "odd", label = "odd", groupIndex = 0, trackIndex = -1,
                ),
                groups,
            ),
        )
    }

    // S3d subtitle parity. Groups: 0=video(1), 1=text(3: supported srt,
    // unsupported, PGS), 2=audio(1).
    private val subtitleGroups = listOf(
        MainTrackGroupShape(isAudio = false, isVideo = true, length = 1),
        MainTrackGroupShape(
            isAudio = false, isVideo = false, length = 3, isText = true,
            trackSupported = listOf(true, false, true),
            trackMimeTypes = listOf(
                "application/x-subrip", "application/x-subrip",
                "application/pgs",
            ),
        ),
        MainTrackGroupShape(isAudio = true, isVideo = false, length = 1),
    )

    private fun embedded(id: String, language: String? = "en"): MainSubtitleDescriptor {
        val (groupIndex, trackIndex) = parseMainEmbeddedSubtitleIndices(id)
        return MainSubtitleDescriptor(
            id = id, label = id, language = language,
            groupIndex = groupIndex, trackIndex = trackIndex,
        )
    }

    @Test
    fun subtitleOffAndExternalDisableInternalText() {
        // Off and external sidecar share the engine half: clear + disable.
        // External cues render through the ViewModel cue engine instead.
        assertEquals(
            MainSubtitlePlan.DisableText,
            mainSubtitlePlan(
                MainSubtitleDescriptor(id = "off", label = "Off", isOff = true),
                subtitleGroups,
            ),
        )
        assertEquals(
            MainSubtitlePlan.DisableText,
            mainSubtitlePlan(
                MainSubtitleDescriptor(
                    id = "sub_0", label = "English", language = "en",
                    hasUrl = true,
                ),
                subtitleGroups,
            ),
        )
    }

    @Test
    fun subtitleEmbeddedValidIndexOverrides() {
        assertEquals(
            MainSubtitlePlan.Override(1, 0, "en"),
            mainSubtitlePlan(embedded("embedded_1_0"), subtitleGroups),
        )
    }

    @Test
    fun subtitleUnsupportedEmbeddedRefusesUntouched() {
        // Unsupported track and PGS/VobSub mime: no engine operation, the
        // ViewModel toasts and the previous text parameters stay put.
        assertEquals(
            MainSubtitlePlan.Unsupported("application/x-subrip"),
            mainSubtitlePlan(embedded("embedded_1_1"), subtitleGroups),
        )
        assertEquals(
            MainSubtitlePlan.Unsupported("application/pgs"),
            mainSubtitlePlan(embedded("embedded_1_2"), subtitleGroups),
        )
        val vobsubGroups = listOf(
            MainTrackGroupShape(
                isAudio = false, isVideo = false, length = 1, isText = true,
                trackSupported = listOf(true),
                trackMimeTypes = listOf("application/VobSub"),
            ),
        )
        assertEquals(
            MainSubtitlePlan.Unsupported("application/VobSub"),
            mainSubtitlePlan(embedded("embedded_0_0"), vobsubGroups),
        )
    }

    @Test
    fun subtitleStaleWrongTypeAndUnparseableFallBackToLanguage() {
        // Stale track index, index into the video group, and an id with
        // no track part all took the preferred-language branch.
        assertEquals(
            MainSubtitlePlan.PreferredLanguage("en"),
            mainSubtitlePlan(embedded("embedded_1_9"), subtitleGroups),
        )
        assertEquals(
            MainSubtitlePlan.PreferredLanguage("en"),
            mainSubtitlePlan(embedded("embedded_0_0"), subtitleGroups),
        )
        assertEquals(
            MainSubtitlePlan.PreferredLanguage("ja"),
            mainSubtitlePlan(embedded("ja_1", language = "ja"), subtitleGroups),
        )
        // Null language sets no preference: any previous preferred text
        // language stays in place, as the historical apply-let did.
        assertEquals(
            MainSubtitlePlan.PreferredLanguage(null),
            mainSubtitlePlan(embedded("embedded_9_0", language = null), subtitleGroups),
        )
    }

    @Test
    fun subtitleEmbeddedIdParseQuirksPinned() {
        assertEquals(2 to 1, parseMainEmbeddedSubtitleIndices("embedded_2_1"))
        assertEquals(1 to null, parseMainEmbeddedSubtitleIndices("en_1"))
        assertEquals(null to 1, parseMainEmbeddedSubtitleIndices("embedded_x_1"))
        // Negative indices parse fine; generated ids never carry them.
        assertEquals(-1 to 0, parseMainEmbeddedSubtitleIndices("embedded_-1_0"))
    }

    @Test
    fun subtitleNegativeIndexModelsHistoricalCrashPath() {
        // The historical check had no lower bound: groups[-1] and
        // getTrackFormat(-1) threw into the failure toast. Stale group
        // or wrong group type still fell back before reaching them.
        assertEquals(
            MainSubtitlePlan.InvalidIndex(-1, 0),
            mainSubtitlePlan(embedded("embedded_-1_0"), subtitleGroups),
        )
        assertEquals(
            MainSubtitlePlan.InvalidIndex(1, -1),
            mainSubtitlePlan(embedded("embedded_1_-1"), subtitleGroups),
        )
        assertEquals(
            MainSubtitlePlan.PreferredLanguage("en"),
            mainSubtitlePlan(embedded("embedded_0_-1"), subtitleGroups),
        )
        assertEquals(
            MainSubtitlePlan.PreferredLanguage("en"),
            mainSubtitlePlan(embedded("embedded_9_-1"), subtitleGroups),
        )
    }

    @Test
    fun subtitleStateMirrorExcludesOffAndCarriesOrigin() {
        val descriptors = listOf(
            MainSubtitleDescriptor(id = "off", label = "Off", isOff = true),
            MainSubtitleDescriptor(
                id = "sub_0", label = "English", language = "en", hasUrl = true,
            ),
            embedded("embedded_1_0"),
        )
        val tracks = mainSubtitleStateTracks(descriptors, "embedded_1_0")
        assertEquals(listOf("sub_0", "embedded_1_0"), tracks.map { it.id })
        assertEquals(SubtitleOrigin.EXTERNAL, tracks[0].origin)
        assertEquals(SubtitleOrigin.EMBEDDED, tracks[1].origin)
        assertFalse(tracks[0].isSelected)
        assertEquals(true, tracks[1].isSelected)
    }

    @Test
    fun subtitleSelectedIdMirrorOffNullAbsentKept() {
        assertEquals(null, mainSelectedSubtitleId("off"))
        assertEquals(null, mainSelectedSubtitleId(null))
        // Previous-selection restore can keep an option absent from the
        // list; the mirror reports it instead of silently correcting.
        assertEquals("sub_7", mainSelectedSubtitleId("sub_7"))
    }

    @Test
    fun subtitleDelayMirrorKeepsHistoricalSign() {
        // Pinned shipped quirk, not an endorsement: the ViewModel adds
        // its offset to the position before cue lookup, so +250 ms in
        // the sheet shows external cues earlier. The mirror is verbatim
        // until the owner decides the sign; embedded cues never had it.
        assertEquals(250L, mainSubtitleDelayMirrorMs(250L))
        assertEquals(-250L, mainSubtitleDelayMirrorMs(-250L))
        assertEquals(0L, mainSubtitleDelayMirrorMs(0L))
    }

    // S3b-load load dispatch parity. The handler runs the ViewModel
    // funnel verbatim; these pin the guard/outcome/plan semantics
    // around it. Bare contract load is bound at construction in the
    // binding slice below; no capability flag claims load.

    private fun acceptingHandler(
        onLoad: (PlayerLoadTicket) -> Unit = {},
    ): PlayerLoadHandler = object : PlayerLoadHandler {
        override fun load(
            request: PlaybackRequest,
            ticket: PlayerLoadTicket,
        ): PlayerLoadOutcome {
            onLoad(ticket)
            return PlayerLoadOutcome.Accepted
        }
    }

    @Test
    fun loadDispatchPublishesCurrentHandlerOutcome() {
        val guard = PlayerLoadGenerationGuard()
        val outcome = executeMainLoadDispatch(
            guard,
            PlaybackRequest(url = "https://example.invalid/v.mkv"),
            acceptingHandler(),
        )
        assertEquals(PlayerLoadOutcome.Accepted, outcome)
    }

    @Test
    fun loadDispatchSupersededOutcomeBecomesStaleRejection() {
        // A newer load begins while the handler runs (reentrant
        // failover): the older outcome must not publish over it, and
        // the substitute rejection must not suggest failover.
        val guard = PlayerLoadGenerationGuard()
        val outcome = executeMainLoadDispatch(
            guard,
            PlaybackRequest(url = "https://example.invalid/old.mkv"),
            acceptingHandler { guard.begin() },
        )
        val rejected = outcome as PlayerLoadOutcome.Rejected
        assertEquals(PlayerErrorKind.UNKNOWN, rejected.error.kind)
        assertEquals(PlayerErrorAction.SHOW_MESSAGE, rejected.error.suggestedAction)
        assertEquals("stale_load_generation", rejected.error.platformCode)
    }

    @Test
    fun loadDispatchInvalidatedOutcomeBecomesStaleRejection() {
        // Stop/release mid-dispatch supersedes the same way.
        val guard = PlayerLoadGenerationGuard()
        val outcome = executeMainLoadDispatch(
            guard,
            PlaybackRequest(url = "https://example.invalid/v.mkv"),
            acceptingHandler { guard.invalidate() },
        )
        assertEquals(
            "stale_load_generation",
            (outcome as PlayerLoadOutcome.Rejected).error.platformCode,
        )
    }

    @Test
    fun loadDispatchHandlerExceptionPropagatesUntouched() {
        // The direct funnel call propagated its exceptions; dispatch
        // must not convert them into a failover-suggesting rejection.
        val guard = PlayerLoadGenerationGuard()
        val boom = IllegalStateException("funnel")
        val thrown = try {
            executeMainLoadDispatch(
                guard,
                PlaybackRequest(url = "https://example.invalid/v.mkv"),
                object : PlayerLoadHandler {
                    override fun load(
                        request: PlaybackRequest,
                        ticket: PlayerLoadTicket,
                    ): PlayerLoadOutcome = throw boom
                },
            )
            null
        } catch (t: IllegalStateException) {
            t
        }
        assertEquals(boom, thrown)
        // Generation stays current until the next load supersedes it.
        assertEquals(true, guard.isCurrent(guard.generation))
    }

    @Test
    fun loadDeferredSeekClassificationParity() {
        fun needs(
            live: Boolean = false,
            sequential: Boolean = false,
            torrent: Boolean = false,
            addon: Boolean = false,
            loopback: Boolean = false,
        ) = mainLoadNeedsDeferredSeek(live, sequential, torrent, addon, loopback)
        assertEquals(true, needs(sequential = true))
        assertEquals(true, needs(torrent = true))
        assertEquals(true, needs(addon = true, torrent = true))
        assertEquals(true, needs(addon = true, sequential = true))
        // Addon alone never deferred (the addon term is a subset).
        assertEquals(false, needs(addon = true))
        assertEquals(false, needs())
        // Loopback seeks immediately, even for torrent/P2P.
        assertEquals(false, needs(torrent = true, loopback = true))
        assertEquals(false, needs(sequential = true, loopback = true))
        // Live never defers.
        assertEquals(false, needs(live = true, sequential = true))
        assertEquals(false, needs(live = true, torrent = true))
    }

    @Test
    fun loadDispatchPlanParity() {
        assertEquals(
            MainLoadDispatchPlan.DeferredSeek(60_000L),
            mainLoadDispatchPlan(60_000L, isCurrentLiveStream = false, needsDeferredSeek = true),
        )
        assertEquals(
            MainLoadDispatchPlan.StartAt(60_000L),
            mainLoadDispatchPlan(60_000L, isCurrentLiveStream = false, needsDeferredSeek = false),
        )
        // Null/zero/negative resume and every live load reset.
        assertEquals(
            MainLoadDispatchPlan.ResetPosition,
            mainLoadDispatchPlan(null, isCurrentLiveStream = false, needsDeferredSeek = true),
        )
        assertEquals(
            MainLoadDispatchPlan.ResetPosition,
            mainLoadDispatchPlan(0L, isCurrentLiveStream = false, needsDeferredSeek = false),
        )
        assertEquals(
            MainLoadDispatchPlan.ResetPosition,
            mainLoadDispatchPlan(-5_000L, isCurrentLiveStream = false, needsDeferredSeek = false),
        )
        assertEquals(
            MainLoadDispatchPlan.ResetPosition,
            mainLoadDispatchPlan(60_000L, isCurrentLiveStream = true, needsDeferredSeek = false),
        )
    }

    @Test
    fun loadRequestMirrorCarriesCommonDescription() {
        val request = mainLoadRequest(
            MainLoadDescriptor(
                url = "https://example.invalid/v.m3u8",
                containerName = "HLS",
                headers = mapOf("Referer" to "https://example.invalid/"),
                responseHeaders = mapOf("Content-Type" to "application/x-mpegURL"),
                isLive = true,
                subtitles = listOf(
                    MainLoadSubtitleDescriptor(
                        url = "https://example.invalid/en.srt",
                        language = "en",
                        label = "English",
                    ),
                    MainLoadSubtitleDescriptor(
                        url = "https://example.invalid/hi.vtt",
                        language = "hi",
                        label = "Hindi",
                    ),
                ),
                startPositionMs = 30_000L,
            ),
        )
        assertEquals(PlayerContainer.HLS, request.container)
        assertEquals(true, request.isLive)
        assertEquals(true, request.autoPlay) // funnel always playWhenReady
        assertEquals(30_000L, request.startPositionMs)
        // Subtitle ids are the ViewModel option ids over the merged list.
        assertEquals(listOf("sub_0", "sub_1"), request.externalSubtitles.map { it.id })
        // Unknown container names degrade to AUTO, never throw.
        assertEquals(
            PlayerContainer.AUTO,
            mainLoadRequest(
                MainLoadDescriptor(url = "https://example.invalid/v", containerName = "ODD"),
            ).container,
        )
        // Negative resume floors at zero in the mirror.
        assertEquals(
            0L,
            mainLoadRequest(
                MainLoadDescriptor(url = "https://example.invalid/v", startPositionMs = -1L),
            ).startPositionMs,
        )
    }

    @Test
    fun loadRequestMirrorDrmSchemeMappingAndRawPin() {
        fun drmOf(scheme: String?) = mainLoadRequest(
            MainLoadDescriptor(url = "https://example.invalid/v", drmScheme = scheme),
        ).drm
        assertEquals(DrmScheme.WIDEVINE, drmOf("widevine")?.scheme)
        assertEquals(DrmScheme.PLAYREADY, drmOf("PlayReady")?.scheme)
        assertEquals(DrmScheme.CLEARKEY, drmOf("clearkey")?.scheme)
        assertEquals(DrmScheme.FAIRPLAY, drmOf("fairplay")?.scheme)
        // Unknown schemes keep their raw string. Pinned shipped quirk:
        // the preparation path still maps fairplay/unknown to the
        // ClearKey UUID — the mirror reports honestly, the engine
        // mapping is unchanged until the owner decides.
        val unknown = drmOf("some-drm")
        assertEquals(DrmScheme.UNKNOWN, unknown?.scheme)
        assertEquals("some-drm", unknown?.rawScheme)
        assertEquals(null, drmOf(null))
    }

    // Load-binding slice: construction-bound bare load. Accepted forms
    // reconstruct losslessly and run the ViewModel load entry
    // verbatim; rejected forms return untouched. Generation begins at
    // funnel dispatch, not entry — pinned below, shipped prep
    // behaviour unchanged.

    private fun boundAccepted(request: PlaybackRequest): MainBoundLoadSource =
        (mainBoundLoadPlan(request) as MainBoundLoadPlan.Accepted).source

    private fun boundRejected(request: PlaybackRequest) =
        (mainBoundLoadPlan(request) as MainBoundLoadPlan.Rejected).error

    @Test
    fun boundLoadAcceptsReconstructableHttpFormVerbatim() {
        val source = boundAccepted(
            PlaybackRequest(
                url = " https://example.invalid/master.m3u8 ",
                container = PlayerContainer.HLS,
                headers = mapOf("Referer" to "https://example.invalid/"),
                responseHeaders = mapOf("Content-Type" to "application/x-mpegURL"),
                externalSubtitles = listOf(
                    ExternalSubtitle(
                        id = "sub_0",
                        url = "https://example.invalid/en.srt",
                        language = "en",
                        label = "English",
                        headers = mapOf("X-Sub" to "1"),
                    ),
                    ExternalSubtitle(
                        id = "sub_1",
                        url = "https://example.invalid/hi.vtt",
                    ),
                ),
                startPositionMs = 45_000L,
            ),
        )
        assertEquals("https://example.invalid/master.m3u8", source.url)
        assertEquals("HLS", source.containerName)
        assertEquals(true, source.isM3u8)
        assertEquals(mapOf("Referer" to "https://example.invalid/"), source.headers)
        assertEquals(
            mapOf("Content-Type" to "application/x-mpegURL"),
            source.responseHeaders,
        )
        assertEquals(false, source.isLive)
        assertEquals(false, source.isOffline)
        assertEquals(45_000L, source.startPositionMs)
        assertEquals(2, source.subtitles.size)
        assertEquals("en", source.subtitles[0].language)
        assertEquals("English", source.subtitles[0].label)
        assertEquals(mapOf("X-Sub" to "1"), source.subtitles[0].headers)
        // Null language/label reconstruct as blank, as the option list
        // has always carried them; nothing is invented.
        assertEquals("", source.subtitles[1].language)
        assertEquals("", source.subtitles[1].label)
    }

    @Test
    fun boundLoadAcceptsLocalLiveAndResumeShapesAsShipped() {
        val local = boundAccepted(
            PlaybackRequest(
                url = "file:///storage/movie.mkv",
                container = PlayerContainer.MKV,
                isLocalFile = true,
                startPositionMs = -5_000L,
            ),
        )
        // Local loads through the offline entry shape; negative resume
        // resets, exactly as the funnel dispatch plan pins.
        assertEquals(true, local.isOffline)
        assertEquals(false, local.isM3u8)
        assertEquals(0L, local.startPositionMs)

        val live = boundAccepted(
            PlaybackRequest(
                url = "https://example.invalid/live.m3u8",
                container = PlayerContainer.HLS,
                isLive = true,
                startPositionMs = 60_000L,
            ),
        )
        // Live ignores the resume position, as entry always has.
        assertEquals(true, live.isLive)
        assertEquals(0L, live.startPositionMs)
    }

    @Test
    fun boundLoadRejectsDrmForInstantFailover() {
        // Capability honesty: this instance declares DRM NONE, so bare
        // DRM rejects synchronously and failover may burn the next
        // source. Every scheme, clearkey/fairplay/unknown included —
        // the shipped ClearKey-UUID mapping quirk is not widened.
        for (scheme in DrmScheme.entries) {
            val error = boundRejected(
                PlaybackRequest(
                    url = "https://example.invalid/v.mpd",
                    container = PlayerContainer.DASH,
                    drm = PlayerDrm(scheme = scheme, licenseUrl = "https://example.invalid/lic"),
                ),
            )
            assertEquals(PlayerErrorKind.DRM_UNSUPPORTED, error.kind)
            assertEquals(PlayerErrorAction.TRY_NEXT_SOURCE, error.suggestedAction)
            assertEquals("main_bound_load_drm_unsupported", error.platformCode)
        }
        assertFalse(MainTavroPlayer.MAIN_CAPABILITIES.drm.widevine)
        assertFalse(MainTavroPlayer.MAIN_CAPABILITIES.separateAudioStream)
    }

    @Test
    fun boundLoadRejectsPlatformSourceShapesForFailover() {
        val cases = listOf(
            PlaybackRequest(
                url = "https://example.invalid/v.mp4",
                audioUrl = "https://example.invalid/a.m4a",
            ) to "main_bound_load_separate_audio_unsupported",
            PlaybackRequest(
                url = "http://127.0.0.1:8080/stream",
                container = PlayerContainer.P2P,
            ) to "main_bound_load_p2p_unsupported",
            PlaybackRequest(url = "magnet:?xt=urn:btih:abc") to
                "main_bound_load_scheme_unsupported",
            PlaybackRequest(url = "torrent://abc") to
                "main_bound_load_scheme_unsupported",
            PlaybackRequest(url = "content://media/1") to
                "main_bound_load_scheme_unsupported",
        )
        for ((request, code) in cases) {
            val error = boundRejected(request)
            assertEquals(PlayerErrorKind.CONTAINER_UNSUPPORTED, error.kind)
            assertEquals(PlayerErrorAction.TRY_NEXT_SOURCE, error.suggestedAction)
            assertEquals(code, error.platformCode)
        }
    }

    @Test
    fun boundLoadRejectsUnhonourableShapesWithoutFailover() {
        // Programming-shape rejections: the funnel cannot honour these,
        // so they reject untouched and must never burn the next server.
        val base = PlaybackRequest(url = "https://example.invalid/v.mp4")
        val cases = listOf(
            PlaybackRequest(url = "  ") to "main_bound_load_blank_url",
            base.copy(isLocalFile = true) to "main_bound_load_local_flag_mismatch",
            PlaybackRequest(
                url = "file:///storage/live.m3u8",
                isLocalFile = true,
                isLive = true,
            ) to "main_bound_load_live_local_file",
            base.copy(manifestContent = "#EXTM3U") to
                "main_bound_load_inline_manifest_unsupported",
            base.copy(autoPlay = false) to
                "main_bound_load_paused_start_unsupported",
            base.copy(startMuted = true) to
                "main_bound_load_muted_start_unsupported",
            base.copy(previewCapMs = 10_000L) to
                "main_bound_load_preview_cap_unsupported",
            base.copy(bufferingProfile = BufferingProfile.FAST_START) to
                "main_bound_load_buffering_profile_unsupported",
            base.copy(preferRangeChunkedTransfer = true) to
                "main_bound_load_range_chunk_hint_unsupported",
            base.copy(metadata = PlaybackMetadata(title = "Title")) to
                "main_bound_load_metadata_unsupported",
        )
        for ((request, code) in cases) {
            val error = boundRejected(request)
            assertEquals(PlayerErrorKind.UNKNOWN, error.kind)
            assertEquals(PlayerErrorAction.SHOW_MESSAGE, error.suggestedAction)
            assertEquals(code, error.platformCode)
        }
    }

    @Test
    fun boundLoadRejectsSubtitleShapesMergeCannotName() {
        val base = PlaybackRequest(url = "https://example.invalid/v.mp4")
        val cases = listOf(
            // Options are renamed sub_<index> on load; another id would
            // silently break selection by that id.
            listOf(ExternalSubtitle(id = "english", url = "https://example.invalid/en.srt")),
            // The funnel derives the type from the url and ignores a
            // declared format; depending on it would silently drop it.
            listOf(
                ExternalSubtitle(
                    id = "sub_0",
                    url = "https://example.invalid/en.srt",
                    format = "srt",
                ),
            ),
            listOf(ExternalSubtitle(id = "sub_0", url = " ")),
        )
        for (subtitles in cases) {
            val error = boundRejected(base.copy(externalSubtitles = subtitles))
            assertEquals(PlayerErrorKind.UNKNOWN, error.kind)
            assertEquals(
                "main_bound_load_subtitle_shape_unsupported",
                error.platformCode,
            )
        }
    }

    @Test
    fun boundLoadOutcomeIsEntryAcceptanceNotStaleSubstituted() {
        // Generation decision pin: the bound handler runs the entry,
        // whose funnel dispatch begins the authoritative generation
        // and supersedes the entry ticket by design. The bare outcome
        // is entry acceptance, returned verbatim — never the stale
        // rejection, which would report a successful load as refused.
        val guard = PlayerLoadGenerationGuard()
        var entryTicket: PlayerLoadTicket? = null
        val outcome = executeMainBoundLoad(
            guard,
            PlaybackRequest(url = "https://example.invalid/v.mp4"),
            object : PlayerLoadHandler {
                override fun load(
                    request: PlaybackRequest,
                    ticket: PlayerLoadTicket,
                ): PlayerLoadOutcome {
                    entryTicket = ticket
                    // The same load's funnel dispatch, as the entry's
                    // direct path performs synchronously.
                    executeMainLoadDispatch(guard, request, acceptingHandler())
                    return PlayerLoadOutcome.Accepted
                }
            },
        )
        assertEquals(PlayerLoadOutcome.Accepted, outcome)
        assertEquals(false, entryTicket?.isCurrent)
        assertEquals(2L, guard.generation)
    }

    @Test
    fun boundLoadRejectionAndExceptionPropagateVerbatim() {
        val guard = PlayerLoadGenerationGuard()
        val rejected = executeMainBoundLoad(
            guard,
            PlaybackRequest(url = "https://example.invalid/v.mpd"),
            object : PlayerLoadHandler {
                override fun load(
                    request: PlaybackRequest,
                    ticket: PlayerLoadTicket,
                ): PlayerLoadOutcome = PlayerLoadOutcome.Rejected(
                    boundRejected(
                        PlaybackRequest(
                            url = request.url,
                            drm = PlayerDrm(scheme = DrmScheme.WIDEVINE),
                        ),
                    ),
                )
            },
        ) as PlayerLoadOutcome.Rejected
        assertEquals(PlayerErrorKind.DRM_UNSUPPORTED, rejected.error.kind)
        // A rejected form begins no funnel generation: only the entry
        // ticket exists, and no dispatch superseded it.
        assertEquals(1L, guard.generation)

        val boom = IllegalStateException("entry boom")
        var caught: Throwable? = null
        try {
            executeMainBoundLoad(
                guard,
                PlaybackRequest(url = "https://example.invalid/v.mp4"),
                object : PlayerLoadHandler {
                    override fun load(
                        request: PlaybackRequest,
                        ticket: PlayerLoadTicket,
                    ): PlayerLoadOutcome = throw boom
                },
            )
        } catch (t: Throwable) {
            caught = t
        }
        assertEquals(boom, caught)
    }

    @Test
    fun generationBeginsAtDispatchPrepCompletionWinsAsShipped() {
        // The other half of the decision: entry prep is job-cancelled,
        // not generation-cancelled. A decoder-switch rebuild dispatch
        // followed by the earlier prep completion dispatch leaves the
        // prep load current — last dispatch wins, exactly as shipped.
        // Moving generation to entry would drop that completion.
        val guard = PlayerLoadGenerationGuard()
        val request = PlaybackRequest(url = "https://example.invalid/v.mp4")
        val rebuild = executeMainLoadDispatch(guard, request, acceptingHandler())
        val prepCompletion =
            executeMainLoadDispatch(guard, request, acceptingHandler())
        assertEquals(PlayerLoadOutcome.Accepted, rebuild)
        assertEquals(PlayerLoadOutcome.Accepted, prepCompletion)
        assertEquals(2L, guard.generation)
    }

    @Test
    fun surfaceGateMatchesRememberedEngineExistence() {
        // Before the first engine exists no surface mounts; once one
        // has existed the surface stays mounted across rebuilds and
        // after release, exactly as the remembered non-null engine
        // gated it. Quirk pinned, not fixed.
        assertFalse(mainSurfaceGateOpen(0))
        assertFalse(mainSurfaceGateOpen(-1))
        assertTrue(mainSurfaceGateOpen(1))
        assertTrue(mainSurfaceGateOpen(7))
    }

    @Test
    fun videoSizeFromStateReplacesOnlyWithPositivePair() {
        assertEquals(1920 to 1080, mainVideoSizeUpdate(0, 0, 1920, 1080))
        assertEquals(1280 to 720, mainVideoSizeUpdate(1920, 1080, 1280, 720))
    }

    @Test
    fun videoSizeKeepsLastKnownAcrossRebuildAndUnknown() {
        // Fresh adapter after a decoder-switch rebuild reports unknown
        // (null) size; the shipped listener never cleared the size, so
        // the last known pair survives until the new engine reports.
        assertEquals(1920 to 1080, mainVideoSizeUpdate(1920, 1080, null, null))
        assertEquals(1920 to 1080, mainVideoSizeUpdate(1920, 1080, 0, 0))
        assertEquals(1920 to 1080, mainVideoSizeUpdate(1920, 1080, 1280, null))
        assertEquals(1920 to 1080, mainVideoSizeUpdate(1920, 1080, null, 720))
        assertEquals(0 to 0, mainVideoSizeUpdate(0, 0, null, null))
    }
}
