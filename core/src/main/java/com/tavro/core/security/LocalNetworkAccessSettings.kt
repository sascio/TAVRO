package com.tavro.core.security

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Owner opt-in for local-network access (SSRF/LAN block, MEDIUM-2).
 *
 * Safe default: OFF. While off, plugin fetch, the headless browser,
 * trailer segment requests, and main playback/download/probe requests
 * cannot reach private/local hosts (see [PrivateHostPolicy]; the
 * app's own loopback P2P daemon is always reachable). Turning it on
 * is for owners who deliberately run a local catalog/addon/media
 * server on their LAN; it re-opens
 * the SSRF surface to plugins, so the settings copy says so plainly.
 *
 * Core-level (like P2pSettingsRepository) because the network seams
 * that enforce it live in :core and need a synchronous read.
 */
object LocalNetworkAccessSettings {
    private const val PREFS_NAME = "security_settings"
    private const val KEY_ALLOW_LOCAL_NETWORK = "allow_local_network"

    private val _allowed = MutableStateFlow(false)
    val allowed: StateFlow<Boolean> = _allowed.asStateFlow()

    private var preferences: SharedPreferences? = null
    private var hasLoaded = false
    private var allowLocalNetwork = false

    fun initialize(context: Context) {
        preferences = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        loadFromDisk()
    }

    fun isAllowed(): Boolean {
        if (!hasLoaded) loadFromDisk()
        return allowLocalNetwork
    }

    fun setAllowed(allowed: Boolean) {
        if (!hasLoaded) loadFromDisk()
        if (allowLocalNetwork == allowed) return
        allowLocalNetwork = allowed
        preferences?.edit()?.putBoolean(KEY_ALLOW_LOCAL_NETWORK, allowed)?.apply()
        _allowed.value = allowed
    }

    private fun loadFromDisk() {
        hasLoaded = true
        allowLocalNetwork = preferences?.getBoolean(KEY_ALLOW_LOCAL_NETWORK, false) ?: false
        _allowed.value = allowLocalNetwork
    }
}
