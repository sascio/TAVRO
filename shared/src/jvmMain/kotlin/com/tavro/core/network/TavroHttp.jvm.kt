package com.tavro.core.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp

/**
 * JVM actual (new in :shared; :core had no jvm target): Ktor on the
 * OkHttp engine, plain client, mirroring the Android default above.
 * Exists so the common expect resolves on the jvm target (jvmTest /
 * desktop proof); no DohDns/DoH on JVM, same accepted loss as iOS
 * system-DNS. Unwired — nothing calls this yet (sascio).
 */
actual fun createTavroHttpClient(profile: TavroHttpProfile): HttpClient =
    HttpClient(OkHttp).configured(profile)
