// Expert FS round43 discover key-setup sheet lane (sascio,
// 2026-12-31). Head 7659577 (PR #40 kmp/shared-integration, draft;
// ~98% MVP, discover FE/FH/FL/FO landed, FP atlas disjoint) per
// task; expert-fe-visual/REPORT.md + expert-fo-seed/REPORT.md +
// shipped GeminiKeySetupSheet plain-read, local tree (~d390a7a)
// plain-read only (no fetch/checkout/build; destination absent
// there). Compile UNVERIFIED. UNWIRED: no caller, screen,
// ViewModel, repository, DI (S6a held) or entry install (held)
// binds this yet; GiftModels/StreamModels/draft_* untouched.
//
// Safest boolean-only visual assembly for the FE keySetup slot
// (FO next-slice): shipped sheet chrome (header, banners, manage
// row, 3-step entry guide, connect button, privacy row) binding
// exactly into FE DiscoverVisualSlots.keySetup via
// [discoverKeySetupVisualSlots], preserving every other slot in
// [base] (FP background included, untouched). Deliberately NOT
// ported (caller seams / secret held): the entry text field with
// visibility toggle + clipboard paste ([entryField] slot; the
// caller owns the typed value end to end), verify-and-save /
// clear execution (no-argument request callbacks; the caller
// reads its own entry and owns storage), the verified-models
// picker ([modelsSection] slot; model ids never cross), opening
// the Google AI Studio key page (caller callback), haze/liquid
// platform glass + Dialog host (in-hierarchy overlay, FO parity).
// Sheet copy the shipped app hardcodes (no landed string) is
// caller-resolved via [DiscoverKeySetupLabels] with the shipped
// English as defaults -- except the saved subtitle, where the
// shipped masked form is dropped for a boolean-only line; the
// close label is the landed Res string verified in shared
// strings.xml.
//
// SECRET BOUNDARY: presence crosses ONLY as the EP
// [RecommenderKeyPresence] boolean (hasGeminiKey), plus caller
// booleans (entryReady, isVerifying). No key value, masked form,
// vault snapshot, model id, catalog, client or repository is
// bound, referenced or accepted as a parameter, and no callback
// carries a value: save/clear are caller-side requests. Banner
// text is caller-resolved; the caller must not embed key or
// masked material in it.
package com.tavro.ui.recommender

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.stringResource
import tavro.generated.resources.Res
import tavro.generated.resources.recommender_close

// ---- Pure shipped derivations (unit-tested, no Compose) ----

/** Header subtitle branch: shipped saved line vs free-key line. */
enum class DiscoverKeySetupSubtitleKind { SAVED, FREE }

fun discoverKeySetupSubtitleKind(
    presence: RecommenderKeyPresence,
): DiscoverKeySetupSubtitleKind =
    if (presence.hasGeminiKey) {
        DiscoverKeySetupSubtitleKind.SAVED
    } else {
        DiscoverKeySetupSubtitleKind.FREE
    }

/** Shipped initial form state: open only when no key is saved. */
fun discoverKeySetupInitialFormVisible(hasKey: Boolean): Boolean = !hasKey

/** Shipped form visibility: always without a key, else toggled. */
fun discoverKeySetupFormVisible(
    hasKey: Boolean,
    showKeyForm: Boolean,
): Boolean = !hasKey || showKeyForm

/**
 * Shipped connect gate, boolean-only: the caller derives
 * [entryReady] from its own entry (shipped: trimmed length >= 16)
 * so the value itself never crosses; verifying blocks re-submit.
 */
fun discoverKeySetupCanConnect(
    entryReady: Boolean,
    isVerifying: Boolean,
): Boolean = entryReady && !isVerifying

/** Connect button branch: shipped label vs verifying spinner row. */
enum class DiscoverKeySetupConnectKind { CONNECT, VERIFYING }

fun discoverKeySetupConnectKind(
    isVerifying: Boolean,
): DiscoverKeySetupConnectKind =
    if (isVerifying) {
        DiscoverKeySetupConnectKind.VERIFYING
    } else {
        DiscoverKeySetupConnectKind.CONNECT
    }

/** Shipped banner gate: blank caller text renders nothing. */
fun discoverKeySetupBannerVisible(text: String?): Boolean =
    !text.isNullOrBlank()

/** Manage-row change toggle branch (shipped Change/Hide label). */
enum class DiscoverKeySetupChangeKind { CHANGE, HIDE_FORM }

