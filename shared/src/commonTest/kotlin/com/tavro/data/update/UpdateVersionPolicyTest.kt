// TAVRO update chain slice (sascio, round19 BZ): pure version-policy tests,
// kotlin-test only. Compile UNVERIFIED (lead push + CI gate).
package com.tavro.data.update

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdateVersionPolicyTest {

    @Test
    fun newerCoreIsNewer() {
        assertTrue(isRemoteVersionNewer("1.0.0", "v1.0.1"))
        assertTrue(isRemoteVersionNewer("1.9.9", "2.0.0"))
        assertFalse(isRemoteVersionNewer("2.0.0", "v1.9.9"))
        assertFalse(isRemoteVersionNewer("1.0.0", "v1.0.0"))
    }

    @Test
    fun stableOutranksPrereleaseOfSameCore() {
        assertTrue(isRemoteVersionNewer("1.0.0-beta.2", "v1.0.0"))
        assertFalse(isRemoteVersionNewer("1.0.0", "v1.0.0-beta.2"))
    }

    @Test
    fun prereleaseIdentifiersCompareNumerically() {
        assertTrue(isRemoteVersionNewer("1.0.0-beta.2", "v1.0.0-beta.11"))
        assertFalse(isRemoteVersionNewer("1.0.0-beta.11", "v1.0.0-beta.2"))
        assertTrue(isRemoteVersionNewer("1.0.0-alpha", "v1.0.0-alpha.1"))
    }

    @Test
    fun buildMetadataIgnoredAndMissingCorePartsAreZero() {
        assertFalse(isRemoteVersionNewer("1.0.0+build5", "v1.0"))
        assertTrue(isRemoteVersionNewer("1.0", "v1.0.1+build5"))
    }

    @Test
    fun unparseableVersionsAreNeverNewer() {
        assertFalse(isRemoteVersionNewer("1.0.0", "release-x"))
        assertFalse(isRemoteVersionNewer("", "v9.9.9"))
        assertFalse(isRemoteVersionNewer("1.0.0", ""))
        assertNull(parseVersion(null))
        assertNull(parseVersion("  "))
        assertNull(parseVersion("1.x.0"))
    }

    @Test
    fun parseVersionShape() {
        val parsed = parseVersion("V2.3.4-rc.1")
        assertEquals(listOf(2L, 3L, 4L), parsed?.core)
        assertEquals(listOf("rc", "1"), parsed?.prerelease)
    }

    @Test
    fun prereleaseDetection() {
        assertTrue(isPrereleaseVersion("v1.2.0-beta.1"))
        assertFalse(isPrereleaseVersion("v1.2.0"))
        assertFalse(isPrereleaseVersion(null))
        assertFalse(isPrereleaseVersion("junk"))
    }
}
