// TAVRO canonical API — LOCAL STAGING (sascio, 2026-12-30), compile UNVERIFIED.
// Agent A v1v2-unify: V2 is canonical, V1 deleted (no aliases). See ../../../../REPORT.md
// NO IMPL anywhere. UpdateRef/GiftRef placeholders — agentB models replace;
// TvCompanion Boolean fold unresolved (own API vs android-only, sascio decision).
// TavroCore.services stays required: blocks createTavroCore actual.
package com.tavro.core

import kotlinx.coroutines.flow.StateFlow

data class UpdateRef(val versionName: String, val downloadUrl: String, val notes: String?)
data class GiftRef(val id: String, val opened: Boolean)

/** Small singletons bundled: AppUpdateManager (5), ConnectivityObserver (4),
 *  GiftManager (7), DebridManager (8), TvCompanionManager (5, iOS-defer),
 *  HeadlessWebResolver (2), GeminiKeyVault/SubDl/AniSkip (1 ea). */
interface ServicesApi {
    val isConnected: StateFlow<Boolean> // was ConnectivityObserver.isConnected
    val currentVersionName: String
    suspend fun checkForUpdate(): UpdateRef?
    val gifts: StateFlow<List<GiftRef>>
    suspend fun openGift(id: String): Result<GiftRef>
    suspend fun setActiveDebridProviders(providers: List<String>)
    suspend fun resolveDebridStream(url: String): Result<String>
    suspend fun resolveHeadlessStream(pageUrl: String): Result<String>
    suspend fun searchSubtitles(media: MediaRef, language: String): Result<List<String>>
    suspend fun skipTimes(media: MediaRef): Result<List<LongRange>> // AniSkip
    suspend fun geminiApiKey(): String? // vault; iOS Keychain, never logged
    suspend fun setGeminiApiKey(key: String?)
    // TvCompanion: Android-only actual likely; iOS returns unavailable.
    val tvCompanionAvailable: Boolean
}
