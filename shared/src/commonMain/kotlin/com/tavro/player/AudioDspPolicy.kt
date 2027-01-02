// Expert EG round32 (sascio): AudioDspMath verbatim from app AudioDspManager.kt
// (408L) lines 11-136, package moved ui.player -> player so it binds the landed
// shared DialogueBoostLevel (PlayerModels.kt, same entry names OFF/LOW/MEDIUM/
// HIGH). Pure math only: no platform type, no singleton, no quality cap.
// Unwired, compile UNVERIFIED (CI gate lead).
package com.tavro.player

import kotlin.math.roundToInt

/**
 * Pure mathematical parameters and calculations for Audio DSP Gain-Staging,
 * Headroom Allocation, Dialogue Clarity, and Multi-band Dynamic Range Compression.
 * Implements Section 1 and Section 3.1 of DSP Specification.
 */
object AudioDspMath {

    const val T_LIM = -1.5f       // Safety limiter threshold (dBFS)
    const val D_MAX = 6.0f        // Max allowed limiter drive (dB)
    const val ALPHA_CREST = 0.65f // Spectral crest weighting factor
    val BETA = floatArrayOf(0.35f, 1.00f, 0.50f) // MBC band boost weighting

    // 6-band HAL Upper Cutoff Frequencies for PreEQ (Hz)
    val PRE_EQ_CUTOFFS_HZ = floatArrayOf(110.0f, 360.0f, 1450.0f, 3500.0f, 6200.0f, 20000.0f)

    // PreEQ Gains for Dialogue Clarity (dB)
    val PRE_EQ_GAINS_OFF = floatArrayOf(0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f)
    val PRE_EQ_GAINS_LOW = floatArrayOf(-6.0f, -1.5f, 1.5f, 3.0f, 1.5f, -1.5f)
    val PRE_EQ_GAINS_MED = floatArrayOf(-9.0f, -3.0f, 3.0f, 5.5f, 2.5f, -3.0f)
    val PRE_EQ_GAINS_HIGH = floatArrayOf(-12.0f, -4.5f, 4.5f, 8.0f, 3.5f, -5.0f)

    // 3-band Multi-Band Compressor Parameters
    val MBC_CUTOFFS_HZ = floatArrayOf(220.0f, 4500.0f, 20000.0f)
    val MBC_THRESHOLDS_DBFS = floatArrayOf(-26.0f, -30.0f, -24.0f)
    val MBC_RATIOS = floatArrayOf(6.0f, 3.2f, 4.5f)
    val MBC_KNEE_WIDTHS_DB = floatArrayOf(8.0f, 12.0f, 6.0f)
    val MBC_ATTACK_TIMES_MS = floatArrayOf(12.0f, 25.0f, 2.5f)
    val MBC_RELEASE_TIMES_MS = floatArrayOf(280.0f, 400.0f, 140.0f)
    val MBC_GATE_THRESHOLDS_DBFS = floatArrayOf(-90.0f, -90.0f, -90.0f)
    val MBC_EXPANDER_RATIOS = floatArrayOf(1.0f, 1.0f, 1.0f)
    val MBC_PRE_GAINS_DB = floatArrayOf(0.0f, 0.0f, 0.0f)
    val MBC_BASE_POST_GAINS_DB = floatArrayOf(1.5f, 7.5f, 2.0f)

    // Limiter Parameters
    const val LIMITER_ATTACK_MS = 1.0f
    const val LIMITER_RELEASE_MS = 60.0f
    const val LIMITER_RATIO = 20.0f
    const val LIMITER_POST_GAIN_DB = 0.0f

    // Legacy Equalizer (API < 28) 5-band Gains (dB)
    val LEGACY_EQ_GAINS_OFF = floatArrayOf(0.0f, 0.0f, 0.0f, 0.0f, 0.0f)
    val LEGACY_EQ_GAINS_LOW = floatArrayOf(-5.0f, -1.5f, 2.0f, 3.0f, -1.5f)
    val LEGACY_EQ_GAINS_MED = floatArrayOf(-8.0f, -3.0f, 3.5f, 5.5f, -3.0f)
    val LEGACY_EQ_GAINS_HIGH = floatArrayOf(-11.0f, -4.5f, 5.0f, 7.5f, -4.5f)

    fun getPreEqGains(level: DialogueBoostLevel): FloatArray {
        return when (level) {
            DialogueBoostLevel.OFF -> PRE_EQ_GAINS_OFF
            DialogueBoostLevel.LOW -> PRE_EQ_GAINS_LOW
            DialogueBoostLevel.MEDIUM -> PRE_EQ_GAINS_MED
            DialogueBoostLevel.HIGH -> PRE_EQ_GAINS_HIGH
        }
    }

    fun getLegacyEqGains(level: DialogueBoostLevel): FloatArray {
        return when (level) {
            DialogueBoostLevel.OFF -> LEGACY_EQ_GAINS_OFF
            DialogueBoostLevel.LOW -> LEGACY_EQ_GAINS_LOW
            DialogueBoostLevel.MEDIUM -> LEGACY_EQ_GAINS_MED
            DialogueBoostLevel.HIGH -> LEGACY_EQ_GAINS_HIGH
        }
    }

