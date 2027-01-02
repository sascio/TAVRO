// TAVRO expert AD round7 (sascio): CastDialogState + PersonProfile model slice.
// CastDialogState verbatim from PR77 MediaDetailsViewModel (lines 41-46); PersonProfile
// fields/@Serializable exact from :core TmdbMediaExtrasClient.kt at 94a72af (Compose
// @Immutable dropped, models precedent). shared ka :core dep nahi, isliye shared copy;
// future :core common move par duplicate delete/merge, overwrite nahi.
package com.tavro.ui.details

import com.tavro.core.model.CastMember
import com.tavro.core.model.MediaItem
import kotlinx.serialization.Serializable

@Serializable
data class PersonProfile(
    val id: String,
    val name: String,
    val biography: String?,
    val knownForDepartment: String?,
    val profileUrl: String?,
    val birthday: String?,
    val deathday: String?,
    val placeOfBirth: String?,
    val knownFor: List<MediaItem>
)

sealed interface CastDialogState {
    data object Hidden : CastDialogState
    data class Loading(val cast: CastMember) : CastDialogState
    data class Loaded(val cast: CastMember, val profile: PersonProfile) : CastDialogState
    data class Unavailable(val cast: CastMember) : CastDialogState
}
