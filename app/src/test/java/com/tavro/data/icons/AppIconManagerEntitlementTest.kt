package com.tavro.data.icons

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.tavro.core.gifts.EntitlementSnapshot
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppIconManagerEntitlementTest {
    @Test fun freeAliasStaysEnabledWhenSignedOut() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pm = context.packageManager
        val default = AppIconManager.allIcons.first()
        val selected = AppIconManager.findById("imperial_gold")!!
        for (option in AppIconManager.allIcons) {
            shadowOf(pm).addActivityIfNotPresent(ComponentName(context.packageName, option.aliasClassName))
        }
        assertTrue(AppIconManager.applyAppIcon(context, selected.id))
        AppIconManager.enforceEntitlementIfNeeded(context, EntitlementSnapshot.EMPTY)
        assertEquals(selected.id, AppIconManager.getActiveIconId(context))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, pm.getComponentEnabledSetting(ComponentName(context.packageName, default.aliasClassName)))
    }
}
