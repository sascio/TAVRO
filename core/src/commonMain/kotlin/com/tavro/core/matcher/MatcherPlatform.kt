package com.tavro.core.matcher

/**
 * Platform seam for the one JDK call [MatchScorer] used inline for text
 * folding, so the scorer itself can live in commonMain. The Android
 * actual is the exact JDK call the scorer made before the move —
 * Android behaviour is unchanged. The iOS actual mirrors the same
 * semantics with Foundation; it is compile-checked only once the macOS
 * workflow covers `:core`, and the moved MatchScorerTest pins the
 * behaviour on the simulator then. URL decoding/path extraction live
 * in `com.tavro.core.platform.UrlCodec`, shared with the stream and
 * P2P models.
 */

/** Unicode NFD decomposition (canonical decomposition, no recomposition). */
internal expect fun normalizeNfd(input: String): String