fun discoverKeySetupChangeKind(
    showKeyForm: Boolean,
): DiscoverKeySetupChangeKind =
    if (showKeyForm) {
        DiscoverKeySetupChangeKind.HIDE_FORM
    } else {
        DiscoverKeySetupChangeKind.CHANGE
    }

/** Remove button branch: shipped two-step Remove -> Confirm. */
enum class DiscoverKeySetupRemoveKind { REMOVE, CONFIRM }

fun discoverKeySetupRemoveKind(
    confirmRemove: Boolean,
): DiscoverKeySetupRemoveKind =
    if (confirmRemove) {
        DiscoverKeySetupRemoveKind.CONFIRM
    } else {
        DiscoverKeySetupRemoveKind.REMOVE
    }

/**
 * What a remove tap does: first tap arms the confirm state,
 * second tap asks the caller to clear (execution caller-side;
 * shipped then resets confirm and reopens the entry form).
 */
enum class DiscoverKeySetupRemoveAction { ARM_CONFIRM, REQUEST_CLEAR }

fun discoverKeySetupRemoveAction(
    confirmRemove: Boolean,
): DiscoverKeySetupRemoveAction =
    if (confirmRemove) {
        DiscoverKeySetupRemoveAction.REQUEST_CLEAR
    } else {
        DiscoverKeySetupRemoveAction.ARM_CONFIRM
    }

/** Sheet sections in shipped render order. */
enum class DiscoverKeySetupSection {
    HEADER,
    STATUS_BANNER,
    ERROR_BANNER,
    MODELS,
    MANAGE_ROW,
    ENTRY_FORM,
    PRIVACY,
}

/**
 * Visible sections: banners blank-gated (both may stack, shipped
 * order status then error), models + manage row only with a key
 * present (models also needs the caller slot bound), entry form
 * per [discoverKeySetupFormVisible], header + privacy always.
 */
fun discoverKeySetupSections(
    state: DiscoverKeySetupState,
    showKeyForm: Boolean,
    hasModelsSection: Boolean,
): List<DiscoverKeySetupSection> = buildList {
    add(DiscoverKeySetupSection.HEADER)
    if (discoverKeySetupBannerVisible(state.statusBanner)) {
        add(DiscoverKeySetupSection.STATUS_BANNER)
    }
    if (discoverKeySetupBannerVisible(state.errorMessage)) {
        add(DiscoverKeySetupSection.ERROR_BANNER)
    }
    if (state.keyPresence.hasGeminiKey && hasModelsSection) {
        add(DiscoverKeySetupSection.MODELS)
    }
    if (state.keyPresence.hasGeminiKey) {
        add(DiscoverKeySetupSection.MANAGE_ROW)
    }
    if (discoverKeySetupFormVisible(
            state.keyPresence.hasGeminiKey,
            showKeyForm,
        )
    ) {
        add(DiscoverKeySetupSection.ENTRY_FORM)
    }
    add(DiscoverKeySetupSection.PRIVACY)
}

// ---- Caller seams ----

/**
 * Boolean-only sheet state. [entryReady] is the caller's gate
 * over its own entry field; [statusBanner]/[errorMessage] are
 * caller-resolved display text (never key/masked material).
 */
data class DiscoverKeySetupState(
    val keyPresence: RecommenderKeyPresence = RecommenderKeyPresence(),
    val isVerifying: Boolean = false,
    val entryReady: Boolean = false,
    val statusBanner: String? = null,
    val errorMessage: String? = null,
)

/**
 * Shipped hardcoded sheet copy (no landed string), caller-
 * resolvable. [savedSubtitle] drops the shipped masked form:
 * presence only. [entryPlaceholder] is the shipped field hint,
 * shown only in the unbound-slot placeholder box.
 */
data class DiscoverKeySetupLabels(
    val title: String = "Google AI Studio Key",
    val savedSubtitle: String = "Key saved on this phone",
    val freeSubtitle: String =
        "Free with any Google account · No card needed",
    val changeKey: String = "Change key",
    val hideKeyForm: String = "Hide key form",
    val remove: String = "Remove",
    val confirmRemove: String = "Confirm",
    val removeDesc: String = "Remove saved key",
    val step1Title: String = "Open Google AI Studio",
    val step1Subtitle: String = "Sign in with Google to get a free key.",
    val step1Action: String = "Open",
    val step1ActionDesc: String = "Open Google AI Studio",
    val step2Title: String = "Tap \"Create API key\" and copy it",
    val step2Subtitle: String = "Starts with AIza…",
    val step3Title: String = "Paste your key",
    val step3Subtitle: String =
        "Automatically tests every live Gemini model available on your key.",
    val entryPlaceholder: String = "AIzaSy…",
    val connect: String = "Connect",
    val connectDesc: String = "Connect key",
    val verifying: String = "Testing live models on your key…",
    val privacy: String =
        "Encrypted on this phone only. Never synced or sent to Tavro.",
)

