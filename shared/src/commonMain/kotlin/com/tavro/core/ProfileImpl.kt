// TAVRO Slice C staging (sascio, 2026-12-30) LOCAL, compile UNVERIFIED.
// Patched copy of core-extraction/impl/common/ProfileImpl.kt bound to
// canonical agentA ProfileApi (21/21). Duplicate ProfileType/UserProfile/
// normalizeProfileAvatarId/interface decls DELETED here — canonical in
// agentA ProfileApi.kt. Store = named "tavro_profiles" (profiles_list /
// active_profile_id / deleted+synced ids unchanged). Avatar contract fix
// below. Unported core bodies (enforceCosmeticExclusivity etc.) unchanged
// TODO — see PERSIST-GAPS.md, not invented here.
package com.tavro.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class ProfileImpl(
    private val store: KeyValueStore,       // Android: "tavro_profiles" SharedPrefs
    private val avatars: CustomAvatarStore,
    private val newId: () -> String,
) : ProfileApi {
    private val json = Json { ignoreUnknownKeys = true }
    private val defaultPrimary = UserProfile(
        id = "default_user", name = "Primary", type = ProfileType.ADMIN)
    private val _profiles = MutableStateFlow<List<UserProfile>>(emptyList())
    override val profiles: StateFlow<List<UserProfile>> = _profiles.asStateFlow()
    private val _active = MutableStateFlow(defaultPrimary)
    override val activeProfile: StateFlow<UserProfile> = _active.asStateFlow()
    private val _activeId = MutableStateFlow("default_user")
    override val activeProfileId: StateFlow<String> = _activeId.asStateFlow()
    private val _unlocked = MutableStateFlow<Set<String>>(emptySet())
    override val unlockedProfileIds: StateFlow<Set<String>> = _unlocked.asStateFlow()
    private val mutex = Mutex()

    override suspend fun load() = mutex.withLock {
        val stored = store.getString(KEY_PROFILES)
        val raw = if (!stored.isNullOrBlank())
            runCatching { json.decodeFromString<List<UserProfile>>(stored) }
                .getOrElse { defaultProfiles() } else defaultProfiles()
        val normalized = raw.map { prof ->
            val avatar = normalizeProfileAvatarId(prof.avatarId.ifBlank { prof.avatarPresetId })
            prof.copy(
                id = if (prof.id == "primary_profile") "default_user" else prof.id,
                avatarId = avatar, avatarPresetId = avatar)
        }
        if (normalized != raw) persist(normalized) else _profiles.value = normalized
        val activeId = (store.getString(KEY_ACTIVE)
            ?: normalized.firstOrNull()?.id ?: "default_user")
            .let { if (it == "primary_profile") "default_user" else it }
        _activeId.value = activeId
        _active.value = normalized.firstOrNull { it.id == activeId }
            ?: normalized.firstOrNull() ?: defaultPrimary
    }

    private fun defaultProfiles() = listOf(
        defaultPrimary,
        UserProfile(id = "cinema_user", name = "Cinema",
            avatarId = "default2", avatarPresetId = "default2", type = ProfileType.STANDARD))

    private suspend fun persist(list: List<UserProfile>) {
        store.putString(KEY_PROFILES, json.encodeToString(list))
        _profiles.value = list.map {
            if (it.id == "primary_profile") it.copy(id = "default_user") else it }
    }
    private suspend fun persistActive() = store.putString(KEY_ACTIVE, _activeId.value)

    override suspend fun setInitialPrimaryProfile(
        name: String, avatarId: String, type: ProfileType, isLocked: Boolean,
        pin: String?, pinHash: String?, pixelBannerKey: String?,
    ): UserProfile = mutex.withLock {
        val existing = _profiles.value.firstOrNull { it.id == "default_user" }
        val finalHash = when {
            !pin.isNullOrBlank() -> hashPin(pin)
            !pinHash.isNullOrBlank() -> pinHash
            isLocked -> existing?.pinHash
            else -> null
        }
        val avatar = normalizeProfileAvatarId(avatarId)
        val cosmetics = (existing?.equippedCosmetics ?: emptyMap()).toMutableMap().apply {
            val banner = pixelBannerKey?.trim()?.takeIf { it.isNotEmpty() }
            if (banner != null) put("pixel_banner", banner) else remove("pixel_banner")
        }
        val main = UserProfile(
            id = "default_user",
            name = name.trim().ifEmpty { existing?.name ?: "Cinephile" },
            type = type, isLocked = isLocked && !finalHash.isNullOrBlank(),
            pin = null, pinHash = finalHash, avatarId = avatar, avatarPresetId = avatar,
            isKids = type == ProfileType.KIDS, equippedCosmetics = cosmetics)
        val additional = _profiles.value
            .filter { it.id != "default_user" && it.id != "cinema_user" }
            .map { other ->
                var u = other
                if (avatar.startsWith("gift:") && u.giftedAvatarKey() == avatar)
                    u = u.copy(avatarId = DEFAULT_AVATAR_ID, avatarPresetId = DEFAULT_AVATAR_ID)
                val banner = pixelBannerKey?.trim()?.takeIf { it.isNotEmpty() }
                if (banner != null && u.equippedPixelBannerKey() == banner)
                    u = u.copy(equippedCosmetics = u.equippedCosmetics - "pixel_banner")
                u
            }
        persist(listOf(main) + additional)
        _activeId.value = main.id; _active.value = main; persistActive(); main
    }

    override suspend fun addProfile(profile: UserProfile): UserProfile = mutex.withLock {
        val final = if (!profile.pin.isNullOrBlank())
            profile.copy(pin = null, pinHash = hashPin(profile.pin), isLocked = true)
            else profile
        if (_activeId.value != final.id) _unlocked.value = _unlocked.value - _activeId.value
        // Core also enforceCosmeticExclusivity (gift/cosmetic single-wearer) — port pending.
        persist(_profiles.value + final)
        _activeId.value = final.id; _active.value = final
        if (final.isPinLocked) unlockProfile(final.id)
        persistActive(); final
    }

    override suspend fun addProfile(
        name: String, avatarPresetId: String, avatarColorIndex: Int,
        pin: String?, pinHash: String?, isKids: Boolean, type: ProfileType,
        equippedCosmetics: Map<String, String>,
    ): UserProfile = mutex.withLock {
        val finalHash = if (!pin.isNullOrBlank()) hashPin(pin) else pinHash
        val p = UserProfile(
            id = newId(), name = name.trim().ifEmpty { "Profile" },
            avatarId = avatarPresetId, avatarPresetId = avatarPresetId,
            avatarColorIndex = avatarColorIndex, pin = null, pinHash = finalHash,
            isLocked = !finalHash.isNullOrBlank(), type = type,
            isKids = isKids || type == ProfileType.KIDS,
            equippedCosmetics = equippedCosmetics)
        persist(_profiles.value + p)
        _profiles.value.firstOrNull { it.id == _activeId.value }?.let { _active.value = it }
        p
    }

    override suspend fun updateProfile(updated: UserProfile): Boolean = mutex.withLock {
        val index = _profiles.value.indexOfFirst { it.id == updated.id }
        if (index == -1) return@withLock false
        val final = when {
            !updated.pin.isNullOrBlank() -> updated.copy(
                pin = null, pinHash = hashPin(updated.pin), isLocked = true)
            !updated.isLocked -> updated.copy(pin = null, pinHash = null, isLocked = false)
            else -> updated
        }
        val list = _profiles.value.toMutableList(); list[index] = final
        persist(list) // core: + enforceCosmeticExclusivity, pending-deleted clear, sync notify
        if (_active.value.id == final.id) {
            _active.value = final
            if (final.isPinLocked) unlockProfile(final.id)
        }
        true
    }

    override suspend fun deleteProfile(profileId: String): Boolean = mutex.withLock {
        if (_profiles.value.size <= 1) return@withLock false
        val id = if (profileId == "primary_profile") "default_user" else profileId
        if (_profiles.value.none { it.id == id }) return@withLock false
        val updated = _profiles.value.filter { it.id != id }
        persist(updated)
        if (id != "default_user") {
            val deleted = store.getStringSet(KEY_DELETED) + id
            store.putStringSet(KEY_DELETED, deleted)
            store.putStringSet(KEY_SYNCED, store.getStringSet(KEY_SYNCED) - id)
        }
        if (_active.value.id == id) {
            _activeId.value = updated.first().id; _active.value = updated.first()
            persistActive()
        }
        true
    }

    override suspend fun switchProfile(profileId: String): Boolean = mutex.withLock {
        val target = _profiles.value.firstOrNull { it.id == profileId }
            ?: return@withLock false
        if (_activeId.value != profileId)
            _unlocked.value = _unlocked.value - _activeId.value
        _activeId.value = profileId; _active.value = target; persistActive(); true
    }

    override fun isProfileUnlocked(profileId: String): Boolean {
        val p = _profiles.value.firstOrNull { it.id == profileId } ?: return true
        return !p.isPinLocked || profileId in _unlocked.value
    }
    override fun unlockProfile(profileId: String) { _unlocked.value += profileId }
    override fun lockProfile(profileId: String) { _unlocked.value -= profileId }
    override fun verifyPin(profile: UserProfile, enteredPin: String): Boolean {
        if (!profile.isPinLocked) return true
        if (!profile.pinHash.isNullOrBlank()) return hashPin(enteredPin) == profile.pinHash
        if (!profile.pin.isNullOrBlank()) return profile.pin == enteredPin
        return false
    }

    override fun findProfileWearingAvatar(avatarKey: String, excludeProfileId: String?) =
        if (!avatarKey.startsWith("gift:")) null else _profiles.value.firstOrNull {
            it.id != excludeProfileId && (it.avatarId == avatarKey || it.avatarPresetId == avatarKey) }
    override fun findProfileWearingCosmetic(slot: String, key: String, excludeProfileId: String?) =
        when {
            key.isBlank() -> null
            slot == "avatar_preset" -> findProfileWearingAvatar(key, excludeProfileId)
            else -> _profiles.value.firstOrNull {
                it.id != excludeProfileId && it.equippedCosmetics[slot] == key }
        }
    override suspend fun equipGiftedAvatarExclusive(profileId: String, avatarKey: String): Boolean {
        val target = _profiles.value.firstOrNull { it.id == profileId } ?: return false
        return updateProfile(target.copy(avatarId = avatarKey, avatarPresetId = avatarKey))
    }
    override suspend fun equipCosmeticExclusive(
        profileId: String, slot: String, cosmeticKey: String?): Boolean {
        if (slot == "avatar_preset") {
            if (!cosmeticKey.isNullOrBlank())
                return equipGiftedAvatarExclusive(profileId, cosmeticKey)
            val target = _profiles.value.firstOrNull { it.id == profileId } ?: return false
            if (!target.avatarId.startsWith("gift:")) return true
            return updateProfile(target.copy(
                avatarId = DEFAULT_AVATAR_ID, avatarPresetId = DEFAULT_AVATAR_ID))
        }
        val target = _profiles.value.firstOrNull { it.id == profileId } ?: return false
        val map = target.equippedCosmetics.toMutableMap()
        if (cosmeticKey.isNullOrBlank()) map.remove(slot) else map[slot] = cosmeticKey
        return updateProfile(target.copy(equippedCosmetics = map))
    }

    // Slice C fix: was avatars.save(newId(), bytes) (wrong contract) +
    // recentAvatars() stub. CustomAvatarStore owns epochMs PNG naming,
    // "custom:<fileName>" ids and max-3 recents (core CustomAvatarRepository).
    override suspend fun saveAvatar(imageBytes: ByteArray): String =
        avatars.save(imageBytes)
    override suspend fun recentAvatars(): List<String> = avatars.recentAvatars()

    private companion object {
        const val KEY_PROFILES = "profiles_list"
        const val KEY_ACTIVE = "active_profile_id"
        const val KEY_DELETED = "deleted_profile_ids"
        const val KEY_SYNCED = "synced_profile_ids"
    }
}
