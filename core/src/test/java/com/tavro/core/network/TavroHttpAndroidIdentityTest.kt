package com.tavro.core.network

import okhttp3.OkHttpClient
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * Identity contract of [OkHttpClient.asTavroHttp]: the same client
 * instance + equal profile returns the identical wrapper (TmdbBridge's
 * identity-based in-flight coalescing keys depend on it), while a
 * different profile or a different client instance never shares one.
 * References are retained for the whole test because the cache holds
 * wrappers weakly by design — identity is only promised while a caller
 * holds the wrapper.
 *
 * Android/JVM only: OkHttpClient does not exist in commonTest/iOS.
 */
class TavroHttpAndroidIdentityTest {

    @Test
    fun sameClientAndProfileReturnsIdenticalWrapper() {
        val client = OkHttpClient.Builder().build()
        val first = client.asTavroHttp(TavroHttpProfiles.tmdbMetadata)
        val second = client.asTavroHttp(TavroHttpProfiles.tmdbMetadata)
        assertSame(first, second)
        // Equal-by-value profile (data class) is the same cache slot.
        val third = client.asTavroHttp(TavroHttpProfile(15_000, 25_000))
        assertSame(first, third)
    }

    @Test
    fun differentProfileOrClientNeverSharesWrapper() {
        val client = OkHttpClient.Builder().build()
        val otherClient = OkHttpClient.Builder().build()
        val metadata = client.asTavroHttp(TavroHttpProfiles.tmdbMetadata)
        val extras = client.asTavroHttp(TavroHttpProfiles.tmdbExtras)
        val other = otherClient.asTavroHttp(TavroHttpProfiles.tmdbMetadata)
        assertNotSame(metadata, extras)
        assertNotSame(metadata, other)
    }
}
