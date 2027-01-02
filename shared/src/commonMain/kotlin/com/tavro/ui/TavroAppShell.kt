// Expert DK round28 (sascio, 2026-12-31). Compile UNVERIFIED. UNWIRED:
// TavroApp() stays the entry-proof tab shell and ContentView keeps the
// placeholder toggle; swapping either is gated (DG REAL-APP-IPA-GATE
// steps 1-6, sascio device decision first). This is the real shell
// prep: caller-resolved tab/overlay slots + common licences sheet,
// with NO entry install, NO DI binding (S6a held), NO secret access,
// and no GiftModels/StreamModels/draft_* reference. The caller that
// eventually owns navigation/state fills the slots; a null slot
// renders an honest not-wired EmptyState, never fake content.
// Colour scheme duplicates TavroApp's private entry scheme (same
// landed Color.kt values) only until the gated swap, when TavroApp()
// becomes a thin wrapper over this shell and the duplicate is deleted.
package com.tavro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.tavro.ui.components.EmptyState
import com.tavro.ui.licences.LicenceDocument
import com.tavro.ui.licences.LicenceSheet
import com.tavro.ui.licences.defaultLicenceDocuments
import com.tavro.ui.navigation.LocalNavbarVisible
import com.tavro.ui.navigation.NavTab
import com.tavro.ui.navigation.PRIMARY_PILL_TABS
import com.tavro.ui.theme.Accent
import com.tavro.ui.theme.AppShapes
import com.tavro.ui.theme.Background
import com.tavro.ui.theme.Error
import com.tavro.ui.theme.Outline
import com.tavro.ui.theme.SurfaceHigh
import com.tavro.ui.theme.SurfaceLow
import com.tavro.ui.theme.SurfaceMid
import com.tavro.ui.theme.TextPrimary
import com.tavro.ui.theme.TextSecondary
import org.jetbrains.compose.resources.stringResource

private val TavroShellColorScheme = darkColorScheme(
    primary = TextPrimary,
    onPrimary = Background,
    primaryContainer = SurfaceHigh,
    onPrimaryContainer = TextPrimary,
    secondary = TextPrimary,
    onSecondary = Background,
    secondaryContainer = SurfaceLow,
    onSecondaryContainer = TextPrimary,
    tertiary = Accent,
    background = Background,
    onBackground = TextPrimary,
    surface = SurfaceLow,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceMid,
    onSurfaceVariant = TextSecondary,
    outline = Outline,
    error = Error,
)

/**
 * Caller-resolved screen slots. Every slot is optional: null means
 * that destination is not composed yet (honest placeholder), which is
 * the state until the gated swap wires real screens. [overlay] is
 * where a caller puts player/dialog layers above the tab content;
 * the shell never constructs them itself.
 */
data class TavroAppShellSlots(
    val home: (@Composable () -> Unit)? = null,
    val search: (@Composable () -> Unit)? = null,
    val discover: (@Composable () -> Unit)? = null,
    val library: (@Composable () -> Unit)? = null,
    val profile: (@Composable () -> Unit)? = null,
    val overlay: (@Composable () -> Unit)? = null,
)

/** Slot for [tab], or null when the caller has not composed it. */
fun shellSlotFor(
    tab: NavTab,
    slots: TavroAppShellSlots,
): (@Composable () -> Unit)? = when (tab) {
    NavTab.HOME -> slots.home
    NavTab.SEARCH -> slots.search
    NavTab.DISCOVER -> slots.discover
    NavTab.LIBRARY -> slots.library
    NavTab.PROFILE -> slots.profile
}

/**
 * Real app shell (prep). Navigation state is hoisted: the caller owns
 * [selectedTab]/[onTabSelected] (no navigation-compose dep added, no
 * DI read). PROFILE has a slot but no pill entry (PRIMARY_PILL_TABS
 * is the landed four); the caller reaches it from its own header/
 * profile affordance inside a slot, exactly as settings/profile
 * routes normalise to NavTab.PROFILE. Licences are hoisted too:
 * [showLicences] is set by the caller (e.g. About/settings row) and
 * [loadLicenceText] resolves bundled texts; the shell binds neither
 * entry install nor any platform file access.
 */
@Composable
fun TavroAppShell(
    selectedTab: NavTab,
    onTabSelected: (NavTab) -> Unit,
    slots: TavroAppShellSlots,
    modifier: Modifier = Modifier,
    navbarVisible: MutableState<Boolean> = remember { mutableStateOf(true) },
    showLicences: Boolean = false,
    onDismissLicences: () -> Unit = {},
    licenceDocuments: List<LicenceDocument> = defaultLicenceDocuments(),
    loadLicenceText: (LicenceDocument) -> String? = { null },
) {
    MaterialTheme(colorScheme = TavroShellColorScheme, shapes = AppShapes) {
        CompositionLocalProvider(LocalNavbarVisible provides navbarVisible) {
            Box(modifier.fillMaxSize().background(Background)) {
                Column(Modifier.fillMaxSize()) {
                    Box(
                        Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        val slot = shellSlotFor(selectedTab, slots)
                        if (slot != null) {
                            slot()
                        } else {
                            EmptyState(
                                title = stringResource(selectedTab.labelRes),
                                message = "Not wired yet",
                                icon = selectedTab.selectedIcon,
                            )
                        }
                    }
                    if (navbarVisible.value) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            PRIMARY_PILL_TABS.forEach { tab ->
                                val selected = tab == selectedTab
                                Column(
                                    Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            if (selected) SurfaceHigh else SurfaceLow,
                                        )
                                        .clickable { onTabSelected(tab) }
                                        .padding(
                                            horizontal = 16.dp,
                                            vertical = 8.dp,
                                        ),
                                    horizontalAlignment =
                                        Alignment.CenterHorizontally,
                                ) {
                                    Icon(
                                        imageVector = if (selected) {
                                            tab.selectedIcon
                                        } else {
                                            tab.unselectedIcon
                                        },
                                        contentDescription =
                                            stringResource(tab.labelRes),
                                        tint = if (selected) {
                                            TextPrimary
                                        } else {
                                            TextSecondary
                                        },
                                    )
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        color = if (selected) {
                                            TextPrimary
                                        } else {
                                            TextSecondary
                                        },
                                    )
                                }
                            }
                            // Detached profile orb (Android parity:
                            // click -> PROFILE, not a 5th pill).
                            val profileSelected = selectedTab == NavTab.PROFILE
                            Column(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        if (profileSelected) SurfaceHigh else SurfaceLow,
                                    )
                                    .clickable { onTabSelected(NavTab.PROFILE) }
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(
                                    imageVector = if (profileSelected) {
                                        NavTab.PROFILE.selectedIcon
                                    } else {
                                        NavTab.PROFILE.unselectedIcon
                                    },
                                    contentDescription =
                                        stringResource(NavTab.PROFILE.labelRes),
                                    tint = if (profileSelected) {
                                        TextPrimary
                                    } else {
                                        TextSecondary
                                    },
                                )
                                Text(
                                    text = stringResource(NavTab.PROFILE.labelRes),
                                    color = if (profileSelected) {
                                        TextPrimary
                                    } else {
                                        TextSecondary
                                    },
                                )
                            }
                        }
                    }
                }
                slots.overlay?.invoke()
                if (showLicences) {
                    LicenceSheet(
                        onDismiss = onDismissLicences,
                        documents = licenceDocuments,
                        loadLicenceText = loadLicenceText,
                    )
                }
            }
        }
    }
}