/**
 * Caller request callbacks; all no-op defaults, none carries a
 * value. [onConnectRequest]: caller verify-and-saves its own
 * entry. [onClearRequest]: caller clears its saved key (after
 * the shipped two-step confirm here). [onOpenKeyPageRequest]:
 * caller opens the Google AI Studio key page.
 */
data class DiscoverKeySetupCallbacks(
    val onOpenKeyPageRequest: () -> Unit = {},
    val onConnectRequest: () -> Unit = {},
    val onClearRequest: () -> Unit = {},
    val onDismiss: () -> Unit = {},
)

/**
 * Bind the sheet into the FE keySetup slot, preserving every
 * other slot from [base] (pass the FP/FO composition result to
 * keep background/glass/seed/filters). FE modal slots take no
 * argument, so caller state is captured here: presence boolean
 * and caller booleans only. [entryField] is the caller's own
 * entry surface (value, visibility toggle, paste stay caller-
 * side); [modelsSection] is the caller's model picker.
 */
fun discoverKeySetupVisualSlots(
    state: DiscoverKeySetupState = DiscoverKeySetupState(),
    season: RecommenderSeason = RecommenderSeason.SAKURA,
    reduceMotion: Boolean = false,
    labels: DiscoverKeySetupLabels = DiscoverKeySetupLabels(),
    callbacks: DiscoverKeySetupCallbacks = DiscoverKeySetupCallbacks(),
    entryField: (@Composable () -> Unit)? = null,
    modelsSection: (@Composable () -> Unit)? = null,
    base: DiscoverVisualSlots = DiscoverVisualSlots(),
): DiscoverVisualSlots = base.copy(
    keySetup = {
        DiscoverKeySetupSheetAssembly(
            state = state,
            season = season,
            reduceMotion = reduceMotion,
            labels = labels,
            callbacks = callbacks,
            entryField = entryField,
            modelsSection = modelsSection,
        )
    },
)

// ---- Sheet chrome (FO overlay parity, key-setup-local) ----

private fun keySetupSeasonAccent(season: RecommenderSeason): Color =
    if (season == RecommenderSeason.WINTER) Color(0xFF9AC8EB)
    else Color(0xFFE8A4BC)

/**
 * Shipped inline glass overlay, commonMain-safe: dim scrim tap
 * dismisses, centred sheet (max 560dp) scales 0.955 -> 1 and
 * fades in over 200ms (snap under reduce-motion), season-accent
 * glass border, scrollable (models + form stack tall). Dialog
 * host/window blur/haze stay caller seams.
 */
@Composable
private fun DiscoverKeySetupSheetOverlay(
    onDismiss: () -> Unit,
    season: RecommenderSeason,
    reduceMotion: Boolean,
    content: @Composable () -> Unit,
) {
    val anim = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (reduceMotion) anim.snapTo(1f)
        else anim.animateTo(1f, tween(durationMillis = 200))
    }
    val progress = anim.value.coerceIn(0f, 1f)
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f * progress))
            .clickable(role = Role.Button, onClick = onDismiss)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    val s = if (reduceMotion) 1f
                    else 0.955f + 0.045f * progress
                    scaleX = s
                    scaleY = s
                    alpha = progress
                }
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF1A1C22).copy(alpha = 0.96f),
                            Color(0xFF101116).copy(alpha = 0.96f),
                        ),
                    ),
                )
                .border(
                    0.5.dp,
                    keySetupSeasonAccent(season).copy(alpha = 0.35f),
                    shape,
                )
                .clickable(role = Role.Button, onClick = {})
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        ) { content() }
    }
}

