package com.tavro.core.matcher

/**
 * Platform seam for the three JDK calls [MatchScorer] used inline, so the
 * scorer itself can live in commonMain. The Android actuals are the exact
 * JDK calls the scorer made before the move — Android behaviour is
 * unchanged. The iOS actuals mirror the same semantics with Foundation;
 * they are compile-checked only once the macOS workflow covers `:core`,
 * and the moved MatchScorerTest pins the behaviour on the simulator then.
 */

/** Unicode NFD decomposition (canonical decomposition, no recomposition). */
internal expect fun normalizeNfd(input: String): String

/**
 * `application/x-www-form-urlencoded` decoding as UTF-8: `+` means space,
 * `%XX` sequences decode as UTF-8 bytes. Throws on malformed input, like
 * `java.net.URLDecoder.decode` — callers already catch and fall back.
 */
internal expect fun urlDecodeUtf8(input: String): String

/**
 * The decoded path component of [url], or null when it has none.
 * Throws on a syntactically invalid URL, like `java.net.URI` — callers
 * already catch and treat it as "no filename hint".
 */
internal expect fun uriPathOrNull(url: String): String?
