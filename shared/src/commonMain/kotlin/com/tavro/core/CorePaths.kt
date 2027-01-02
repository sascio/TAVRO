// TAVRO S2 (sascio, 2026-12-30) — split out of agentA CoreServices.kt.
// ONLY CorePaths lands here. TavroCore + expect createTavroCore stay HELD
// until S7 (no honest actual until Plugin/Services impls exist; pushing
// the expect early = P0 compile fail on every target).
package com.tavro.core

/** Platform storage roots as plain paths (no File/Uri in common code). */
data class CorePaths(
    val filesDir: String,
    val cacheDir: String,
    val downloadsDir: String?,
)
