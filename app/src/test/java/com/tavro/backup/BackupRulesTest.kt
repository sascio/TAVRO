package com.tavro.backup

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * Phase 1 security hardening: tokens and other credentials must stay out of
 * Android cloud backups and device-to-device transfers, while legitimate
 * non-sensitive data (app files, onboarding flags, launch counters) remains
 * eligible for backup. Parses the real manifest + rule XMLs from the source
 * tree and asserts the exclusion contract used on-device.
 */
class BackupRulesTest {

    private fun xmlFile(name: String): File {
        val candidates = listOf(
            File("src/main/res/xml/$name"),      // working dir = app module
            File("app/src/main/res/xml/$name"),  // working dir = repo root
            File("../app/src/main/res/xml/$name"),
        )
        return candidates.firstOrNull { it.exists() }
            ?: throw AssertionError("cannot locate src/main/res/xml/$name (tried ${candidates.map { it.path }})")
    }

    private fun parse(file: File): Element {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        return doc.documentElement
    }

    private fun excludesIn(section: Element): Set<Pair<String, String>> {
        val out = mutableSetOf<Pair<String, String>>()
        val nodes = section.getElementsByTagName("exclude")
        for (i in 0 until nodes.length) {
            val el = nodes.item(i) as Element
            out += el.getAttribute("domain") to el.getAttribute("path")
        }
        return out
    }

    private val sensitiveExcludes = setOf(
        "file" to "datastore/",
        "file" to "datastore/tavro_settings.preferences_pb",
        "file" to "datastore/tavro_ai_vault.preferences_pb",
        "file" to "datastore/tavro_gifts.preferences_pb",
        "database" to "tavro_database",
        "database" to "tavro_database-journal",
        "database" to "tavro_database-shm",
        "database" to "tavro_database-wal",
        "sharedpref" to "trakt_auth_prefs.xml",
        "sharedpref" to "simkl_auth_prefs.xml",
        // Third-party plugin code + repository list must not silently
        // return on restore; re-adding repositories is the fresh
        // install decision. Configuration export/import (user-initiated,
        // inspect-then-confirm) is the consent-based path for repo URLs.
        // Download records carry signed stream URLs + request headers in
        // plain JSON; the media files are not backed up, so the record
        // must not travel either (AtomicFile .bak included).
        "file" to "download_metadata.json",
        "file" to "download_metadata.json.bak",
        // Telemetry state stays on the device that produced it: the
        // anonymous install hash must not link a restored install to
        // the old device, crash consent must not carry over silently,
        // and queued crash reports (sanitized stack, device model,
        // breadcrumbs, install hash) never travel in a backup.
        "sharedpref" to "tavro_telemetry.xml",
        "file" to "tavro_pending_crashes/",
        "file" to "plugins/",
        "file" to "js_plugins/",
    )

    @Test
    fun backupRules_excludeAllSensitiveLocations() {
        val root = parse(xmlFile("backup_rules.xml"))
        assertEquals("full-backup-content", root.tagName)
        val excludes = excludesIn(root)
        for (required in sensitiveExcludes) {
            assertTrue(
                "backup_rules.xml must exclude $required (have: $excludes)",
                required in excludes,
            )
        }
    }

    @Test
    fun backupRules_preserveLegitimateNonSensitiveBackupPaths() {
        val excludes = excludesIn(parse(xmlFile("backup_rules.xml")))
        // Non-sensitive data must remain backed up: onboarding flags file,
        // launch counter prefs, and the whole files/ tree.
        assertFalse("tavro_settings.xml holds only onboarding flags", "sharedpref" to "tavro_settings.xml" in excludes)
        assertFalse("tavro_session.xml holds only a launch counter", "sharedpref" to "tavro_session.xml" in excludes)
        assertFalse("files/ must stay backed up", "file" to "files/" in excludes)
        assertFalse("no blanket shared_prefs exclusion", excludes.any { it.first == "sharedpref" && it.second == "*.xml" })
    }

    @Test
    fun dataExtractionRules_excludeSensitivePathsInCloudBackupAndDeviceTransfer() {
        val root = parse(xmlFile("data_extraction_rules.xml"))
        assertEquals("data-extraction-rules", root.tagName)

        val cloud = root.getElementsByTagName("cloud-backup").item(0) as? Element
            ?: throw AssertionError("cloud-backup section missing")
        val transfer = root.getElementsByTagName("device-transfer").item(0) as? Element
            ?: throw AssertionError("device-transfer section missing")

        for (section in listOf(cloud to "cloud-backup", transfer to "device-transfer")) {
            val excludes = excludesIn(section.first)
            for (required in sensitiveExcludes) {
                assertTrue(
                    "${section.second} must exclude $required (have: $excludes)",
                    required in excludes,
                )
            }
        }
    }

    @Test
    fun manifest_keepsAutoBackupEnabledAndPointsAtBothRuleFiles() {
        val manifestCandidates = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml"),
            File("../app/src/main/AndroidManifest.xml"),
        )
        val manifest = manifestCandidates.firstOrNull { it.exists() }
            ?: throw AssertionError("cannot locate AndroidManifest.xml")
        val text = manifest.readText()
        assertTrue(
            "allowBackup must stay enabled for legitimate backups",
            text.contains("""android:allowBackup="true""""),
        )
        assertTrue("fullBackupContent must reference @xml/backup_rules", text.contains("""android:fullBackupContent="@xml/backup_rules""""))
        assertTrue("dataExtractionRules must reference @xml/data_extraction_rules", text.contains("""android:dataExtractionRules="@xml/data_extraction_rules""""))
    }

    @Test
    fun ruleFiles_areWellFormedXmlWithoutIncludes() {
        for (name in listOf("backup_rules.xml", "data_extraction_rules.xml")) {
            val root = parse(xmlFile(name))
            val includes = root.getElementsByTagName("include")
            assertEquals(
                "$name: exclusion-only rules (an <include> would silently narrow the default allow-all)",
                0,
                includes.length,
            )
        }
    }
}
