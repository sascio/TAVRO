// TAVRO DI — prefs/profiles load duty + avatar in-use guard (sascio).
// Compile/device UNVERIFIED. Unwired: no entry point calls this yet.
package com.tavro.di

import com.tavro.core.TavroCore

/**
 * Load duty from CoreAssembly: call once after platform assembly and
 * TavroDi.install(), before any UI reads preferences/profiles state.
 * Sequential on purpose: profiles load must finish before avatar saves
 * consult [inUseAvatarFileNames].
 */
suspend fun TavroCore.loadPrefsAndProfiles() {
    preferences.load()
    profiles.load()
}

/**
 * Late-bound in-use check for CustomAvatarStore excess-file deletion.
 * The avatar store is created before ProfileImpl exists (cycle:
 * ProfileImpl needs avatars, avatars need the profile list), so platform
 * assembly passes a lambda over a core reference assigned right after
 * TavroCoreImpl construction; the lambda only runs on avatar save.
 *
 * Fails loud instead of returning emptySet() when profiles are not loaded
 * yet: an empty in-use set would let save() delete a custom avatar file
 * a profile is still wearing. Never bake emptySet() here.
 */
internal fun inUseAvatarFileNames(core: TavroCore?): Set<String> {
    val profiles = core?.profiles?.profiles?.value
        ?: error("avatar save before platform assembly completed")
    check(profiles.isNotEmpty()) {
        "avatar save before profiles.load(); call loadPrefsAndProfiles() first"
    }
    return profiles.flatMap { listOf(it.avatarId, it.avatarPresetId) }
        .mapNotNull { id ->
            when {
                id.startsWith("custom:") ->
                    id.removePrefix("custom:").takeIf { it.isNotBlank() && '/' !in it }
                id.startsWith("avatar_custom_") && '/' !in id -> id
                else -> null // default/gift/file/content: not a custom file
            }
        }
        .toSet()
}
