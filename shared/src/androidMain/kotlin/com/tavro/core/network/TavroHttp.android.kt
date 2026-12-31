package com.tavro.core.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.OkHttpClient
import java.lang.ref.WeakReference

/**
 * Android: Ktor on the OkHttp engine, over an existing preconfigured
 * OkHttpClient injected via `engine { preconfigured = ... }`.
 *
 * That injection is the behaviour-preservation core of the migration: the
 * same DohDns/DoH resolver, connection pool, disk cache and interceptors
 * (including VaultCallTelemetry) keep carrying the bytes while call sites
 * move to the common [TavroHttp] seam. Ktor turns off OkHttp's own
 * redirect following and handles redirects itself (see `configured` in
 * commonMain); timeouts come from the profile, whose values match the
 * pre-migration clients.
 */
fun createAndroidTavroHttp(profile: TavroHttpProfile, okHttpClient: OkHttpClient): TavroHttp =
    KtorTavroHttp(
        HttpClient(OkHttp) {
            engine { preconfigured = okHttpClient }
        }.configured(profile),
    )

/**
 * Default Android client in :shared: plain OkHttp engine, NO DohDns.
 * DohDns (DoH/pool/cache/interceptors) still lives in :core android
 * sources and has not moved to :shared, so this actual deliberately
 * does not bind it. Until DohDns moves (or the wiring slice injects
 * its client via [createAndroidTavroHttp] / [asTavroHttp]), callers
 * using the default get system DNS and no disk cache — a documented
 * divergence from :core, where the default was DohDns-configured.
 * Nothing in :shared calls this yet (unwired port, sascio).
 */
actual fun createTavroHttpClient(profile: TavroHttpProfile): HttpClient =
    HttpClient(OkHttp).configured(profile)

/**
 * Wrap an existing OkHttpClient as a [TavroHttp] without changing what
 * carries the bytes. Used by Wave 4 call sites that receive their client
 * (and by tests injecting an interceptor-backed mock client).
 *
 * Wrappers are cached per (client identity, profile): call sites that
 * resolve their client per call (the old `DohDns.metadataClient` getter
 * pattern) get the same wrapper back instead of rebuilding a Ktor client
 * per request, and identity-based in-flight coalescing keys in
 * TmdbBridge keep working. Both map key and value are weak, so a
 * discarded wrapper/client pair is not retained.
 */
/**
 * Weak cache key with strict identity semantics. A plain WeakHashMap keys
 * by equals()/hashCode(): OkHttpClient itself does not override them, but
 * a subclass or test double that does could make two distinct clients
 * collide and silently share a wrapper (wrong transport, wrong identity
 * for coalescing). Identity hash + referential equality pin the key to
 * the exact client instance while still letting it be collected.
 */
private class WeakIdentityKey(referent: OkHttpClient) :
    WeakReference<OkHttpClient>(referent) {
    private val identityHash: Int = System.identityHashCode(referent)

    override fun hashCode(): Int = identityHash

    override fun equals(other: Any?): Boolean =
        other is WeakIdentityKey && get() != null && get() === other.get()
}

private val wrapperCache:
    MutableMap<WeakIdentityKey, MutableMap<TavroHttpProfile, WeakReference<TavroHttp>>> =
    HashMap()

fun OkHttpClient.asTavroHttp(
    profile: TavroHttpProfile = TavroHttpProfiles.tmdbMetadata,
): TavroHttp {
    synchronized(wrapperCache) {
        // WeakHashMap expunged cleared keys itself; HashMap does not.
        wrapperCache.keys.removeAll { it.get() == null }
        val key = WeakIdentityKey(this)
        wrapperCache[key]?.get(profile)?.get()?.let { return it }
        val wrapper = createAndroidTavroHttp(profile, this)
        wrapperCache.getOrPut(key) { mutableMapOf() }[profile] =
            WeakReference(wrapper)
        return wrapper
    }
}
