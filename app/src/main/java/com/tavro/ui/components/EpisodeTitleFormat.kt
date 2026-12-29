package com.tavro.ui.components

/**
 * Episode display title: keep the title as-is when it already carries its
 * episode number ("3. Foo", "Episode 3 - Foo"), use [blankFallback] for a
 * blank title, otherwise prefix "N. ".
 *
 * Manual parse instead of the old number-interpolated Regex: the pattern
 * differed per episode number, so it compiled once per episode card/row
 * (behind remember at the call sites). A process-level pattern/title cache
 * is deliberately not used — keys would hold titles, growth would be
 * unbounded, and invalidation would be a behaviour risk. This parse holds
 * no state and reproduces the old pattern branch for branch, including its
 * edges:
 * - "Episode" prefix is ASCII case-insensitive and needs at least one
 *   Java-\s whitespace (space, tab, LF, VT, FF, CR) after it; a non-breaking space
 *   does not count, exactly as \s did not match it.
 * - The number must match exactly ("01" is not episode 1, "12" is not
 *   episode 1), followed by at least one separator from colon/dot/Java-\s/hyphen, plus
 *   en/em dash only when [allowEnEmDashSeparator] (player rows allowed
 *   them, details cards did not — that difference is pinned, not unified).
 * - The remainder must not contain a line terminator (\n, \r, NEL, LS, PS):
 *   the old trailing .* could not cross one, so "1. Foo\nBar" did not
 *   count as already-numbered, while "1.\nFoo" did (the newline was part
 *   of the separator run).
 */
internal fun formatEpisodeTitleWithNumber(
    episodeNumber: Int,
    rawTitle: String,
    blankFallback: String,
    allowEnEmDashSeparator: Boolean
): String {
    val trimmed = rawTitle.trim()
    return when {
        hasEpisodeNumberPrefix(trimmed, episodeNumber, allowEnEmDashSeparator) -> trimmed
        trimmed.isBlank() -> blankFallback
        else -> "$episodeNumber. $trimmed"
    }
}

private fun hasEpisodeNumberPrefix(
    trimmed: String,
    episodeNumber: Int,
    allowEnEmDashSeparator: Boolean
): Boolean {
    var index = 0
    // Optional "Episode\s+" prefix (ASCII case-insensitive, as the old
    // RegexOption.IGNORE_CASE without UNICODE_CASE was).
    if (trimmed.startsWithAsciiIgnoreCase("episode", index)) {
        var afterWord = index + "episode".length
        if (afterWord < trimmed.length && trimmed[afterWord].isJavaWhitespace()) {
            while (afterWord < trimmed.length && trimmed[afterWord].isJavaWhitespace()) {
                afterWord++
            }
            index = afterWord
        }
    }
    val number = episodeNumber.toString()
    if (!trimmed.startsWith(number, index)) return false
    index += number.length
    // At least one separator, then consume the whole separator run: the
    // old greedy run could absorb \n/\r separators, and any shorter run
    // leaves a superset remainder for the trailing .*, so checking the
    // remainder after the maximal run decides the match.
    if (index >= trimmed.length ||
        !trimmed[index].isEpisodeTitleSeparator(allowEnEmDashSeparator)
    ) {
        return false
    }
    while (index < trimmed.length &&
        trimmed[index].isEpisodeTitleSeparator(allowEnEmDashSeparator)
    ) {
        index++
    }
    while (index < trimmed.length) {
        if (trimmed[index].isLineTerminator()) return false
        index++
    }
    return true
}

private fun String.startsWithAsciiIgnoreCase(prefix: String, startIndex: Int): Boolean {
    if (startIndex + prefix.length > length) return false
    for (offset in prefix.indices) {
        if (this[startIndex + offset].asciiLowercase() != prefix[offset]) return false
    }
    return true
}

private fun Char.asciiLowercase(): Char =
    if (this in 'A'..'Z') this + ('a' - 'A') else this

/** Java regex \s: [ \t\n\x0B\f\r] only — no NBSP or other Unicode spaces. */
private fun Char.isJavaWhitespace(): Boolean =
    this == ' ' || this == '\t' || this == '\n' ||
        this == '\u000B' || this == '\u000C' || this == '\r'

private fun Char.isEpisodeTitleSeparator(allowEnEmDashSeparator: Boolean): Boolean =
    this == ':' || this == '.' || this == '-' || isJavaWhitespace() ||
        (allowEnEmDashSeparator && (this == '–' || this == '—'))

/** Characters Java regex . does not match. */
private fun Char.isLineTerminator(): Boolean =
    this == '\n' || this == '\r' || this == '\u0085' ||
        this == '\u2028' || this == '\u2029'
