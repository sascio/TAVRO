// Expert P round4 (sascio): K2 slice, verbatim from :core
// BandwidthEstimator.kt:243-248. Data class ONLY; estimator logic
// (checkQualityConflict/suppression/bitrate tiers) HELD in :core —
// Android Context dep, separate slice. Package kept com.tavro.core.network
// so the existing FQ reference in PlayerUiState binds unchanged.
// Compile UNVERIFIED; CI is the gate.
package com.tavro.core.network

data class QualityConflict(
    val requestedQuality: String,
    val recommendedQuality: String,
    val requiredBitrateBps: Long,
    val estimatedBitrateBps: Long
)
