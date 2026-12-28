package com.tavro.shared

/**
 * Placeholder surface for the iOS shell skeleton.
 *
 * The SwiftUI shell in `iosApp/` embeds the static `TavroShared` framework
 * and renders these strings, which proves the whole path end to end:
 * common Kotlin -> Kotlin/Native framework -> Xcode build -> unsigned IPA.
 *
 * This is deliberately not UI. Compose Multiplatform is not in the version
 * catalog yet (toolchain phase owns that), so there is no common composable
 * to host; when the UI conversion lands, the shell swaps its placeholder
 * view for the Compose host and this object goes away.
 */
object TavroShell {

    /** App title shown by the placeholder screen. */
    fun title(): String = "TAVRO"

    /** One-line status shown under the title. */
    fun statusLine(): String = "iOS shell skeleton — shared Kotlin framework is live."

    /**
     * Number of shared pure-logic areas already in this module (models,
     * hero trailer selection/policy, fuzzy matching, search ranking).
     * Gives the shell a value that only exists if common code really ran,
     * instead of a string Swift could have hardcoded.
     */
    fun sharedAreaCount(): Int = 4
}
