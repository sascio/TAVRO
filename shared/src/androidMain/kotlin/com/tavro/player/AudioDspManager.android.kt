// Expert EG round32 (sascio): AudioDspManager verbatim from app
// AudioDspManager.kt (408L) lines 138-408, androidMain actual. Only changes:
// (1) unused Context constructor param dropped (stored, never read in app);
// (2) isDspNeeded/clamp/legacy-fallback delegate to common AudioDspPolicy
// (identical decisions); (3) package ui.player -> player (shared
// DialogueBoostLevel, same entry names). Caller seam: wiring round maps the
// app enum by name and feeds the player audioSessionId; iOS/MPV has no
// AudioFX equivalent (no actual staged). Unwired, compile UNVERIFIED.
package com.tavro.player

import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import android.util.Log

/**
 * Manages the Android AudioFX DSP lifecycle, Session attachments, and State Machine transitions.
 * Supports API >= 28 DynamicsProcessing with automatic fallback to Equalizer + LoudnessEnhancer.
 * Implements Section 4.3 of Specification.
 */
class AudioDspManager {

    private val TAG = "AudioDspManager"

    private var currentSessionId: Int = 0
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var equalizer: Equalizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null

    private var dpAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
    private var activeBoostLevel = DialogueBoostLevel.OFF
    private var activeNightMode = false
    private var activeVolumeBoostDb = 0.0f

    private fun isDspNeeded(): Boolean =
        AudioDspPolicy.isDspNeeded(activeBoostLevel, activeNightMode, activeVolumeBoostDb)

    /**
     * Attaches audio session ID and lazily initializes AudioFX only when DSP is active.
     */
    fun setAudioSessionId(sessionId: Int) {
        if (sessionId <= 0) {
            release()
            return
        }
        if (sessionId == currentSessionId) {
            if (!isDspNeeded()) {
                releaseAudioFxOnly()
                return
            }
            if (dynamicsProcessing != null || equalizer != null || loudnessEnhancer != null) {
                return
            }
        }
        release()
        currentSessionId = sessionId

        // Fresh probe for DynamicsProcessing on API 28+ for newly attached sessions
        dpAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
        if (isDspNeeded()) {
            initAudioFx(sessionId)
            applyCurrentParameters()
        }
    }

    private fun initAudioFx(sessionId: Int) {
        if (dpAvailable) {
            try {
                initDynamicsProcessing(sessionId)
                return
            } catch (t: Throwable) {
                Log.w(TAG, "DynamicsProcessing initialization failed on session $sessionId; falling back to legacy AudioFX: ${t.message}")
                dpAvailable = false
                releaseDynamicsProcessing()
            }
        }
        initLegacyAudioFx(sessionId)
    }

    private fun initDynamicsProcessing(sessionId: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return

        val config = DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_TIME_RESOLUTION,
            2,     // 2 channels (Stereo)
            true,  // PreEQ in use
            6,     // 6 PreEQ bands
            true,  // MBC in use
            3,     // 3 MBC bands
            false, // PostEQ disabled
            0,
            true   // Limiter in use
        ).setPreferredFrameDuration(5.0f)
         .build()

        dynamicsProcessing = DynamicsProcessing(0, sessionId, config)

