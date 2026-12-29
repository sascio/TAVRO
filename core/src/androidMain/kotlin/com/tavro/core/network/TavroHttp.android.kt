package com.tavro.core.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.OkHttpClient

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
