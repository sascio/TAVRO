// Expert W round6 navigation/home (sascio): EXTRACTION of PR77 FloatingNavbar.kt
// lines 1477-1497 (calculateSideRailStartClearance) verbatim; NavbarStyle rebound
// data.preferences -> com.tavro.core (landed PreferencesApi, FLOATING/DOCKED;
// GlassStyle rebind precedent). Dimens navRail* members landed. HELD:
// FloatingNavbar/FrostedNavigationRail/NavbarRow (android Build/Paint,
// DetachedProfileAvatarOrb -> ProfileAvatarImage absent). When FloatingNavbar
// lands, its duplicate MUST be deleted (canonical here, NavigationCommon
// precedent). Compile UNVERIFIED (lead push + CI gate).
package com.tavro.ui.navigation

import androidx.compose.ui.unit.dp
import com.tavro.core.NavbarStyle
import com.tavro.ui.theme.Dimens


/**
 * Computes the horizontal start clearance needed by screen content when [FrostedNavigationRail]
 * is overlaid on the start edge, including system cutout/navigation bar insets on that edge.
 */
fun calculateSideRailStartClearance(
    style: NavbarStyle,
    isCompactHeight: Boolean,
    leftSysInset: androidx.compose.ui.unit.Dp
): androidx.compose.ui.unit.Dp {
    val railBodyWidth = when (style) {
        NavbarStyle.FLOATING -> if (isCompactHeight) Dimens.navRailWidthCompact else Dimens.navRailTabletFloatingWidth
        NavbarStyle.DOCKED -> if (isCompactHeight) Dimens.navRailWidthCompact else Dimens.navRailWidthTablet
    }
    val outerGap = if (style == NavbarStyle.FLOATING) Dimens.navRailOuterMargin else 0.dp
    return leftSysInset + outerGap + railBodyWidth
}

