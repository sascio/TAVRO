package com.tavro.download

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Download / share surface pins: removal from a (possibly shared,
 * user-chosen) download folder must be exact-match only, and the
 * FileProvider must expose nothing beyond the update-APK cache.
 */
class DownloadSurfaceSecurityTest {

    @Test
    fun ownedEntry_matchesOnlyShapesTheEngineCreates() {
        val id = "tt123_s1e2"
        assertTrue(DownloadEngine.isOwnedDownloadEntry("tt123_s1e2", id)) // HLS dir
        assertTrue(DownloadEngine.isOwnedDownloadEntry("tt123_s1e2.part", id))
        assertTrue(DownloadEngine.isOwnedDownloadEntry("Some_Title-tt123_s1e2.mkv", id))
        assertTrue(DownloadEngine.isOwnedDownloadEntry("Some_Title-tt123_s1e2.mp4.idx", id))
        assertTrue(DownloadEngine.isOwnedDownloadEntry("Some_Title-tt123_s1e2.ts", id))
    }

    @Test
    fun ownedEntry_neverSubstringMatches() {
        // A short id must not claim another download or a user file that
        // merely contains it — the folder may be a shared public folder.
        assertFalse(DownloadEngine.isOwnedDownloadEntry("Title-1234.mkv", "123"))
        assertFalse(DownloadEngine.isOwnedDownloadEntry("holiday123_backup.zip", "123"))
        assertFalse(DownloadEngine.isOwnedDownloadEntry("1234", "123"))
        assertFalse(DownloadEngine.isOwnedDownloadEntry("123.part.bak", "123"))
        assertFalse(DownloadEngine.isOwnedDownloadEntry("Title-123.exe", "123"))
        assertFalse(DownloadEngine.isOwnedDownloadEntry("Title-123.mkv", ""))
        assertFalse(DownloadEngine.isOwnedDownloadEntry("", "123"))
    }

    @Test
    fun ownedEntry_legacyUnsanitizedNamesStillCleanUp() {
        val id = "movie:42"
        assertTrue(DownloadEngine.isOwnedDownloadEntry("movie_42", id))
        assertTrue(DownloadEngine.isOwnedDownloadEntry("movie_42.part", id))
        assertTrue(DownloadEngine.isOwnedDownloadEntry("movie:42", id))
        assertTrue(DownloadEngine.isOwnedDownloadEntry("movie:42.part", id))
        assertTrue(DownloadEngine.isOwnedDownloadEntry("Title-movie_42.webm", id))
    }

    @Test
    fun fileProvider_exposesOnlyUpdateApkCache() {
        val candidates = listOf(
            File("src/main/res/xml/file_paths.xml"),
            File("app/src/main/res/xml/file_paths.xml"),
            File("../app/src/main/res/xml/file_paths.xml"),
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: throw AssertionError("cannot locate file_paths.xml")
        val root = DocumentBuilderFactory.newInstance()
            .newDocumentBuilder().parse(file).documentElement
        assertEquals("paths", root.tagName)
        val children = root.childNodes
        val entries = mutableListOf<Pair<String, String>>()
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType == org.w3c.dom.Node.ELEMENT_NODE) {
                val el = node as org.w3c.dom.Element
                entries += el.tagName to el.getAttribute("path")
            }
        }
        // Exactly one scope: internal cache updates/ (the update APK).
        // No external-cache/files/root path may reach downloads,
        // metadata, or plugin files through a granted content URI.
        assertEquals(listOf("cache-path" to "updates/"), entries)
    }
}
