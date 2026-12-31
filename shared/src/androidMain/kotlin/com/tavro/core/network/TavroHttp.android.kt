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
 * Default Android client: the standard DohDns-configured OkHttpClient,
 * exactly what AniSkipClient/SubDlClient built for themselves before
 * Wave 1 (Expert CQ, sascio: DohDns now in :shared androidMain, so
 * this actual reaches parity with :core, closing the plain-OkHttp
 * divergence Expert CM documented). Clients that deliberately used a
 * different transport (e.g. FeedbackHubClient's plain client, no
 * DoH/telemetry) inject their own via [createAndroidTavroHttp]
 * instead of silently gaining DohDns. Telemetry note: the bound
 * client carries bandwidth/vault telemetry only if the wiring slice
 * has called DohDns.bindTelemetry first (see DohDns KDoc); nothing
 * binds it yet and nothing in :shared calls this yet (unwired).
 */
actual fun createTavroHttpClient(profile: TavroHttpProfile): HttpClient =
    HttpClient(OkHttp) {
        engine { preconfigured = DohDns.createOkHttpClient() }
    }.configured(profile)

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

// DohDns.metadataClient changes identity once initHttpCache() installs
// the disk-cache/ForceCache derived client, and the pre-migration code
// read the getter per call so it always picked the cached variant.
// Resolving per call here preserves that; asTavroHttp's identity cache
// keeps it cheap.

/** TmdbBridge / ProviderRepository transport: DohDns.metadataClient under the seam. */
fun metadataTavroHttp(): TavroHttp =
    DohDns.metadataClient.asTavroHttp(TavroHttpProfiles.tmdbMetadata)

/** TmdbMediaExtrasClient transport: same metadata client, its 8s/10s profile. */
fun tmdbExtrasTavroHttp(): TavroHttp =
    DohDns.metadataClient.asTavroHttp(TavroHttpProfiles.tmdbExtras)

/**
 * AniListClient transport (Wave 7): the same DohDns.metadataClient
 * TavroApp always injected into AniList, under the metadata profile.
 * TavroApp calls this once at startup, exactly where it used to pass
 * DohDns.metadataClient itself, so the captured underlying client is
 * the same one AniList always used; asTavroHttp's identity cache keeps
 * the wrapper stable for that client. The per-attempt 10s cap
 * AniList sets on every request sits below both profile timeouts, so
 * attempt behaviour matches the pre-migration client.
 */
fun aniListTavroHttp(): TavroHttp =
    DohDns.metadataClient.asTavroHttp(TavroHttpProfiles.metadata)
