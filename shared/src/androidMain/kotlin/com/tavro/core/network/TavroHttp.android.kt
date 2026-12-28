package com.tavro.core.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp

/**
 * Android: Ktor on the OkHttp engine.
 *
 * During migration this is where the existing preconfigured OkHttpClient
 * (custom DNS/DoH, shared connection pool, disk cache, interceptors) is
 * injected via `engine { preconfigured = ... }`, so Android behaviour stays
 * on the exact same transport while call sites move to the common seam.
 * The spike uses a plain engine because :shared does not depend on :core yet.
 */
actual fun createTavroHttpClient(profile: TavroHttpProfile): HttpClient =
    HttpClient(OkHttp).configured(profile)
