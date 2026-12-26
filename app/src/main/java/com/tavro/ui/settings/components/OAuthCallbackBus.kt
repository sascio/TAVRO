package com.tavro.ui.settings.components

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Single-shot events published by [com.tavro.MainActivity] when an OAuth
 * deep-link callback finishes, so the Connect dialogs can surface failures
 * (expired / denied / state mismatch) and close on success instead of the
 * result being lost to logcat.
 *
 * Events carry credential-free messages only.
 */
sealed interface OAuthCallbackEvent {
    val tracker: String

    data class Success(override val tracker: String) : OAuthCallbackEvent

    /** [message] is human-readable and must never contain credentials. */
    data class Failure(override val tracker: String, val message: String) :
        OAuthCallbackEvent
}

object OAuthCallbackBus {
    private val _events = MutableStateFlow<OAuthCallbackEvent?>(null)
    val events = _events.asStateFlow()

    fun publish(event: OAuthCallbackEvent) {
        _events.value = event
    }

    fun consume() {
        _events.value = null
    }
}
