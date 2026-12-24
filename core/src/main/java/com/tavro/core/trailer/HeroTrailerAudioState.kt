// Ported from StreamBridge (sascio/MyBridge, GPL-3.0) trailer playback system.
// Adapted to TAVRO package/architecture; see TRAILER_PORT.md.
package com.tavro.core.trailer

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class HeroTrailerSurface {
    Home,
    Details,
}

object HeroTrailerAudioState {
    private val states = HeroTrailerSurface.entries.associateWith { MutableStateFlow(true) }

    fun muted(surface: HeroTrailerSurface): StateFlow<Boolean> = state(surface).asStateFlow()

    fun toggleMuted(surface: HeroTrailerSurface) {
        val state = state(surface)
        state.value = !state.value
    }

    fun applyStartMuted(surface: HeroTrailerSurface, muted: Boolean) {
        state(surface).value = muted
    }

    private fun state(surface: HeroTrailerSurface): MutableStateFlow<Boolean> =
        states.getValue(surface)
}
