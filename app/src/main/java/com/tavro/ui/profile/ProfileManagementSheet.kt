package com.tavro.ui.profile

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tavro.R
import com.tavro.data.profile.ProfileManager
import com.tavro.data.profile.ProfileType
import com.tavro.data.profile.UserProfile
import com.tavro.ui.components.tvFocusable
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.pressable
import com.tavro.ui.theme.GoldAccent
import com.tavro.ui.theme.LocalAmoledMode
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.Motion
import com.tavro.ui.theme.rememberWindowDimensions
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Screen 2: "Who's watching?" Profile Screen.
 * - Static subtle indigo radial wash (disabled in AMOLED, zero idle animation loops).
 * - GPU-only phased entrance (`EaseOutQuint`) honoring [LocalReduceMotion] and proper `dp.toPx()` conversion.
 */
@Composable
fun ProfileManagementSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    initialManageMode: Boolean = false,
) {
    val context = LocalContext.current
    val profileManager = remember { ProfileManager.getInstance(context) }
    val profiles by profileManager.profiles.collectAsState()
    val activeProfile by profileManager.activeProfile.collectAsState()

    val isAmoled = LocalAmoledMode.current
    val reduceMotion = LocalReduceMotion.current

    var editingProfile by remember { mutableStateOf<UserProfile?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }
    var pendingUnlockProfile by remember { mutableStateOf<UserProfile?>(null) }
    var pendingEditAfterUnlock by remember { mutableStateOf(false) }
    var managing by remember { mutableStateOf(initialManageMode) }
    var profileToDelete by remember { mutableStateOf<UserProfile?>(null) }

    var enterTriggered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        enterTriggered = true
    }

    val coroutineScope = rememberCoroutineScope()
    var isDismissing by remember { mutableStateOf(false) }

    fun animateDismiss() {
        if (isDismissing) return
        isDismissing = true
        coroutineScope.launch {
            if (!reduceMotion) {
                delay(Motion.DurationExit.toLong())
            }
            onDismiss()
        }
    }

    fun backOrDone() {
        if (managing && !initialManageMode) managing = false
        else animateDismiss()
    }

    fun selectProfile(profile: UserProfile) {
        if (isDismissing) return
        if (profileManager.switchProfile(profile.id)) animateDismiss()
    }

    fun openProfile(profile: UserProfile) {
        if (isDismissing || editingProfile != null || isCreatingNew || pendingUnlockProfile != null) return
        when (profileGridAction(managing, profile.isPinLocked, profileManager.isProfileUnlocked(profile.id))) {
            ProfileGridAction.PIN_FOR_SELECT, ProfileGridAction.PIN_FOR_EDIT -> {
                pendingEditAfterUnlock = managing
                pendingUnlockProfile = profile
            }
            ProfileGridAction.EDIT -> {
                editingProfile = profile
                isCreatingNew = false
            }
            ProfileGridAction.SELECT -> selectProfile(profile)
        }
    }

    BackHandler { backOrDone() }

    val exitAlpha by animateFloatAsState(
        targetValue = if (isDismissing) 0f else 1f,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = Motion.DurationExit, easing = Motion.EaseOutQuint),
        label = "sheetExitAlpha"
    )

    val headlineAlpha by animateFloatAsState(
        targetValue = if (enterTriggered || reduceMotion) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = Motion.DurationEnter, easing = Motion.EaseOutQuint),
        label = "headlineAlpha"
    )

    val backgroundColor = if (isAmoled) ProfileGlassTokens.AmoledBackground else ProfileGlassTokens.BaseDarkBackground
    val sheetHazeState = rememberHazeState()

    Dialog(
        onDismissRequest = ::backOrDone,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        com.tavro.ui.components.RegisterSeparateOverlayWindow()
        Box(
            modifier = modifier
                .fillMaxSize()
                .graphicsLayer { alpha = exitAlpha }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(sheetHazeState)
                    .background(backgroundColor)
                    .then(
                        if (!isAmoled) {
                            Modifier.drawBehind {
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        0.00f to ProfileGlassTokens.HazeIndigoBlob.copy(alpha = 0.14f),
                                        0.35f to ProfileGlassTokens.HazeIndigoBlob.copy(alpha = 0.07f),
                                        0.70f to ProfileGlassTokens.HazeIndigoBlob.copy(alpha = 0.02f),
                                        1.00f to Color.Transparent,
                                        center = Offset(size.width * 0.50f, size.height * 0.40f),
                                        radius = size.width * 0.75f
                                    )
                                )
                            }
                        } else Modifier
                    )
            ) {
                val bgEntitlements = com.tavro.data.gifts.LocalEntitlements.current
                val activeBannerKey = activeProfile.equippedPixelBannerKey()
                val hasUnlockedBanner = !activeBannerKey.isNullOrBlank() &&
                    bgEntitlements.hasCosmetic(com.tavro.core.gifts.CosmeticSlot.PIXEL_BANNER, activeBannerKey)
                if (hasUnlockedBanner) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(230.dp)
                    ) {
                        com.tavro.ui.gifts.PixelArtBannerBackdrop(
                            bannerKey = activeBannerKey,
                            animate = true,
                            topScrimAlpha = 0.44f,
                            bottomScrimAlpha = 0.25f,
                            horizontalLeftScrimAlpha = 0.18f,
                            showBottomAccentHairline = false,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0.0f to Color.Transparent,
                                        0.48f to backgroundColor.copy(alpha = 0.32f),
                                        0.84f to backgroundColor.copy(alpha = 0.90f),
                                        1.0f to backgroundColor
                                    )
                                )
                        )
                    }
                }
            }
            ProfileSelectionGrid(
                profiles = profiles,
                activeProfileId = activeProfile.id,
                managing = managing,
                onProfileClick = ::openProfile,
                onToggleManage = {
                    if (managing) backOrDone() else managing = true
                },
                onBack = ::backOrDone,
                onAddProfile = {
                    editingProfile = null
                    isCreatingNew = true
                },
                modifier = Modifier.graphicsLayer { alpha = headlineAlpha },
            )
        }
    }

    if (isCreatingNew || editingProfile != null) {
        ProfileStudioSheet(
            existingProfile = editingProfile,
            canDelete = editingProfile != null && profiles.size > 1 &&
                editingProfile?.type != ProfileType.ADMIN &&
                editingProfile?.id != "default_user" &&
                editingProfile?.id != "primary_profile",
            onDismiss = {
                editingProfile = null
                isCreatingNew = false
            },
            onSave = { name, avatarId, role, isKids, plainPin, pinHash, pixelBannerKey ->
                val baseCosmetics = editingProfile?.equippedCosmetics?.toMutableMap() ?: mutableMapOf()
                if (pixelBannerKey.isNullOrBlank()) {
                    baseCosmetics.remove("pixel_banner")
                } else {
                    baseCosmetics["pixel_banner"] = pixelBannerKey
                }
                if (editingProfile != null) {
                    val updated = editingProfile!!.copy(
                        name = name,
                        avatarId = avatarId,
                        avatarPresetId = avatarId,
                        type = role,
                        isKids = isKids,
                        pin = plainPin,
                        pinHash = pinHash,
                        isLocked = !pinHash.isNullOrBlank() || !plainPin.isNullOrBlank(),
                        equippedCosmetics = baseCosmetics
                    )
                    profileManager.updateProfile(updated)
                } else {
                    profileManager.addProfile(
                        name = name,
                        avatarPresetId = avatarId,
                        pin = plainPin,
                        pinHash = pinHash,
                        isKids = isKids,
                        type = role,
                        equippedCosmetics = baseCosmetics
                    )
                }
                editingProfile = null
                isCreatingNew = false
            },
            onDelete = {
                editingProfile?.let { prof ->
                    profileManager.deleteProfile(prof.id)
                }
                editingProfile = null
                isCreatingNew = false
            }
        )
    }

    pendingUnlockProfile?.let { targetProfile ->
        PinChallengeDialog(
            profile = targetProfile,
            onDismissRequest = {
                pendingUnlockProfile = null
                pendingEditAfterUnlock = false
            },
            onSuccess = {
                val shouldEdit = pendingEditAfterUnlock
                pendingUnlockProfile = null
                pendingEditAfterUnlock = false
                if (shouldEdit) {
                    // PIN verification grants access to this edit only; it
                    // must not switch or unlock an unrelated profile session.
                    editingProfile = targetProfile
                    isCreatingNew = false
                } else {
                    profileManager.unlockProfile(targetProfile.id)
                    selectProfile(targetProfile)
                }
            }
        )
    }

    profileToDelete?.let { profile ->
        GlassConfirmDialog(
            title = "Delete this profile?",
            message = "Are you sure you want to delete profile \"${profile.name}\"? All history and watchlists associated with this profile will be permanently removed.",
            confirmText = "Delete",
            cancelText = "Keep",
            isDestructive = true,
            onConfirm = {
                profileManager.deleteProfile(profile.id)
                profileToDelete = null
            },
            onDismiss = { profileToDelete = null }
        )
    }
}

