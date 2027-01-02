// Expert GG round49 (sascio). Compile UNVERIFIED; CI gate.
// Pins QuickProfileSwitcherDialog pure derivations against shipped
// :app semantics: row action branch, subtitle precedence, ring
// accent, badges, dialog motion formulas. Opaque ids only; the
// projection carries no pin/hash/cosmetic key by construction.
package com.tavro.ui.profile

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class QuickProfileSwitcherDialogTest {

    private fun item(
        id: String = "p1",
        avatarId: String = "default1",
        typeDisplayName: String = "Standard",
        isKids: Boolean = false,
        isPinLocked: Boolean = false,
        bannerTitle: String? = null,
        hasAccentBackdrop: Boolean = false,
    ): QuickProfileItem = QuickProfileItem(
        id = id,
        name = "Profile $id",
        avatarId = avatarId,
        typeDisplayName = typeDisplayName,
        isKids = isKids,
        isPinLocked = isPinLocked,
        bannerTitle = bannerTitle,
        hasAccentBackdrop = hasAccentBackdrop,
    )

    @Test
    fun actionBranchActiveLockedUnlocked() {
        // Active wins even when PIN-locked (shipped id check first).
        assertEquals(
            QuickProfileAction.DISMISS_ONLY,
            quickProfileAction(item(isPinLocked = true), activeProfileId = "p1"),
        )
        assertEquals(
            QuickProfileAction.REQUEST_UNLOCK,
            quickProfileAction(item(isPinLocked = true), activeProfileId = "p2"),
        )
        assertEquals(
            QuickProfileAction.SELECT,
            quickProfileAction(item(), activeProfileId = "p2"),
        )
        assertEquals(
            QuickProfileAction.SELECT,
            quickProfileAction(item(), activeProfileId = null),
        )
    }

    @Test
    fun subtitlePrecedenceBannerKidsType() {
        assertEquals(
            "Banner Title",
            quickProfileSubtitle(item(isKids = true, bannerTitle = "Banner Title")),
        )
        assertEquals(
            QuickProfileSubtitleKind.BANNER,
            quickProfileSubtitleKind(item(bannerTitle = "Banner Title")),
        )
        // Blank banner title does not shadow kids/type.
        assertEquals("Kids profile", quickProfileSubtitle(item(isKids = true, bannerTitle = " ")))
        assertEquals("Master", quickProfileSubtitle(item(typeDisplayName = "Master")))
    }

    @Test
    fun ringAccentIsOpaquePrefixOnly() {
        assertTrue(quickProfileRingIsAccent("gift:opaque"))
        assertFalse(quickProfileRingIsAccent("default1"))
        assertFalse(quickProfileRingIsAccent("custom:gift:x"))
    }

    @Test
    fun badgesLockAndActiveIndependent() {
        assertEquals(
            QuickProfileBadges(showLock = true, showActive = true),
            quickProfileBadges(item(isPinLocked = true), isActive = true),
        )
        assertEquals(
            QuickProfileBadges(showLock = false, showActive = false),
            quickProfileBadges(item(), isActive = false),
        )
    }

    @Test
    fun dialogMotionShippedFormulas() {
        // Frosted, mid-enter: scrim 0.65*0.5, scale .94+.06*.5, ty .5*24.
        val frosted = quickProfileDialogMotion(0.5f, isLiquidGlass = false, reduceMotion = false)
        assertTrue(abs(frosted.scrimAlpha - 0.325f) < 0.0001f)
        assertTrue(abs(frosted.cardScale - 0.97f) < 0.0001f)
        assertTrue(abs(frosted.cardTranslationY - 12f) < 0.0001f)
        // Liquid, start: scrim 0, scale .90, ty 28.
        val liquid = quickProfileDialogMotion(0f, isLiquidGlass = true, reduceMotion = false)
        assertTrue(abs(liquid.scrimAlpha - 0f) < 0.0001f)
        assertTrue(abs(liquid.cardScale - 0.90f) < 0.0001f)
        assertTrue(abs(liquid.cardTranslationY - 28f) < 0.0001f)
        // Reduce motion pins settled values regardless of animVal.
        val reduced = quickProfileDialogMotion(0f, isLiquidGlass = true, reduceMotion = true)
        assertTrue(abs(reduced.scrimAlpha - 0.48f) < 0.0001f)
        assertTrue(abs(reduced.cardScale - 1f) < 0.0001f)
        assertTrue(abs(reduced.cardTranslationY - 0f) < 0.0001f)
        // Overshoot clamps scrim to target.
        val over = quickProfileDialogMotion(1.2f, isLiquidGlass = false, reduceMotion = false)
        assertTrue(abs(over.scrimAlpha - 0.65f) < 0.0001f)
    }
}