@Composable
private fun DiscoverKeySetupGlassButton(
    onClick: () -> Unit,
    label: String,
    heightDp: Int,
    cornerDp: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    prominent: Boolean = false,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(cornerDp.dp)
    Box(
        modifier = modifier
            .height(heightDp.dp)
            .clip(shape)
            .background(
                if (prominent) Color.White.copy(alpha = 0.92f)
                else Color.White.copy(alpha = 0.08f),
            )
            .border(
                0.5.dp,
                Color.White.copy(alpha = if (prominent) 0.30f else 0.14f),
                shape,
            )
            .clickable(
                role = Role.Button,
                onClickLabel = label,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun DiscoverKeySetupStepRow(
    number: String,
    title: String,
    subtitle: String,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val stepShape = RoundedCornerShape(8.dp)
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(stepShape)
                .background(Color.White.copy(alpha = 0.08f))
                .border(0.5.dp, Color.White.copy(alpha = 0.14f), stepShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = number,
                color = Color.White.copy(alpha = 0.88f),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White.copy(alpha = 0.96f),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = subtitle,
                color = Color.White.copy(alpha = 0.54f),
                fontSize = 12.sp,
            )
        }
        trailing?.invoke()
    }
}

// ---- Key-setup sheet ----

/**
 * Shipped GeminiKeySetupSheet chrome, boolean-only: header with
 * presence subtitle, status/error banners, caller models slot +
 * change/remove manage row when a key is present, animated
 * 3-step entry form (caller [entryField] slot, connect request
 * gated on caller booleans), privacy row. The typed value,
 * masked form and model ids never enter this composable.
 */
@Composable
fun DiscoverKeySetupSheetAssembly(
    state: DiscoverKeySetupState,
    modifier: Modifier = Modifier,
    season: RecommenderSeason = RecommenderSeason.SAKURA,
    reduceMotion: Boolean = false,
    labels: DiscoverKeySetupLabels = DiscoverKeySetupLabels(),
    callbacks: DiscoverKeySetupCallbacks = DiscoverKeySetupCallbacks(),
    entryField: (@Composable () -> Unit)? = null,
    modelsSection: (@Composable () -> Unit)? = null,
) {
    val hasKey = state.keyPresence.hasGeminiKey
    // Shipped local state: form open initially only without a key;
    // remove needs a second confirming tap.
    var showKeyForm by remember {
        mutableStateOf(discoverKeySetupInitialFormVisible(hasKey))
    }
    var confirmRemove by remember { mutableStateOf(false) }
    val sections = discoverKeySetupSections(
        state = state,
        showKeyForm = showKeyForm,
        hasModelsSection = modelsSection != null,
    )

    Box(modifier) {
        DiscoverKeySetupSheetOverlay(
            onDismiss = callbacks.onDismiss,
            season = season,
            reduceMotion = reduceMotion,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                sections.forEach { section ->
                    when (section) {
                        DiscoverKeySetupSection.HEADER -> Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = labels.title,
                                    color = Color.White.copy(alpha = 0.96f),
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = when (
                                        discoverKeySetupSubtitleKind(
                                            state.keyPresence,
                                        )
                                    ) {
                                        DiscoverKeySetupSubtitleKind.SAVED ->
                                            labels.savedSubtitle
                                        DiscoverKeySetupSubtitleKind.FREE ->
                                            labels.freeSubtitle
                                    },
                                    color = Color.White.copy(alpha = 0.54f),
                                    fontSize = 13.sp,
                                )
                            }
                            val closeLabel =
                                stringResource(Res.string.recommender_close)
                            val tileShape = RoundedCornerShape(11.dp)
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(tileShape)
                                    .background(
                                        Color.White.copy(alpha = 0.08f),
                                    )
                                    .border(
                                        0.5.dp,
                                        Color.White.copy(alpha = 0.14f),
                                        tileShape,
                                    )
                                    .clickable(
                                        role = Role.Button,
                                        onClickLabel = closeLabel,
                                        onClick = callbacks.onDismiss,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = closeLabel,
                                    tint = Color.White.copy(alpha = 0.88f),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        DiscoverKeySetupSection.STATUS_BANNER -> {
                            val shape = RoundedCornerShape(14.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(shape)
                                    .background(
                                        Color(0xFF172C20)
                                            .copy(alpha = 0.82f),
                                    )
                                    .border(
                                        0.5.dp,
                                        Color(0xFF47A670)
                                            .copy(alpha = 0.45f),
                                        shape,
                                    )
                                    .padding(
                                        horizontal = 14.dp,
                                        vertical = 11.dp,
                                    ),
                                verticalAlignment =
                                    Alignment.CenterVertically,
                                horizontalArrangement =
                                    Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = null,
                                    tint = Color(0xFF83DDA7),
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = state.statusBanner.orEmpty(),
                                    color = Color(0xFFD9F5E4),
                                    fontSize = 13.sp,
                                )
                            }
                        }

                        DiscoverKeySetupSection.ERROR_BANNER -> {
                            val shape = RoundedCornerShape(14.dp)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(shape)
                                    .background(
                                        Color(0xFF2E1618)
                                            .copy(alpha = 0.84f),
                                    )
                                    .border(
                                        0.5.dp,
                                        Color(0xFFFF6B6B)
                                            .copy(alpha = 0.45f),
                                        shape,
                                    )
                                    .padding(
                                        horizontal = 14.dp,
                                        vertical = 11.dp,
                                    ),
                            ) {
                                Text(
                                    text = state.errorMessage.orEmpty(),
                                    color = Color(0xFFFFCACA),
                                    fontSize = 13.sp,
                                )
                            }
                        }

                        DiscoverKeySetupSection.MODELS ->
                            modelsSection?.invoke()

                        DiscoverKeySetupSection.MANAGE_ROW -> Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement =
                                Arrangement.spacedBy(10.dp),
                        ) {
                            DiscoverKeySetupGlassButton(
                                onClick = {
                                    // Shipped: toggling the form
                                    // disarms remove-confirm.
                                    showKeyForm = !showKeyForm
                                    confirmRemove = false
                                },
                                label = labels.changeKey,
                                heightDp = 44,
                                cornerDp = 13,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = when (
                                        discoverKeySetupChangeKind(
                                            showKeyForm,
                                        )
                                    ) {
                                        DiscoverKeySetupChangeKind.CHANGE ->
                                            labels.changeKey
                                        DiscoverKeySetupChangeKind
                                            .HIDE_FORM ->
                                            labels.hideKeyForm
                                    },
                                    color = Color.White.copy(alpha = 0.88f),
                                    fontSize = 14.sp,
                                )
                            }
                            DiscoverKeySetupGlassButton(
                                onClick = {
                                    when (
                                        discoverKeySetupRemoveAction(
                                            confirmRemove,
                                        )
                                    ) {
                                        DiscoverKeySetupRemoveAction
                                            .ARM_CONFIRM ->
                                            confirmRemove = true
                                        DiscoverKeySetupRemoveAction
                                            .REQUEST_CLEAR -> {
                                            // Caller clears; shipped
                                            // then resets + reopens.
                                            callbacks.onClearRequest()
                                            confirmRemove = false
                                            showKeyForm = true
                                        }
                                    }
                                },
                                label = labels.removeDesc,
                                heightDp = 44,
                                cornerDp = 13,
                            ) {
                                Row(
                                    verticalAlignment =
                                        Alignment.CenterVertically,
                                    horizontalArrangement =
                                        Arrangement.spacedBy(6.dp),
                                ) {
                                    val confirming =
                                        discoverKeySetupRemoveKind(
                                            confirmRemove,
                                        ) ==
                                            DiscoverKeySetupRemoveKind
                                                .CONFIRM
                                    Icon(
                                        imageVector =
                                            Icons.Outlined.DeleteOutline,
                                        contentDescription = null,
                                        tint = if (confirming) {
                                            Color(0xFFFFA5A5)
                                        } else {
                                            Color.White.copy(alpha = 0.54f)
                                        },
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = if (confirming) {
                                            labels.confirmRemove
                                        } else {
                                            labels.remove
                                        },
                                        color = if (confirming) {
                                            Color(0xFFFFB8B8)
                                        } else {
                                            Color.White.copy(alpha = 0.72f)
                                        },
                                        fontSize = 14.sp,
                                    )
                                }
                            }
                        }

                        DiscoverKeySetupSection.ENTRY_FORM ->
                            AnimatedVisibility(
                                visible = true,
                                enter = if (reduceMotion) {
                                    fadeIn(snap())
                                } else {
                                    expandVertically(tween(220)) + fadeIn()
                                },
                                exit = if (reduceMotion) {
                                    fadeOut(snap())
                                } else {
                                    shrinkVertically(tween(150)) +
                                        fadeOut()
                                },
                            ) {
                                Column(
                                    verticalArrangement =
                                        Arrangement.spacedBy(16.dp),
                                ) {
                                    DiscoverKeySetupStepRow(
                                        number = "1",
                                        title = labels.step1Title,
                                        subtitle = labels.step1Subtitle,
                                    ) {
                                        DiscoverKeySetupGlassButton(
                                            onClick =
                                                callbacks
                                                    .onOpenKeyPageRequest,
                                            label = labels.step1ActionDesc,
                                            heightDp = 36,
                                            cornerDp = 10,
                                        ) {
                                            Row(
                                                verticalAlignment =
                                                    Alignment
                                                        .CenterVertically,
                                                horizontalArrangement =
                                                    Arrangement
                                                        .spacedBy(6.dp),
                                            ) {
                                                Text(
                                                    text =
                                                        labels.step1Action,
                                                    color = Color.White
                                                        .copy(alpha = 0.96f),
                                                    fontSize = 14.sp,
                                                )
                                                Icon(
                                                    imageVector = Icons
                                                        .AutoMirrored
                                                        .Outlined.OpenInNew,
                                                    contentDescription = null,
                                                    tint = Color.White
                                                        .copy(alpha = 0.82f),
                                                    modifier =
                                                        Modifier.size(13.dp),
                                                )
                                            }
                                        }
                                    }
                                    DiscoverKeySetupStepRow(
                                        number = "2",
                                        title = labels.step2Title,
                                        subtitle = labels.step2Subtitle,
                                    )
                                    Column(
                                        verticalArrangement =
                                            Arrangement.spacedBy(12.dp),
                                    ) {
                                        DiscoverKeySetupStepRow(
                                            number = "3",
                                            title = labels.step3Title,
                                            subtitle = labels.step3Subtitle,
                                        )
                                        if (entryField != null) {
                                            entryField.invoke()
                                        } else {
                                            // Honest placeholder: the
                                            // real field (value,
                                            // visibility, paste) is
                                            // the caller's slot.
                                            val shape =
                                                RoundedCornerShape(14.dp)
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(50.dp)
                                                    .clip(shape)
                                                    .background(
                                                        Color.White.copy(
                                                            alpha = 0.06f,
                                                        ),
                                                    )
                                                    .border(
                                                        0.5.dp,
                                                        Color.White.copy(
                                                            alpha = 0.14f,
                                                        ),
                                                        shape,
                                                    )
                                                    .padding(
                                                        horizontal = 14.dp,
                                                    ),
                                                contentAlignment =
                                                    Alignment.CenterStart,
                                            ) {
                                                Text(
                                                    text = labels
                                                        .entryPlaceholder,
                                                    color = Color.White
                                                        .copy(alpha = 0.38f),
                                                    fontSize = 15.sp,
                                                )
                                            }
                                        }
                                        val canConnect =
                                            discoverKeySetupCanConnect(
                                                entryReady =
                                                    state.entryReady,
                                                isVerifying =
                                                    state.isVerifying,
                                            )
                                        DiscoverKeySetupGlassButton(
                                            onClick = {
                                                if (canConnect) {
                                                    callbacks
                                                        .onConnectRequest()
                                                }
                                            },
                                            label = labels.connectDesc,
                                            heightDp = 50,
                                            cornerDp = 15,
                                            modifier = Modifier.fillMaxWidth(),
                                            enabled = canConnect,
                                            prominent = canConnect,
                                        ) {
                                            when (
                                                discoverKeySetupConnectKind(
                                                    state.isVerifying,
                                                )
                                            ) {
                                                DiscoverKeySetupConnectKind
                                                    .VERIFYING -> Row(
                                                    verticalAlignment =
                                                        Alignment
                                                            .CenterVertically,
                                                    horizontalArrangement =
                                                        Arrangement
                                                            .spacedBy(10.dp),
                                                ) {
                                                    CircularProgressIndicator(
                                                        modifier =
                                                            Modifier
                                                                .size(17.dp),
                                                        strokeWidth = 2.dp,
                                                        color = Color.White
                                                            .copy(
                                                                alpha = 0.96f,
                                                            ),
                                                    )
                                                    Text(
                                                        text =
                                                            labels.verifying,
                                                        color = Color.White
                                                            .copy(
                                                                alpha = 0.96f,
                                                            ),
                                                        fontSize = 15.sp,
                                                    )
                                                }
                                                DiscoverKeySetupConnectKind
                                                    .CONNECT -> Text(
                                                    text = labels.connect,
                                                    color = if (canConnect) {
                                                        Color(0xFF0A0B0E)
                                                    } else {
                                                        Color.White.copy(
                                                            alpha = 0.45f,
                                                        )
                                                    },
                                                    fontSize = 15.sp,
                                                    fontWeight =
                                                        FontWeight.SemiBold,
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                        DiscoverKeySetupSection.PRIVACY -> Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement =
                                Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.45f),
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = labels.privacy,
                                color = Color.White.copy(alpha = 0.45f),
                                fontSize = 11.5.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}