internal enum class ProfileGridAction { SELECT, EDIT, PIN_FOR_SELECT, PIN_FOR_EDIT }

internal fun profileGridAction(managing: Boolean, pinLocked: Boolean, sessionUnlocked: Boolean): ProfileGridAction =
    when {
        pinLocked && !sessionUnlocked && managing -> ProfileGridAction.PIN_FOR_EDIT
        pinLocked && !sessionUnlocked -> ProfileGridAction.PIN_FOR_SELECT
        managing -> ProfileGridAction.EDIT
        else -> ProfileGridAction.SELECT
    }

/** Shared touch grid: selection and editing are deliberately separate modes. */
@Composable
internal fun ProfileSelectionGrid(
    profiles: List<UserProfile>,
    activeProfileId: String,
    managing: Boolean,
    onProfileClick: (UserProfile) -> Unit,
    onToggleManage: () -> Unit,
    onBack: () -> Unit,
    onAddProfile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimensions = rememberWindowDimensions()
    val colors = MaterialTheme.colorScheme
    val entitlements = com.tavro.data.gifts.LocalEntitlements.current
    val columns = if (dimensions.isWideViewport) 4 else 2
    Box(
        modifier = modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = if (columns == 2) 540.dp else 920.dp)
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(46.dp).clip(CircleShape)
                        .background(colors.surfaceVariant),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.settings_account_back),
                        tint = colors.onSurface,
                    )
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                modifier = Modifier.fillMaxWidth().weight(1f)
                    .testTag("profile_selection_grid"),
                contentPadding = PaddingValues(top = 16.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(if (dimensions.isCompactHeight) 20.dp else 32.dp),
            ) {
                items(profiles, key = { it.id }) { profile ->
                    val collector = (profile.avatarId.startsWith("gift:") &&
                        entitlements.hasCosmetic(com.tavro.core.gifts.CosmeticSlot.AVATAR_PRESET, profile.avatarId)) ||
                        (profile.equippedPixelBannerKey()?.let { key ->
                            entitlements.hasCosmetic(com.tavro.core.gifts.CosmeticSlot.PIXEL_BANNER, key)
                        } == true)
                    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        val avatarSize = (maxWidth - 22.dp).coerceIn(70.dp, if (dimensions.isCompactHeight) 100.dp else 132.dp)
                        Column(
                            modifier = Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .testTag("profile_grid_" + profile.id)
                                .semantics { selected = !managing && profile.id == activeProfileId }
                                .pressable(role = Role.Button, onClick = { onProfileClick(profile) })
                                .tvFocusable(shape = RoundedCornerShape(18.dp))
                                .padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(contentAlignment = Alignment.BottomEnd) {
                                AvatarWithThinRing(
                                    avatarId = profile.avatarId,
                                    avatarSize = avatarSize,
                                    ringGap = 3.dp,
                                    ringBorderWidth = 3.dp,
                                    ringColor = if (collector) GoldAccent.copy(alpha = 0.70f)
                                        else profile.getAvatarColor().copy(alpha = 0.68f),
                                )
                                if (managing || profile.isPinLocked) {
                                    Box(
                                        modifier = Modifier.align(Alignment.BottomEnd)
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(if (managing) colors.primary else colors.surfaceVariant)
                                            .border(2.dp, colors.background, CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = if (managing) Icons.Outlined.Edit else Icons.Outlined.Lock,
                                            contentDescription = if (managing) stringResource(R.string.profile_grid_edit)
                                                else stringResource(R.string.post_auth_profile_locked),
                                            tint = if (managing) colors.onPrimary else colors.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Text(
                                profile.name,
                                color = colors.onBackground,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 17.sp,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (managing && profiles.size < 5) {
                    item(key = "add_profile") {
                        Column(
                            modifier = Modifier.fillMaxWidth()
                                .testTag("profile_grid_add")
                                .pressable(role = Role.Button, onClick = onAddProfile)
                                .padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            DashedCircleButton(
                                size = if (dimensions.isCompactHeight) 88.dp else 120.dp,
                                iconSize = 28.dp,
                                contentDescription = stringResource(R.string.profile_grid_add),
                                onClick = onAddProfile,
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(stringResource(R.string.profile_grid_add), color = colors.onBackground,
                                fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                        }
                    }
                }
            }

            ProfileGlassPill(
                text = stringResource(if (managing) R.string.action_done else R.string.profile_grid_manage),
                onClick = onToggleManage,
                visualHeight = 42.dp,
                horizontalPadding = 28.dp,
                fontSize = 16,
                // Manage/Done only toggles local mode; it must respond to immediate taps.
                debounceIntervalMs = 0L,
                modifier = Modifier.padding(vertical = 14.dp)
                    .testTag("profile_grid_manage_toggle"),
            )
        }
    }
}
