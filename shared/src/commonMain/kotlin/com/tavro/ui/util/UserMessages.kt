package com.tavro.ui.util

import tavro.generated.resources.Res
import tavro.generated.resources.error_generic_hint
import tavro.generated.resources.error_generic_title
import tavro.generated.resources.error_no_results_hint
import tavro.generated.resources.error_no_results_query_title
import tavro.generated.resources.error_no_results_title
import tavro.generated.resources.error_no_sources_hint
import tavro.generated.resources.error_no_sources_title
import tavro.generated.resources.error_offline_hint
import tavro.generated.resources.error_offline_title
import tavro.generated.resources.error_source_failed_hint
import tavro.generated.resources.error_source_failed_title
import android.content.Context
import androidx.annotation.StringRes
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Standardized user-facing error model.
 * Translates low-level network, extractor, and repository exceptions
 * into calm, human-friendly guidance without technical jargon or stack traces.
 */
sealed interface UserError {
    object Offline : UserError
    object Timeout : UserError
    object SourceUnavailable : UserError
    object NoSources : UserError
    data class NoResults(val query: String = "") : UserError
    object Unknown : UserError
}

/**
 * Maps a technical [Throwable] to a calm, consumer-facing [UserError].
 */
fun Throwable.toUserError(): UserError {
    return when (this) {
        is UnknownHostException, is ConnectException -> UserError.Offline
        is SocketTimeoutException -> UserError.Timeout
        is IOException -> {
            val msg = message?.lowercase().orEmpty()
            if (msg.contains("network") || msg.contains("connection") || msg.contains("offline") || msg.contains("unreachable")) {
                UserError.Offline
            } else if (msg.contains("timeout") || msg.contains("timed out")) {
                UserError.Timeout
            } else {
                UserError.SourceUnavailable
            }
        }
        else -> {
            val msg = message?.lowercase().orEmpty()
            if (msg.contains("no source") || msg.contains("no plugin") || msg.contains("no playable")) {
                UserError.NoSources
            } else if (msg.contains("timeout") || msg.contains("timed out")) {
                UserError.Timeout
            } else if (msg.contains("offline") || msg.contains("unreachable") || msg.contains("connection")) {
                UserError.Offline
            } else {
                UserError.Unknown
            }
        }
    }
}

/**
 * Returns the string resource ID for the title of this [UserError].
 */
@StringRes
fun UserError.title(): Int = when (this) {
    is UserError.Offline -> Res.string.error_offline_title
    is UserError.Timeout -> Res.string.error_generic_title
    is UserError.SourceUnavailable -> Res.string.error_source_failed_title
    is UserError.NoSources -> Res.string.error_no_sources_title
    is UserError.NoResults -> if (query.isNotBlank()) Res.string.error_no_results_query_title else Res.string.error_no_results_title
    is UserError.Unknown -> Res.string.error_generic_title
}

/**
 * Returns the string resource ID for the hint/message of this [UserError].
 */
@StringRes
fun UserError.hint(): Int = when (this) {
    is UserError.Offline -> Res.string.error_offline_hint
    is UserError.Timeout -> Res.string.error_generic_hint
    is UserError.SourceUnavailable -> Res.string.error_source_failed_hint
    is UserError.NoSources -> Res.string.error_no_sources_hint
    is UserError.NoResults -> Res.string.error_no_results_hint
    is UserError.Unknown -> Res.string.error_generic_hint
}

/**
 * Returns the localized title string, safely formatted if parametrized (e.g. search query).
 */
fun UserError.getTitle(context: Context): String = when (this) {
    is UserError.NoResults -> {
        if (query.isNotBlank()) {
            context.getString(Res.string.error_no_results_query_title, query)
        } else {
            context.getString(Res.string.error_no_results_title)
        }
    }
    else -> context.getString(title())
}

/**
 * Returns the localized hint string.
 */
fun UserError.getHint(context: Context): String = context.getString(hint())
