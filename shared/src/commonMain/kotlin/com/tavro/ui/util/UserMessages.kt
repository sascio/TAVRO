package com.tavro.ui.util

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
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
 * Platform actuals: UserMessages.android.kt (java.io/java.net types) and
 * UserMessages.ios.kt (message-based; no java.* on iOS).
 */
expect fun Throwable.toUserError(): UserError

/** Returns the title string resource. */
fun UserError.title(): StringResource = when (this) {
    is UserError.Offline -> Res.string.error_offline_title
    is UserError.Timeout -> Res.string.error_generic_title
    is UserError.SourceUnavailable -> Res.string.error_source_failed_title
    is UserError.NoSources -> Res.string.error_no_sources_title
    is UserError.NoResults -> if (query.isNotBlank()) Res.string.error_no_results_query_title else Res.string.error_no_results_title
    is UserError.Unknown -> Res.string.error_generic_title
}

/** Returns the hint string resource. */
fun UserError.hint(): StringResource = when (this) {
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
@Composable
fun UserError.getTitle(): String = when (this) {
    is UserError.NoResults -> {
        if (query.isNotBlank()) {
            stringResource(Res.string.error_no_results_query_title, query)
        } else {
            stringResource(Res.string.error_no_results_title)
        }
    }
    else -> stringResource(title())
}

/**
 * Returns the localized hint string.
 */
@Composable
fun UserError.getHint(): String = stringResource(hint())
