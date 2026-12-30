// TAVRO entry proof (sascio, 2026-12-31) — LOCAL STAGE, compile UNVERIFIED.
// Smallest CMP entry that proves commonMain Compose runs on iOS/Android
// without AppNavHost (last), FloatingNavbar (held: Paint/ProfileAvatarImage/
// LiquidGlassBackdropLayer) or HomeScreen (held: getInstance/CatalogRow).
// Uses only landed symbols at fafc4c0: NavTab/PRIMARY_PILL_TABS/
// LocalNavbarVisible (NavigationCommon), EmptyState, theme Color/AppShapes.
// TavroTheme.kt is NOT landed (LocalContext/getInstance/AppFontManager), so
// this proof builds MaterialTheme directly from landed Color.kt values —
// replace with TavroTheme when it lands; do not grow a second theme here.
// Tab state is local remember only: no navigation-compose dep, no DI
// (TavroDi.install not yet wired at entry points), no player wiring.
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.tavro.ui.components.EmptyState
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

private val TavroEntryColorScheme = darkColorScheme(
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

@Composable
fun TavroApp() {
    MaterialTheme(colorScheme = TavroEntryColorScheme, shapes = AppShapes) {
        var selectedTab by remember { mutableStateOf(NavTab.HOME) }
        val navbarVisible = remember { mutableStateOf(true) }
        CompositionLocalProvider(LocalNavbarVisible provides navbarVisible) {
            Box(Modifier.fillMaxSize().background(Background)) {
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        EmptyState(
                            title = stringResource(selectedTab.labelRes),
                            message = "TAVRO entry proof",
                            icon = selectedTab.selectedIcon,
                        )
                    }
                    if (navbarVisible.value) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            PRIMARY_PILL_TABS.forEach { tab ->
                                val selected = tab == selectedTab
                                Column(
                                    Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (selected) SurfaceHigh else SurfaceLow)
                                        .clickable { selectedTab = tab }
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                        tint = if (selected) TextPrimary else TextSecondary,
                                    )
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        color = if (selected) TextPrimary else TextSecondary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
