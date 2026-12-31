// Expert DN round29 app-slots lane (sascio, 2026-12-31). Head bcbdc78
// (PR #40 kmp/shared-integration, draft). Compile UNVERIFIED. UNWIRED:
// this feeds TavroAppShellSlots.profile only when a caller composes it;
// entry install is NOT bound here (held), TavroApp()/ContentView are
// untouched, and no DI (S6a held), secret, GiftModels, StreamModels or
// draft_* reference is introduced. Census basis (docs APP-SLOTS-CENSUS):
// profile is the only shell slot whose full destination set already
// landed as a caller-resolved assembly (SettingsRootAssembly +
// SettingsPageAssembly, 18 destinations), so it is the safest large
// slot feed. Home/search/library still lack a screen-level assembly
// (rows/tabs only) and stay null in the shell until their own rounds.
// Identity stays caller-side: the account header and the Account /
// TvCompanion pages arrive through slots exactly as SettingsPageAssembly
// already requires; unbound destinations render its honest placeholder.
package com.tavro.ui.profile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.tavro.ui.settings.SettingsDestination
import com.tavro.ui.settings.SettingsPageAssembly
import com.tavro.ui.settings.SettingsPageSlots
import com.tavro.ui.settings.SettingsRootAssembly
import com.tavro.ui.settings.components.OpenSettingsRow

/** What a back press inside the profile slot should do. */
enum class ProfileBackAction {
    /** Pop one destination; the previous page (or root) shows again. */
    POP_DESTINATION,

    /** Stack is empty (settings root): hand back to the caller/shell. */
    EXIT_PROFILE,
}

/** Back semantics for a destination [stack] (empty = settings root). */
fun profileBackAction(stack: List<SettingsDestination>): ProfileBackAction =
    if (stack.isEmpty()) ProfileBackAction.EXIT_PROFILE
    else ProfileBackAction.POP_DESTINATION

/**
 * Push [destination] unless it is already on top (root-row double tap /
 * cross-navigation to the current page must not grow the stack, or back
 * would appear to do nothing once). Returns a new list; never mutates.
 */
fun profilePushDestination(
    stack: List<SettingsDestination>,
    destination: SettingsDestination,
): List<SettingsDestination> =
    if (stack.lastOrNull() == destination) stack else stack + destination

/** Stack after one back press; empty stays empty (caller exits). */
fun profilePopDestination(
    stack: List<SettingsDestination>,
): List<SettingsDestination> =
    if (stack.isEmpty()) stack else stack.dropLast(1)

/**
 * Destination for a deep-link [route], or null for the settings root.
 * "profile"/"settings" (and blank/unknown routes) resolve to the root,
 * mirroring NavigationCommon route normalisation to NavTab.PROFILE;
 * known settings routes resolve through SettingsDestination.fromRoute.
 * Unknown routes never fabricate a page.
 */
fun profileDestinationForRoute(route: String?): SettingsDestination? {
    val normalised = route?.trim()?.trim('/')?.lowercase().orEmpty()
    if (normalised.isEmpty() || normalised == "profile" || normalised == "settings") {
        return null
    }
    return SettingsDestination.fromRoute(normalised)
}

/**
 * True when [destination] renders only through a caller slot (identity
 * pages Account/TvCompanion, and the unlanded Gifts destination, which
 * stays held and must never be bound here) and [slots] does not supply
 * it. Mirrors SettingsPageAssembly's placeholder branches so a caller
 * can audit coverage before composing; every other destination has a
 * landed default page.
 */
fun profileDestinationNeedsCallerSlot(
    destination: SettingsDestination,
    slots: SettingsPageSlots,
): Boolean = when (destination) {
    SettingsDestination.Account -> slots.account == null
    SettingsDestination.TvCompanion -> slots.tvCompanion == null
    SettingsDestination.Gifts -> slots.gifts == null
    else -> false
}

/** Destinations that would show the placeholder with these [slots]. */
fun profilePlaceholderDestinations(
    slots: SettingsPageSlots,
): List<SettingsDestination> =
    SettingsDestination.entries.filter {
        profileDestinationNeedsCallerSlot(it, slots)
    }

/**
 * Profile slot content: settings root + page dispatch with an internal
 * back stack, composed entirely from landed caller-resolved assemblies.
 * The caller owns everything stateful: [isKids] filtering, the identity
 * [headerSlot], per-page [pageSlots] overrides (required for real
 * account/integrations/plugins/storage state, per SettingsPageAssembly),
 * and [onExitProfile] (root back: typically the shell returns to the
 * previous tab). [onOpenLicences] + [licencesLabel] optionally add a
 * root footer row that flips the shell's hoisted showLicences; both
 * must be supplied or neither renders, and the label is caller-resolved
 * so no string resource is invented here.
 */
@Composable
fun ProfileSlotAssembly(
    isKids: Boolean,
    onExitProfile: () -> Unit,
    modifier: Modifier = Modifier,
    initialDestination: SettingsDestination? = null,
    headerSlot: (@Composable () -> Unit)? = null,
    footerSlot: (@Composable () -> Unit)? = null,
    pageSlots: SettingsPageSlots = SettingsPageSlots(),
    licencesLabel: String? = null,
    onOpenLicences: (() -> Unit)? = null,
) {
    val stack = remember(initialDestination) {
        mutableStateListOf<SettingsDestination>().apply {
            initialDestination?.let { add(it) }
        }
    }
    val current = stack.lastOrNull()

    if (current == null) {
        SettingsRootAssembly(
            isKids = isKids,
            onNavigate = { destination ->
                val next = profilePushDestination(stack, destination)
                if (next.size != stack.size) stack.add(destination)
            },
            onBack = onExitProfile,
            modifier = modifier,
            headerSlot = headerSlot,
            footerSlot = {
                footerSlot?.invoke()
                if (licencesLabel != null && onOpenLicences != null) {
                    OpenSettingsRow(
                        title = licencesLabel,
                        onClick = onOpenLicences,
                    )
                }
            },
        )
    } else {
        SettingsPageAssembly(
            destination = current,
            onBack = {
                // Stack is non-empty here, so this is POP_DESTINATION;
                // root back (EXIT_PROFILE) is SettingsRootAssembly above.
                if (profileBackAction(stack) == ProfileBackAction.POP_DESTINATION) {
                    stack.removeAt(stack.lastIndex)
                }
            },
            onNavigate = { destination ->
                val next = profilePushDestination(stack, destination)
                if (next.size != stack.size) stack.add(destination)
            },
            modifier = modifier,
            slots = pageSlots,
        )
    }
}

/**
 * Feeder for the shell: `TavroAppShellSlots(profile = profileShellSlot(...))`.
 * Constructing the slots/shell (and any entry install) stays with the
 * caller; this factory binds nothing by itself.
 */
fun profileShellSlot(
    isKids: Boolean,
    onExitProfile: () -> Unit,
    modifier: Modifier = Modifier,
    initialDestination: SettingsDestination? = null,
    headerSlot: (@Composable () -> Unit)? = null,
    footerSlot: (@Composable () -> Unit)? = null,
    pageSlots: SettingsPageSlots = SettingsPageSlots(),
    licencesLabel: String? = null,
    onOpenLicences: (() -> Unit)? = null,
): @Composable () -> Unit = {
    ProfileSlotAssembly(
        isKids = isKids,
        onExitProfile = onExitProfile,
        modifier = modifier,
        initialDestination = initialDestination,
        headerSlot = headerSlot,
        footerSlot = footerSlot,
        pageSlots = pageSlots,
        licencesLabel = licencesLabel,
        onOpenLicences = onOpenLicences,
    )
}
