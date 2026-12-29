package com.tavro.data.sync

import com.tavro.data.sync.supabase.CloudSyncUrlSanitizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CloudSyncUrlSanitizerTest {

    @Test
    fun plainArtworkUrlPassesThrough() {
        val url = "https://image.tmdb.org/t/p/w500/sample.jpg"
        assertEquals(url, CloudSyncUrlSanitizer.sanitizeCloudUrl(url))
    }

    @Test
    fun signedQueryStringIsKept() {
        val url = "https://cdn.example.com/poster.jpg?sig=abc123&exp=999"
        assertEquals(url, CloudSyncUrlSanitizer.sanitizeCloudUrl(url))
    }

    @Test
    fun userInfoCredentialsAreStrippedBeforeUpload() {
        assertEquals(
            "https://cdn.example.com/poster.jpg",
            CloudSyncUrlSanitizer.sanitizeCloudUrl("https://user:pass@cdn.example.com/poster.jpg")
        )
        assertEquals(
            "https://cdn.example.com:8443/poster.jpg?sig=abc",
            CloudSyncUrlSanitizer.sanitizeCloudUrl("https://token@cdn.example.com:8443/poster.jpg?sig=abc")
        )
    }

    @Test
    fun atSignInPathOrQueryIsNotUserInfo() {
        val url = "https://cdn.example.com/@user/poster.jpg?next=a@b"
        assertEquals(url, CloudSyncUrlSanitizer.sanitizeCloudUrl(url))
    }

    @Test
    fun dataUrlsOverlongAndBlankAreDropped() {
        assertNull(CloudSyncUrlSanitizer.sanitizeCloudUrl("data:image/png;base64,AAAA"))
        assertNull(CloudSyncUrlSanitizer.sanitizeCloudUrl("https://example.com/" + "a".repeat(501)))
        assertNull(CloudSyncUrlSanitizer.sanitizeCloudUrl(""))
        assertNull(CloudSyncUrlSanitizer.sanitizeCloudUrl("   "))
        assertNull(CloudSyncUrlSanitizer.sanitizeCloudUrl(null))
    }

    @Test
    fun logRedactionKeepsHostOnly() {
        assertEquals(
            "repo.example.com",
            CloudSyncUrlSanitizer.redactedHostForLog("https://user:pass@repo.example.com/path/manifest.json?key=secret")
        )
        assertEquals(
            "repo.example.com:8443",
            CloudSyncUrlSanitizer.redactedHostForLog("https://repo.example.com:8443/manifest.json")
        )
        assertEquals("<invalid-url>", CloudSyncUrlSanitizer.redactedHostForLog("not-a-url"))
        assertEquals("<invalid-url>", CloudSyncUrlSanitizer.redactedHostForLog(""))
    }
}
