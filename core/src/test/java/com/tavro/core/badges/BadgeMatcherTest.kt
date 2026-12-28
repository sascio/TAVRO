package com.tavro.core.badges

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Badge JSON parsing, evidence-based matching, ordering, deduplication,
 * and missing-metadata behavior.
 */
class BadgeMatcherTest {

    private val sampleConfig = """
        {
          "version": 2,
          "badges": [
            {"id": "dolby_atmos", "label": "Dolby Atmos", "category": "audio", "priority": 90,
             "patterns": ["dolby atmos", "atmos"]},
            {"id": "4k", "label": "4K", "category": "video", "priority": 95,
             "patterns": ["4k", "2160"], "minResolutionHeight": 2000},
            {"id": "hdr10", "label": "HDR10", "category": "video", "priority": 80,
             "patterns": ["hdr10"]},
            {"id": "surround_51", "label": "5.1", "category": "audio", "priority": 70,
             "patterns": ["5.1"]},
            {"id": "no_evidence", "label": "Quantum Dot", "category": "video", "priority": 99,
             "patterns": ["quantum dot"]}
          ]
        }
    """.trimIndent()

    // ------------------------------------------------------------------
    // Parsing
    // ------------------------------------------------------------------

    @Test
    fun parseReadsFullConfig() {
        val config = BadgeMatcher.parse(sampleConfig)
        assertEquals(2, config.version)
        assertEquals(5, config.badges.size)
        val atmos = config.badges.first { it.id == "dolby_atmos" }
        assertEquals("Dolby Atmos", atmos.label)
        assertEquals("audio", atmos.category)
        assertEquals(90, atmos.priority)
        assertEquals(listOf("dolby atmos", "atmos"), atmos.patterns)
        assertEquals(2000, config.badges.first { it.id == "4k" }.minResolutionHeight)
    }

    @Test
    fun parseToleratesMissingOptionalFields() {
        val minimal = """{"badges":[{"id":"x","label":"X"}]}"""
        val config = BadgeMatcher.parse(minimal)
        assertEquals(1, config.badges.size)
        val def = config.badges.first()
        assertEquals("other", def.category)
        assertEquals(100, def.priority)
        assertTrue(def.patterns.isEmpty())
        assertEquals(null, def.minResolutionHeight)
    }

    @Test
    fun parseSkipsMalformedEntriesAndDuplicates() {
        val mixed = """
            {"badges":[
              {"id":"ok","label":"OK","patterns":["ok"]},
              {"label":"missing id"},
              {"id":"","label":"blank id"},
              {"id":"ok","label":"duplicate id"},
              {"id":"ok2","label":"OK2","priority":"not-a-number"}
            ]}
        """.trimIndent()
        val config = BadgeMatcher.parse(mixed)
        val ids = config.badges.map { it.id }
        assertTrue("ids=$ids", ids.contains("ok"))
        assertFalse("ids=$ids", ids.contains("ok2")) // bad priority type → entry skipped
        assertEquals(1, ids.count { it == "ok" }) // deduped by id
        assertEquals(1, ids.size)
    }

    @Test
    fun parseNeverThrowsOnGarbage() {
        assertTrue(BadgeMatcher.parse("").badges.isEmpty())
        assertTrue(BadgeMatcher.parse("not json").badges.isEmpty())
        assertTrue(BadgeMatcher.parse("{").badges.isEmpty())
        assertTrue(BadgeMatcher.parse("""{"badges":"wrong type"}""").badges.isEmpty())
        // salvage path: badges array survives an unknown/broken wrapper field
        val salvage = BadgeMatcher.parse("""{"version":"x","badges":[{"id":"a","label":"A","patterns":["a"]}]}""")
        assertEquals(1, salvage.badges.size)
    }

    @Test
    fun defaultConfigIsWellFormedAndStarterOnly() {
        val config = BadgeMatcher.defaultConfig()
        assertTrue(config.badges.isNotEmpty())
        assertEquals(config.badges.size, config.badges.distinctBy { it.id }.size)
        config.badges.forEach {
            assertTrue(it.id.isNotBlank())
            assertTrue(it.label.isNotBlank())
            assertTrue("patterns for ${it.id}", it.patterns.isNotEmpty())
        }
    }

