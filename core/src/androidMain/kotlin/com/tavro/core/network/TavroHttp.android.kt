package com.tavro.core.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.OkHttpClient
import java.lang.ref.WeakReference
import java.util.Collections
import java.util.WeakHashMap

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
 * Wave 1. Clients that deliberately used a different transport (e.g.
 * FeedbackHubClient's plain client, no DoH/telemetry) inject their own
 * via [createAndroidTavroHttp] instead of silently gaining DohDns.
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
private val wrapperCache: MutableMap<OkHttpClient, MutableMap<TavroHttpProfile, WeakReference<TavroHttp>>> =
    Collections.synchronizedMap(WeakHashMap())

fun OkHttpClient.asTavroHttp(
    profile: TavroHttpProfile = TavroHttpProfiles.tmdbMetadata,
): TavroHttp {
    synchronized(wrapperCache) {
        wrapperCache[this]?.get(profile)?.get()?.let { return it }
        val wrapper = createAndroidTavroHttp(profile, this)
        wrapperCache.getOrPut(this) { mutableMapOf() }[profile] = WeakReference(wrapper)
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
