// TAVRO expert AH round8 (sascio): BrandBadgeItem + MediaProviderBranding
// model slice, base 973d080. Fields/@Serializable/isEmpty exact from :core
// TmdbMediaExtrasClient.kt; @Immutable dropped (CastDialogModels precedent).
// shared ka :core dep nahi, isliye shared copy ui/details me; future :core
// common move par duplicate delete/merge, overwrite nahi. Unlocks
// MediaDetailsLayoutPresets branding params (rememberPosterTint still held).
// Compile UNVERIFIED; lead push + CI gate.
package com.tavro.ui.details

import kotlinx.serialization.Serializable

@Serializable
data class BrandBadgeItem(
    val id: Int,
    val name: String,
    val logoUrl: String?
)

@Serializable
data class MediaProviderBranding(
    val studios: List<BrandBadgeItem> = emptyList(),
    val networks: List<BrandBadgeItem> = emptyList(),
    val watchProviders: List<BrandBadgeItem> = emptyList(),
    val region: String = "US"
) {
    val isEmpty: Boolean
        get() = studios.isEmpty() && networks.isEmpty() && watchProviders.isEmpty()
}
