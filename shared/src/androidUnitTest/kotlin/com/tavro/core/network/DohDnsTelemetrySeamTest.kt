package com.tavro.core.network

import okhttp3.Interceptor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Pins for the Expert CQ DohDns move (sascio): the :shared androidMain
 * copy builds DohDns-backed clients by default, and telemetry is
 * absent until the wiring slice binds it via [DohDns.bindTelemetry]
 * (BandwidthEstimator/VaultCallTelemetry have not moved to :shared).
 * Android/JVM only: OkHttpClient does not exist in commonTest/iOS.
 * No network: builders and identity only, no lookup is performed.
 */
class DohDnsTelemetrySeamTest {

    @Test
    fun createOkHttpClientUsesDohDnsByDefaultWithoutTelemetry() {
        DohDns.bindTelemetry(null, null)
        val client = DohDns.createOkHttpClient()
        assertSame(DohDns.DEFAULT, client.dns)
        assertTrue(client.interceptors.isEmpty())
    }

    @Test
    fun boundTelemetryInterceptorIsInstalledPerCall() {
        val interceptor = Interceptor { chain -> chain.proceed(chain.request()) }
        try {
            DohDns.bindTelemetry(null, interceptor)
            val client = DohDns.createOkHttpClient()
            assertEquals(listOf(interceptor), client.interceptors)
        } finally {
            // Global seam: never leak a bound interceptor into other tests.
            DohDns.bindTelemetry(null, null)
        }
    }

    @Test
    fun metadataHelpersReturnStableWrapperPerClientIdentity() {
        // Restored :core helpers resolve DohDns.metadataClient per call;
        // asTavroHttp's identity cache keeps the wrapper stable while
        // the caller holds it (refs retained for the whole test).
        val first = metadataTavroHttp()
        val second = metadataTavroHttp()
        assertSame(first, second)
    }
}