    /**
     * Calculates input gain for DynamicsProcessing when MBC is disabled.
     * G_input_applied = min(G_boost, T_lim + D_max - alpha_crest * max_k(G_PreEQ,k))
     */
    fun calculateInputGainMbcDisabled(gBoost: Float, preEqGains: FloatArray): Float {
        val maxPreEq = preEqGains.maxOrNull()?.coerceAtLeast(0.0f) ?: 0.0f
        val maxAllowed = T_LIM + D_MAX - ALPHA_CREST * maxPreEq
        return minOf(gBoost, maxAllowed)
    }

    /**
     * Calculates dynamic scaled makeup gains G*_MBC_post,m for each MBC band when MBC is enabled.
     * Prevents Limiter overdrive: L_peak,m <= T_lim = -1.5 dBFS.
     */
    fun calculateMbcPostGains(gBoost: Float, preEqGains: FloatArray): FloatArray {
        // Map PreEQ bands to MBC bands:
        // Band 0 (20-220 Hz): PreEQ band 0 (cutoff 110 Hz)
        val maxPreEq0 = preEqGains[0].coerceAtLeast(0.0f)
        // Band 1 (220-4500 Hz): PreEQ bands 1, 2, 3 (cutoffs 360, 1450, 3500 Hz)
        val maxPreEq1 = maxOf(preEqGains[1], preEqGains[2], preEqGains[3]).coerceAtLeast(0.0f)
        // Band 2 (4500-20000 Hz): PreEQ bands 4, 5 (cutoffs 6200, 20000 Hz)
        val maxPreEq2 = maxOf(preEqGains[4], preEqGains[5]).coerceAtLeast(0.0f)

        val maxPreEqPerMbc = floatArrayOf(maxPreEq0, maxPreEq1, maxPreEq2)
        val result = FloatArray(3)

        for (m in 0 until 3) {
            val tComp = MBC_THRESHOLDS_DBFS[m]
            val r = MBC_RATIOS[m]
            val maxPreEq = maxPreEqPerMbc[m]

            // L_max_comp,m = T_comp,m + (0 dBFS + max_{k in m}(G_PreEQ,k) - T_comp,m) / R_m
            val lMaxComp = tComp + (0.0f + maxPreEq - tComp) / r
            // H_avail,m = T_lim - L_max_comp,m
            val hAvail = T_LIM - lMaxComp
            // G*_MBC_post,m = min(G_MBC_post,m + beta_m * G_boost, H_avail,m)
            val gPostDemand = MBC_BASE_POST_GAINS_DB[m] + BETA[m] * gBoost
            result[m] = minOf(gPostDemand, hAvail)
        }
        return result
    }

    data class LegacyGains(
        val normalizedBandGainsMb: ShortArray,
        val loudnessEnhancerMb: Int
    )

    /**
     * Legacy API < 28 Headroom Clamping (Equalizer + LoudnessEnhancer).
     * Shifts Equalizer bands downward so peak is 0 dB, and transfers net positive gain
     * to LoudnessEnhancer targeting look-ahead safe ceiling.
     */
    fun calculateLegacyGains(gBoost: Float, eqGainsDb: FloatArray): LegacyGains {
        val gEqMax = eqGainsDb.maxOrNull()?.coerceAtLeast(0.0f) ?: 0.0f
        val normalizedMb = ShortArray(eqGainsDb.size) { i ->
            val normDb = eqGainsDb[i] - gEqMax
            (normDb * 100f).roundToInt().toShort()
        }
        val leGainDb = minOf(14.0f, gBoost + 0.75f * gEqMax)
        val leMb = (100f * leGainDb).roundToInt()
        return LegacyGains(normalizedMb, leMb)
    }
}


/**
 * Manager state decisions extracted verbatim from app AudioDspManager:
 * DSP is needed iff dialogue boost, night mode, or volume boost is active;
 * volume boost is clamped to 0..12 dB on update.
 */
object AudioDspPolicy {
    const val MAX_VOLUME_BOOST_DB = 12.0f
    const val NIGHT_MODE_LEGACY_FALLBACK_MB = 350

    fun isDspNeeded(
        boostLevel: DialogueBoostLevel,
        nightModeDrc: Boolean,
        volumeBoostDb: Float
    ): Boolean =
        boostLevel != DialogueBoostLevel.OFF || nightModeDrc || volumeBoostDb > 0.0f

    fun clampVolumeBoostDb(volumeBoostDb: Float): Float =
        volumeBoostDb.coerceIn(0.0f, MAX_VOLUME_BOOST_DB)

    /** Legacy LoudnessEnhancer target: night-mode speech fallback when gain is 0. */
    fun legacyLoudnessTargetMb(nightModeDrc: Boolean, loudnessEnhancerMb: Int): Int =
        if (nightModeDrc && loudnessEnhancerMb == 0) NIGHT_MODE_LEGACY_FALLBACK_MB
        else loudnessEnhancerMb
}
