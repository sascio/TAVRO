package com.tavro.ui.util

// iOS actual: no java.io/java.net exception types exist, so classification is
// message-based only (same message rules as the Android actual's fallback).
// Typed network failures that carry no matching message classify as Unknown
// here where Android would classify Offline/Timeout by type; verify against
// the real iOS networking stack's exception messages at first device test.
actual fun Throwable.toUserError(): UserError {
    val msg = message?.lowercase().orEmpty()
    return when {
        msg.contains("no source") || msg.contains("no plugin") || msg.contains("no playable") ->
            UserError.NoSources
        msg.contains("timeout") || msg.contains("timed out") ->
            UserError.Timeout
        msg.contains("network") || msg.contains("connection") || msg.contains("offline") ||
            msg.contains("unreachable") || msg.contains("unknown host") ||
            msg.contains("could not connect") || msg.contains("not connected") ->
            UserError.Offline
        else -> UserError.Unknown
    }
}
