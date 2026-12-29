package com.tavro.data.icons

import com.tavro.core.gifts.EntitlementSnapshot
import org.junit.Assert.*
import org.junit.Test

class AppIconManagerTest {
    @Test fun allEightBrandedIconsAreFreeAndDistinct() {
        val options = AppIconManager.allIcons
        assertEquals(8, options.size)
        assertEquals(8, options.map { it.id }.toSet().size)
        assertEquals(8, options.map { it.aliasClassName }.toSet().size)
        assertEquals(8, options.map { it.assetPath }.toSet().size)
        assertTrue(options.all { it.isFree && it.cosmeticKey == null && it.vaultStoragePath == null })
        assertTrue(options.all { AppIconManager.isUnlocked(it, EntitlementSnapshot.EMPTY) })
    }
    @Test fun unknownIconFallsBackAndFreeVariantPersistsWithoutAnAccount() {
        assertEquals("imperial_gold", AppIconManager.resolveIconIdOrFallback("imperial_gold", EntitlementSnapshot.EMPTY))
        assertEquals(AppIconManager.DEFAULT_ICON_ID, AppIconManager.resolveIconIdOrFallback("unknown", EntitlementSnapshot.EMPTY))
    }
}
