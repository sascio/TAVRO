package com.tavro.core.trailer

// Hero rebind batch (sascio, 2026-12-31). Compile/device UNVERIFIED.
// Verbatim copy of core/src/commonMain/kotlin/com/tavro/core/trailer/
// TrailerPlaybackSource.kt: :shared does not depend on :core, so the
// resolved-stream type the ambient/details hero surfaces consume has to
// live here too (same copy pattern as HeroTrailerSelector /
// TrailerPreviewPolicy). Entry dedup later deletes one of the copies;
// do not add fields here without adding them to the :core original.

data class TrailerPlaybackSource(
    val videoUrl: String,
    val audioUrl: String? = null,
)
