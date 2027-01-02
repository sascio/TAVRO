// TAVRO canonical core API surface (sascio). V2 is canonical; V1 deleted, no aliases.
package com.tavro.core

import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable

/**
 * Canonical profile API = former ProfileApiV2 (piece2 ProfileImpl.kt:22-106,
 * reconciled vs main 67fd954), renamed dropping the V2 suffix.
 * V1 ProfileApi/ProfileRef DELETED, no typealias (activeProfile nullable->
 * non-null UserProfile; setActiveProfile/createProfile/renameProfile/
 * verifyPin(id,pin)/setPin/avatarPath/clearAvatar have no V2 equivalent).
 * Impl must delete its copies of every decl below and rename
 * ProfileImpl : ProfileApiV2 -> ProfileApi (agentC patch).
 * Needs kotlinx-serialization in commonMain (UserProfile/ProfileType).
 * hashPin expect stays impl-layer (KeyValueStore.kt), not API surface.
 */
@Serializable
enum class ProfileType(val displayName: String, val description: String) {
    ADMIN("Master", "Full administrative access & settings"),
    STANDARD("Standard", "Personal watchlists & recommendations"),
    KIDS("Kids", "Curated family & age-filtered catalog"),
    GUEST("Guest", "Temporary session without history"),
}

const val DEFAULT_AVATAR_ID = "default1"
val DEFAULT_AVATAR_IDS = (1..8).map { "default$it" } // asset profiles/<id>.webp

/** Core-exact: preserves custom:/file://content:// gift: and leading /;
 *  valid default1..8 (suffix .png/.webp stripped); else default1. */
fun normalizeProfileAvatarId(rawId: String?): String {
    val trimmed = rawId?.trim().orEmpty()
    if (trimmed.isEmpty()) return DEFAULT_AVATAR_ID
    if (trimmed.startsWith("custom:") || trimmed.startsWith("file://") ||
        trimmed.startsWith("content://") || trimmed.startsWith("/") ||
        trimmed.startsWith("gift:")) return trimmed
    val lower = trimmed.removeSuffix(".png").removeSuffix(".webp").lowercase()
    return if (lower in DEFAULT_AVATAR_IDS) lower else DEFAULT_AVATAR_ID
}

/** Core-exact fields. Draft biography/knownFor do NOT exist; equippedCosmetics
 *  is Map<slot,key> (e.g. "pixel_banner"), not List. pin is legacy plaintext —
 *  new writes always pin=null + pinHash=hashPin(pin). */
@Serializable
data class UserProfile(
    val id: String, // core default UUID.randomUUID(); common gets id via newId
    val name: String,
    val type: ProfileType = ProfileType.STANDARD,
    val isLocked: Boolean = false,
    val pin: String? = null,
    val pinHash: String? = null,
    val avatarId: String = DEFAULT_AVATAR_ID,
    val avatarPresetId: String = DEFAULT_AVATAR_ID,
    val avatarColorIndex: Int = 0,
    val isKids: Boolean = false,
    val equippedCosmetics: Map<String, String> = emptyMap(),
) {
    val isKidsProfile: Boolean get() = isKids || type == ProfileType.KIDS
    val isPinLocked: Boolean get() = isLocked && (!pin.isNullOrBlank() || !pinHash.isNullOrBlank())
    fun equippedPixelBannerKey(): String? =
        equippedCosmetics["pixel_banner"]?.takeIf { it.isNotBlank() }
    fun giftedAvatarKey(): String? =
        avatarId.takeIf { it.startsWith("gift:") }
            ?: avatarPresetId.takeIf { it.startsWith("gift:") }
}

interface ProfileApi {
    val profiles: StateFlow<List<UserProfile>>
    val activeProfile: StateFlow<UserProfile>          // core non-null
    val activeProfileId: StateFlow<String>
    val unlockedProfileIds: StateFlow<Set<String>>
    suspend fun load()
    suspend fun setInitialPrimaryProfile(
        name: String, avatarId: String, type: ProfileType, isLocked: Boolean,
        pin: String?, pinHash: String? = null, pixelBannerKey: String? = null,
    ): UserProfile
    suspend fun addProfile(profile: UserProfile): UserProfile
    suspend fun addProfile(
        name: String, avatarPresetId: String, avatarColorIndex: Int = 0,
        pin: String? = null, pinHash: String? = null, isKids: Boolean = false,
        type: ProfileType = if (isKids) ProfileType.KIDS else ProfileType.STANDARD,
        equippedCosmetics: Map<String, String> = emptyMap(),
    ): UserProfile
    suspend fun updateProfile(updated: UserProfile): Boolean
    suspend fun deleteProfile(profileId: String): Boolean
    /** Core switchProfile does NOT check PIN (false only if not found);
     *  it relocks the previous profile. UI must gate with verifyPin/unlock. */
    suspend fun switchProfile(profileId: String): Boolean
    fun isProfileUnlocked(profileId: String): Boolean
    fun unlockProfile(profileId: String)               // no PIN arg in core
    fun lockProfile(profileId: String)
    fun verifyPin(profile: UserProfile, enteredPin: String): Boolean
    fun findProfileWearingAvatar(avatarKey: String, excludeProfileId: String? = null): UserProfile?
    fun findProfileWearingCosmetic(slot: String, key: String, excludeProfileId: String? = null): UserProfile?
    suspend fun equipGiftedAvatarExclusive(profileId: String, avatarKey: String): Boolean
    suspend fun equipCosmeticExclusive(profileId: String, slot: String, cosmeticKey: String?): Boolean
    // Custom avatars (CustomAvatarRepository): filesDir/custom_avatars/
    // avatar_custom_<epochMs>.png, avatarId="custom:<fileName>", max 3 recents
    // in SharedPrefs "tavro_custom_avatars" key "key_recent_avatars" (JSON).
    suspend fun saveAvatar(imageBytes: ByteArray): String // returns "custom:<fileName>"
    suspend fun recentAvatars(): List<String>
}