        // Pre-configure static limiter parameters
        val limiter = DynamicsProcessing.Limiter(
            true, // inUse
            true, // enabled
            0,    // linkGroup (stereo linked)
            AudioDspMath.LIMITER_ATTACK_MS,
            AudioDspMath.LIMITER_RELEASE_MS,
            AudioDspMath.LIMITER_RATIO,
            AudioDspMath.T_LIM,
            AudioDspMath.LIMITER_POST_GAIN_DB
        )
        dynamicsProcessing?.setLimiterAllChannelsTo(limiter)
    }

    private fun initLegacyAudioFx(sessionId: Int) {
        try {
            equalizer = Equalizer(0, sessionId).apply {
                enabled = false
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Legacy Equalizer init failed: ${t.message}")
            equalizer = null
        }

        try {
            loudnessEnhancer = LoudnessEnhancer(sessionId).apply {
                enabled = false
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Legacy LoudnessEnhancer init failed: ${t.message}")
            loudnessEnhancer = null
        }
    }

    fun updateParameters(
        boostLevel: DialogueBoostLevel = activeBoostLevel,
        nightModeDrc: Boolean = activeNightMode,
        volumeBoostDb: Float = activeVolumeBoostDb
    ) {
        activeBoostLevel = boostLevel
        activeNightMode = nightModeDrc
        activeVolumeBoostDb = AudioDspPolicy.clampVolumeBoostDb(volumeBoostDb)

        applyCurrentParameters()
    }

    private fun applyCurrentParameters() {
        if (currentSessionId <= 0) return
        if (!isDspNeeded()) {
            releaseAudioFxOnly()
            return
        }
        if (dynamicsProcessing == null && equalizer == null && loudnessEnhancer == null) {
            initAudioFx(currentSessionId)
        }

        if (dpAvailable && dynamicsProcessing != null) {
            applyDynamicsProcessing()
        } else {
            applyLegacyAudioFx()
        }
    }

    private fun applyDynamicsProcessing() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        val dp = dynamicsProcessing ?: return

        try {
            val preEqGains = AudioDspMath.getPreEqGains(activeBoostLevel)

            // 1. Configure 6-Band PreEQ atomically
            val isPreEqNeeded = activeBoostLevel != DialogueBoostLevel.OFF
            val eq = DynamicsProcessing.Eq(true, isPreEqNeeded, 6)
            for (k in 0 until 6) {
                val band = DynamicsProcessing.EqBand(
                    isPreEqNeeded,
                    AudioDspMath.PRE_EQ_CUTOFFS_HZ[k],
                    if (isPreEqNeeded) preEqGains[k] else 0.0f
                )
                eq.setBand(k, band)
            }
            dp.setPreEqAllChannelsTo(eq)

            // 2. Configure 3-Band MBC & Headroom Input Gain atomically
            if (activeNightMode) {
                val dynamicPostGains = AudioDspMath.calculateMbcPostGains(activeVolumeBoostDb, preEqGains)
                val mbc = DynamicsProcessing.Mbc(true, true, 3)
                for (m in 0 until 3) {
                    val mbcBand = DynamicsProcessing.MbcBand(
                        true,
                        AudioDspMath.MBC_CUTOFFS_HZ[m],
                        AudioDspMath.MBC_ATTACK_TIMES_MS[m],
                        AudioDspMath.MBC_RELEASE_TIMES_MS[m],
                        AudioDspMath.MBC_RATIOS[m],
                        AudioDspMath.MBC_THRESHOLDS_DBFS[m],
                        AudioDspMath.MBC_KNEE_WIDTHS_DB[m],
                        AudioDspMath.MBC_GATE_THRESHOLDS_DBFS[m],
                        AudioDspMath.MBC_EXPANDER_RATIOS[m],
                        AudioDspMath.MBC_PRE_GAINS_DB[m],
                        dynamicPostGains[m]
                    )
                    mbc.setBand(m, mbcBand)
                }
                dp.setMbcAllChannelsTo(mbc)
                // Unity input when MBC handles dynamic headroom
                dp.setInputGainAllChannelsTo(0.0f)
            } else {
                dp.setMbcAllChannelsTo(DynamicsProcessing.Mbc(true, false, 3))
                // Apply input gain scaling to protect limiter
                val inputGain = AudioDspMath.calculateInputGainMbcDisabled(activeVolumeBoostDb, preEqGains)
                dp.setInputGainAllChannelsTo(inputGain)
            }

            // Master enable: active if Dialogue Clarity, Night Mode DRC, or Volume Boost are non-zero
            dp.enabled = isDspNeeded()
        } catch (t: Throwable) {
            Log.w(TAG, "Error applying DynamicsProcessing: ${t.message}; falling back to legacy AudioFX")
            dpAvailable = false
            releaseDynamicsProcessing()
            initLegacyAudioFx(currentSessionId)
            applyLegacyAudioFx()
        }
    }

    private fun applyLegacyAudioFx() {
        try {
            val legacyEqGains = AudioDspMath.getLegacyEqGains(activeBoostLevel)
            val legacySettings = AudioDspMath.calculateLegacyGains(activeVolumeBoostDb, legacyEqGains)

            equalizer?.let { eq ->
                val numBands = eq.numberOfBands.toInt().coerceAtMost(5)
                for (i in 0 until numBands) {
                    val level = legacySettings.normalizedBandGainsMb.getOrElse(i) { 0 }
                    eq.setBandLevel(i.toShort(), level)
                }
                eq.enabled = activeBoostLevel != DialogueBoostLevel.OFF
            }

            loudnessEnhancer?.let { le ->
                val targetGain = AudioDspPolicy.legacyLoudnessTargetMb(
                    activeNightMode, legacySettings.loudnessEnhancerMb
                )

                if (targetGain > 0) {
                    le.setTargetGain(targetGain)
                    le.enabled = true
                } else {
                    le.enabled = false
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Error applying legacy AudioFX: ${t.message}")
        }
    }

    private fun releaseDynamicsProcessing() {
        try {
            dynamicsProcessing?.enabled = false
            dynamicsProcessing?.release()
        } catch (_: Throwable) {}
        dynamicsProcessing = null
    }

    private fun releaseLegacyAudioFx() {
        try {
            equalizer?.enabled = false
            equalizer?.release()
        } catch (_: Throwable) {}
        equalizer = null

        try {
            loudnessEnhancer?.enabled = false
            loudnessEnhancer?.release()
        } catch (_: Throwable) {}
        loudnessEnhancer = null
    }

    private fun releaseAudioFxOnly() {
        releaseDynamicsProcessing()
        releaseLegacyAudioFx()
    }

    fun release() {
        releaseAudioFxOnly()
        currentSessionId = 0
    }
}