    // ------------------------------------------------------------------
    // Matching — evidence only, never invent
    // ------------------------------------------------------------------

    @Test
    fun matchesOnlyBadgesWithRealMetadataEvidence() {
        val config = BadgeMatcher.parse(sampleConfig)
        val source = BadgeSource(
            serverName = "Torrentio",
            quality = "4K HDR10 DDP5.1 Atmos",
            hdrType = "HDR10",
            audioFormat = "Dolby Atmos",
        )
        val labels = BadgeMatcher.match(config, source).map { it.label }
        assertTrue(labels.contains("4K"))
        assertTrue(labels.contains("HDR10"))
        assertTrue(labels.contains("Dolby Atmos"))
        assertTrue(labels.contains("5.1"))
        // "quantum dot" has priority 99 but no evidence — must NOT appear
        assertFalse(labels.contains("Quantum Dot"))
    }

    @Test
    fun neverInventsBadgesWhenMetadataMissing() {
        val config = BadgeMatcher.parse(sampleConfig)
        val plain = BadgeSource(serverName = "Default", quality = "Auto")
        assertTrue(BadgeMatcher.match(config, plain).isEmpty())
        assertTrue(BadgeMatcher.match(config, BadgeSource()).isEmpty())
    }

    @Test
    fun resolutionHeightGateSuppressesTextOnlyClaims() {
        val config = BadgeMatcher.parse(sampleConfig)
        // Text claims 4K but the actual track is 1080p → gated out
        val lowHeight = BadgeSource(quality = "4K", height = 1080)
        assertFalse(BadgeMatcher.match(config, lowHeight).map { it.label }.contains("4K"))
        // Same text with a real 2160p track → allowed
        val real4k = BadgeSource(quality = "4K", height = 2160)
        assertTrue(BadgeMatcher.match(config, real4k).map { it.label }.contains("4K"))
        // Unknown height falls back to textual evidence (metadata said 4K)
        val unknownHeight = BadgeSource(quality = "2160p")
        assertTrue(BadgeMatcher.match(config, unknownHeight).map { it.label }.contains("4K"))
    }

    @Test
    fun ordersByPriorityThenConfigOrderAndDedups() {
        val config = BadgeMatcher.parse(sampleConfig)
        val source = BadgeSource(quality = "4K HDR10 DDP5.1 Dolby Atmos")
        val matched = BadgeMatcher.match(config, source)
        val ids = matched.map { it.id }
        // priority:4k(95) > atmos(90) > hdr10(80) >5.1(70)
        assertEquals(listOf("4k", "dolby_atmos", "hdr10", "surround_51"), ids)
        // dedup guarantee: no repeated ids even with overlapping patterns
        assertEquals(ids.size, ids.distinct().size)
    }

    @Test
    fun caseInsensitiveEvidenceMatching() {
        val config = BadgeMatcher.parse(sampleConfig)
        val source = BadgeSource(audioFormat = "DOLBY ATMOS", hdrType = "Hdr10")
        val labels = BadgeMatcher.match(config, source).map { it.label }
        assertTrue(labels.contains("Dolby Atmos"))
        assertTrue(labels.contains("HDR10"))
    }

    @Test
    fun regexPatternsAreSupportedAndDefended() {
        val config = BadgeConfig(
            badges = listOf(
                BadgeDefinition(
                    id = "dts_x",
                    label = "DTS:X",
                    patterns = emptyList(),
                    regex = listOf("""dts[ :-]?x"""),
                ),
                BadgeDefinition(
                    id = "broken",
                    label = "Broken",
                    patterns = emptyList(),
                    regex = listOf("("), // invalid regex must not crash
                ),
            ),
        )
        val hit = BadgeMatcher.match(config, BadgeSource(quality = "DTS-X MA"))
        assertEquals(listOf("dts_x"), hit.map { it.id })
        val miss = BadgeMatcher.match(config, BadgeSource(quality = "AAC"))
        assertTrue(miss.isEmpty())
    }
}
