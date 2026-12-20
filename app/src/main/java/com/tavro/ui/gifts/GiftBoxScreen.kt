package com.tavro.ui.gifts

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tavro.R
import com.tavro.core.BuildConfig as CoreBuildConfig
import com.tavro.core.gifts.CosmeticSanitizer
import com.tavro.core.gifts.CosmeticSlot
import com.tavro.core.gifts.EntitlementSnapshot
import com.tavro.core.gifts.GiftApiException
import com.tavro.core.gifts.GiftEntitlement
import com.tavro.core.gifts.GiftGrantRecord
import com.tavro.core.gifts.GiftStatus
import com.tavro.core.gifts.UnlockedCosmeticItem
import com.tavro.data.gifts.GiftManager
import com.tavro.data.gifts.GiftRedeemOutcome
import com.tavro.data.gifts.LocalEntitlements
import com.tavro.data.gifts.PixelArtCatalog
import com.tavro.data.preferences.GlassStyle
import com.tavro.data.profile.ProfileManager
import com.tavro.data.profile.ProfileRepository
import com.tavro.data.sync.supabase.SupabaseSyncManager
import com.tavro.ui.components.TavroGlassDialog
import com.tavro.ui.components.IsolateSeparateWindowOverlayLocals
import com.tavro.ui.profile.AvatarWithThinRing
import com.tavro.ui.profile.GiftedAvatarThumbnail
import com.tavro.ui.profile.HairlineDivider
import com.tavro.ui.settings.components.OpenSettingsSectionHeader
import com.tavro.ui.settings.components.SettingsScaffold
import com.tavro.ui.settings.components.SettingsTokens
import com.tavro.ui.settings.components.settingsGlass
import com.tavro.ui.theme.AppFontFamily
import com.tavro.ui.theme.AppGlassTypography
import com.tavro.ui.theme.ApplyWindowBlurEffect
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroGlassTokens
import com.tavro.ui.theme.TavroLiquidGlassTokens
import com.tavro.ui.theme.TavroMotionTokens
import com.tavro.ui.theme.GoldAccent
import com.tavro.ui.theme.LocalAmoledMode
import com.tavro.ui.theme.LocalGlassStyle
import com.tavro.ui.theme.ShapeCard
import com.tavro.ui.theme.ShapeDialog
import com.tavro.ui.theme.ShapeFull
import com.tavro.ui.theme.ShapeL
import com.tavro.ui.theme.ShapeM
import com.tavro.ui.theme.adaptiveGlassPressable
import com.tavro.ui.theme.tavroGlassCard
import com.tavro.ui.theme.glassElevationShadow
import com.tavro.ui.theme.pressable
import com.tavro.ui.theme.tabularNumbers
import com.tavro.ui.util.findActivity
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GiftBoxScreen(
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit = {},
    onOpenSupportersWall: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val coroutineScope = rememberCoroutineScope()
    val syncManager = remember(context) { SupabaseSyncManager.getInstance(context) }
    val giftManager = remember(context) { GiftManager.getInstance(context) }
    val profileManager = remember(context) { ProfileManager.getInstance(context) }

    val session by syncManager.sessionFlow.collectAsState()
    val entitlements = LocalEntitlements.current
    val grants by giftManager.grants.collectAsState()
    val pendingCode by giftManager.pendingGiftCode.collectAsState()
    val isSyncing by giftManager.isSyncing.collectAsState()
    val clockTampered by giftManager.clockTamperDetected.collectAsState()
    val supportersWall by giftManager.supportersWall.collectAsState()
    val activeProfile by profileManager.activeProfile.collectAsState()
    val profiles by ProfileRepository.profiles.collectAsState()

    var codeInput by remember { mutableStateOf("") }
    var codeStatusMessage by remember { mutableStateOf<String?>(null) }
    var codeIsError by remember { mutableStateOf(false) }
    var isRedeeming by remember { mutableStateOf(false) }
    var redeemCodeExpanded by remember { mutableStateOf(false) }
    var hadPendingCode by remember { mutableStateOf(!pendingCode.isNullOrBlank()) }

    var equipDialogGrant by remember { mutableStateOf<GiftGrantRecord?>(null) }
    var choicePickerGrant by remember { mutableStateOf<GiftGrantRecord?>(null) }
    var quickEquipCosmetic by remember { mutableStateOf<UnlockedCosmeticItem?>(null) }
    var unwrappingGrantId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (CoreBuildConfig.IS_SIDELOAD_BUILD && supportersWall == null) {
            giftManager.refreshSupportersWall(syncManager.giftClient)
        }
    }

    LaunchedEffect(pendingCode) {
        val saved = pendingCode
        if (!saved.isNullOrBlank()) {
            hadPendingCode = true
            if (codeInput.isBlank()) {
                codeInput = saved
            }
            redeemCodeExpanded = true
        } else if (hadPendingCode) {
            hadPendingCode = false
            codeInput = ""
        }
    }

    LaunchedEffect(session?.userId) {
        val uid = session?.userId
        if (!uid.isNullOrBlank()) {
            giftManager.syncWithServer(syncManager.giftClient, uid, forceRefresh = false)
        }
    }

    fun startGoogleSignIn() {
        val hostActivity = activity
        if (hostActivity != null) {
            coroutineScope.launch {
                val signRes = syncManager.signInWithGoogle(hostActivity)
                if (signRes.isFailure) {
                    onShowMessage(signRes.exceptionOrNull()?.message ?: "Google sign-in failed")
                }
            }
        } else {
            onShowMessage("Sign in from Settings -> Google Account")
        }
    }

    fun refreshGifts() {
        val uid = session?.userId ?: return
        coroutineScope.launch {
            val res = giftManager.syncWithServer(syncManager.giftClient, uid, forceRefresh = true)
            res.exceptionOrNull()?.let { err ->
                val code = (err as? GiftApiException)?.code ?: ""
                onShowMessage(GiftManager.humanizeGiftError(code, err.message))
            }
        }
    }

    fun submitCodeRedemption() {
        if (codeInput.isBlank() || isRedeeming) return
        val normalized = CosmeticSanitizer.normalizeGiftCode(codeInput)
        isRedeeming = true
        coroutineScope.launch {
            val outcome = giftManager.redeemCodeOrStash(
                giftClient = if (session != null) syncManager.giftClient else null,
                rawCode = normalized,
                currentUserId = session?.userId,
                offerGlobalEquipPrompt = false,
            )
            isRedeeming = false
            when (outcome) {
                is GiftRedeemOutcome.Redeemed -> {
                    codeInput = ""
                    codeIsError = false
                    codeStatusMessage = "Unlocked ${outcome.grant.title}!"
                    if (outcome.grant.hasPendingChoices) {
                        choicePickerGrant = outcome.grant
                    } else if (outcome.grant.hasEquippableCosmetics()) {
                        equipDialogGrant = outcome.grant
                    }
                }
                is GiftRedeemOutcome.StashedPendingSignIn -> {
                    codeIsError = false
                    codeStatusMessage = "Saved code ${outcome.normalizedCode}. Sign in with Google to claim it."
                }
                is GiftRedeemOutcome.Failed -> {
                    codeIsError = true
                    codeStatusMessage = outcome.message
                }
            }
        }
    }

    val unopenedGrants = remember(grants) {
        grants.filter { it.statusEnum == GiftStatus.UNOPENED }
    }
    val nowMs = remember(grants, entitlements) {
        maxOf(System.currentTimeMillis(), entitlements.verifiedAtMs)
    }
    val activeGrants = remember(grants, nowMs) {
        grants.filter { it.isCurrentlyEffective(nowMs) }
    }
    val pastGrants = remember(grants, nowMs) {
        grants.filter { it.statusEnum == GiftStatus.REVOKED || (it.statusEnum == GiftStatus.ACTIVE && !it.isCurrentlyEffective(nowMs)) }
    }

    val unlockedBanners = remember(entitlements) {
        entitlements.unlockedPixelBanners().distinctBy {
            CosmeticSanitizer.sanitizeCosmeticKey(it.key) ?: it.key.trim().lowercase()
        }
    }
    val unlockedAvatars = remember(entitlements) {
        entitlements.unlockedAvatars().distinctBy {
            CosmeticSanitizer.sanitizeCosmeticKey(it.key) ?: it.key.trim().lowercase()
        }
    }
    val isSupporterOrCollector = entitlements.hasAnyCosmetics || activeGrants.isNotEmpty()

    val currentSession = session

    // ── Live Preview selection (browse state; profile-equipped first, persisted fallback) ──
    val sceneKeys = remember(unlockedBanners) { unlockedBanners.map { it.key } }
    val persistedPreviewScene by giftManager.previewSceneKey.collectAsState()
    val persistedPreviewAvatar by giftManager.previewAvatarKey.collectAsState()
    var previewSceneKey by remember { mutableStateOf<String?>(null) }
    var previewAvatarKey by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(activeProfile.id) {
        val equippedScene = activeProfile.equippedPixelBannerKey()?.takeIf { sceneKeys.contains(it) }
        previewSceneKey = equippedScene
            ?: giftManager.previewSceneKey.value?.takeIf { sceneKeys.contains(it) }
            ?: sceneKeys.firstOrNull()
        val equippedAvatar = (activeProfile.avatarId.takeIf { id -> unlockedAvatars.any { it.key == id } })
            ?: (activeProfile.avatarPresetId.takeIf { id -> unlockedAvatars.any { it.key == id } })
        previewAvatarKey = equippedAvatar
            ?: giftManager.previewAvatarKey.value?.takeIf { id -> unlockedAvatars.any { it.key == id } }
            ?: unlockedAvatars.firstOrNull()?.key
    }
    LaunchedEffect(previewSceneKey) { previewSceneKey?.let { giftManager.setPreviewScene(it) } }
    LaunchedEffect(previewAvatarKey) { previewAvatarKey?.let { giftManager.setPreviewAvatar(it) } }

    val previewSceneIndex = remember(previewSceneKey, sceneKeys) {
        val idx = previewSceneKey?.let { sceneKeys.indexOf(it) } ?: -1
        idx.coerceAtLeast(0)
    }
    val previewSceneTitle = remember(previewSceneKey) {
        previewSceneKey?.let { PixelArtCatalog.resolveBanner(it).title } ?: "\u2014"
    }
    val previewAvatarLabel = remember(previewAvatarKey, unlockedAvatars) {
        unlockedAvatars.firstOrNull { it.key == previewAvatarKey }
            ?.label?.replace("Premium Avatar ", "Edition ") ?: ""
    }

    SettingsScaffold(
        title = "Creator Gift Box",
        onBack = onBack,
        modifier = modifier,
    ) { hazeState ->
        // Creator Gift Box Live Preview (screenshot-parity hero card; free for everyone)
        if (sceneKeys.isNotEmpty()) {
            GiftBoxLivePreviewCard(
                sceneKey = previewSceneKey ?: sceneKeys.first(),
                sceneTitle = previewSceneTitle,
                avatarKey = previewAvatarKey,
                avatarLabel = previewAvatarLabel,
                profileName = activeProfile.name,
                sceneIndex = previewSceneIndex,
                sceneCount = sceneKeys.size,
                onAdvanceScene = {
                    if (sceneKeys.isNotEmpty()) {
                        previewSceneKey = sceneKeys[(previewSceneIndex + 1) % sceneKeys.size]
                    }
                },
                hazeState = hazeState,
            )
            Spacer(modifier = Modifier.height(Dimens.spacing20))
        }

        // Unopened Direct Drops (Always First When Available)
        if (unopenedGrants.isNotEmpty()) {
            OpenSettingsSectionHeader(title = "Waiting to unwrap (${unopenedGrants.size})")
            Spacer(modifier = Modifier.height(Dimens.spacing8))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                unopenedGrants.forEach { grant ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ShapeCard)
                            .settingsGlass(shape = ShapeCard, hazeState = hazeState)
                            .border(TavroGlassTokens.HairlineWidth, GoldAccent.copy(alpha = 0.50f), ShapeCard)
                            .padding(Dimens.spacing16),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = categoryDisplayBadge(grant.categoryEnum, grant.presentation.badgeText).uppercase(),
                                style = AppGlassTypography.caption.copy(
                                    color = GoldAccent,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 10.sp,
                                    letterSpacing = 0.6.sp,
                                ),
                            )
                            Spacer(modifier = Modifier.height(Dimens.spacing4))
                            Text(
                                text = grant.title,
                                style = AppGlassTypography.sheetTitle.copy(fontSize = 17.sp),
                            )
                            if (!grant.creatorNote.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(Dimens.spacing8))
                                Text(
                                    text = "\"${grant.creatorNote}\"",
                                    style = AppGlassTypography.caption.copy(
                                        color = TavroColors.TextWhite88,
                                        fontSize = 12.sp,
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(ShapeM)
                                        .background(Color.White.copy(alpha = 0.05f))
                                        .border(TavroGlassTokens.HairlineWidth, TavroGlassTokens.HairlineBorder, ShapeM)
                                        .padding(horizontal = Dimens.spacing12, vertical = 10.dp),
                                )
                            }
                            Spacer(modifier = Modifier.height(Dimens.spacing12))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = Dimens.minTouchTarget)
                                    .clip(ShapeFull)
                                    .background(Color.White)
                                    .pressable(
                                        scaleDown = TavroMotionTokens.PressScaleLarge,
                                        role = Role.Button,
                                        onClick = {
                                            if (grant.hasPendingChoices) {
                                                choicePickerGrant = grant
                                                return@pressable
                                            }
                                            val uid = currentSession?.userId ?: return@pressable
                                            if (unwrappingGrantId != null) return@pressable
                                            unwrappingGrantId = grant.id
                                            coroutineScope.launch {
                                                val res = giftManager.unboxGift(
                                                    giftClient = syncManager.giftClient,
                                                    grantId = grant.id,
                                                    currentUserId = uid,
                                                    offerGlobalEquipPrompt = false,
                                                )
                                                unwrappingGrantId = null
                                                res.fold(
                                                    onSuccess = { opened ->
                                                        if (opened.hasPendingChoices) {
                                                            choicePickerGrant = opened
                                                        } else if (opened.hasEquippableCosmetics()) {
                                                            equipDialogGrant = opened
                                                        } else {
                                                            onShowMessage("Unwrapped ${opened.title}")
                                                        }
                                                    },
                                                    onFailure = { err ->
                                                        val c = (err as? GiftApiException)?.code ?: ""
                                                        if (c == "CHOICES_REQUIRED") {
                                                            choicePickerGrant = grant
                                                        } else {
                                                            onShowMessage(GiftManager.humanizeGiftError(c, err.message))
                                                        }
                                                    },
                                                )
                                            }
                                        },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = when {
                                        grant.hasPendingChoices -> "Choose Rewards"
                                        unwrappingGrantId == grant.id -> "Unwrapping..."
                                        else -> "Unwrap Gift"
                                    },
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                        color = TavroColors.TextDark,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(Dimens.spacing20))
        }

        if (isSupporterOrCollector) {
            // STATE A — Collection wardrobe (Live Preview hero card shown above)
            // A2. Interactive Unlocked Wardrobe
            if (unlockedBanners.isNotEmpty() || unlockedAvatars.isNotEmpty()) {
                Spacer(modifier = Modifier.height(Dimens.spacing20))
                OpenSettingsSectionHeader(title = "Your collection")
                Spacer(modifier = Modifier.height(Dimens.spacing8))

                if (unlockedBanners.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(GoldAccent),
                            )
                            Text(
                                text = "Pixel scenes",
                                style = AppGlassTypography.sectionLabel,
                            )
                            Text(
                                text = "${unlockedBanners.size}",
                                style = AppGlassTypography.caption.tabularNumbers().copy(
                                    fontSize = 11.sp,
                                    color = GoldAccent.copy(alpha = 0.85f),
                                ),
                            )
                        }
                        Text(
                            text = previewSceneTitle,
                            style = AppGlassTypography.caption.copy(
                                fontSize = 11.sp,
                                color = TavroColors.TextWhite82,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        itemsIndexed(
                            items = unlockedBanners,
                            key = { idx, item -> "vault_banner_${item.key}_$idx" },
                        ) { _, item ->
                            val wornBy = profiles.firstOrNull { it.equippedPixelBannerKey() == item.key }
                            val isOnActive = wornBy?.id == activeProfile.id
                            val isSelected = item.key == previewSceneKey
                            val resolvedMeta = remember(item.key, item.label) {
                                PixelArtCatalog.resolveBanner(item.key, item.label)
                            }
                            Column(
                                modifier = Modifier
                                    .width(216.dp)
                                    .clip(ShapeL)
                                    .background(Color(0xFF101117))
                                    .border(
                                        width = if (isSelected) 1.5.dp else TavroGlassTokens.HairlineWidth,
                                        color = if (isSelected) Color.White else TavroGlassTokens.HairlineBorder,
                                        shape = ShapeL,
                                    )
                                    .pressable(
                                        scaleDown = TavroMotionTokens.PressScaleCompact,
                                        role = Role.Button,
                                        onClick = {
                                            previewSceneKey = item.key
                                            if (!isOnActive) {
                                                val currentOwner = ProfileRepository.findProfileWearingCosmetic(
                                                    slot = CosmeticSlot.PIXEL_BANNER.wireName,
                                                    key = item.key,
                                                    excludeProfileId = activeProfile.id,
                                                )
                                                if (currentOwner != null) {
                                                    quickEquipCosmetic = item
                                                } else {
                                                    ProfileRepository.equipCosmeticExclusive(
                                                        activeProfile.id,
                                                        CosmeticSlot.PIXEL_BANNER.wireName,
                                                        item.key,
                                                    )
                                                    onShowMessage("Equipped ${resolvedMeta.title} on ${activeProfile.name}")
                                                }
                                            }
                                        },
                                    ),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(70.dp),
                                ) {
                                    PixelArtBannerBackdrop(
                                        bannerKey = item.key,
                                        animate = false,
                                        topScrimAlpha = 0.08f,
                                        bottomScrimAlpha = 0.24f,
                                        horizontalLeftScrimAlpha = 0.14f,
                                        showBottomAccentHairline = isOnActive,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    if (isOnActive) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(8.dp)
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(Color.White),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Check,
                                                contentDescription = "Equipped",
                                                tint = TavroColors.TextDark,
                                                modifier = Modifier.size(12.dp),
                                            )
                                        }
                                    } else if (wornBy != null) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(8.dp)
                                                .clip(ShapeFull)
                                                .background(Color.Black.copy(alpha = 0.68f))
                                                .border(
                                                    TavroGlassTokens.HairlineWidth,
                                                    GoldAccent.copy(alpha = 0.50f),
                                                    ShapeFull,
                                                )
                                                .padding(horizontal = 8.dp, vertical = 3.dp),
                                        ) {
                                            Text(
                                                text = "On ${wornBy.name}",
                                                style = AppGlassTypography.caption.copy(
                                                    fontSize = 10.sp,
                                                    color = GoldAccent,
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                ) {
                                    Text(
                                        text = resolvedMeta.title,
                                        style = TextStyle(
                                            fontFamily = AppFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp,
                                            color = if (isOnActive) Color.White else TavroColors.TextWhite88,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = when {
                                            isOnActive -> "On ${activeProfile.name}"
                                            wornBy != null -> "On ${wornBy.name} · Tap to move"
                                            else -> "Tap to equip"
                                        },
                                        style = AppGlassTypography.caption.copy(
                                            fontSize = 11.sp,
                                            color = if (isOnActive) GoldAccent else TavroColors.TextWhite54,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                if (unlockedAvatars.isNotEmpty()) {
                    if (unlockedBanners.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(GoldAccent),
                            )
                            Text(
                                text = "Collector avatars",
                                style = AppGlassTypography.sectionLabel,
                            )
                            Text(
                                text = "${unlockedAvatars.size}",
                                style = AppGlassTypography.caption.tabularNumbers().copy(
                                    fontSize = 11.sp,
                                    color = GoldAccent.copy(alpha = 0.85f),
                                ),
                            )
                        }
                        Text(
                            text = previewAvatarLabel,
                            style = AppGlassTypography.caption.copy(
                                fontSize = 11.sp,
                                color = TavroColors.TextWhite82,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        itemsIndexed(
                            items = unlockedAvatars,
                            key = { idx, item -> "vault_avatar_${item.key}_$idx" },
                        ) { _, item ->
                            val wornBy = profiles.firstOrNull {
                                it.avatarId == item.key || it.avatarPresetId == item.key
                            }
                            val isOnActive = wornBy?.id == activeProfile.id
                            val isSelected = item.key == previewAvatarKey
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(72.dp)
                                    .pressable(
                                        scaleDown = TavroMotionTokens.PressScaleCompact,
                                        role = Role.Button,
                                        onClick = {
                                            previewAvatarKey = item.key
                                            if (!isOnActive) {
                                                val currentOwner = ProfileRepository.findProfileWearingCosmetic(
                                                    slot = CosmeticSlot.AVATAR_PRESET.wireName,
                                                    key = item.key,
                                                    excludeProfileId = activeProfile.id,
                                                )
                                                if (currentOwner != null) {
                                                    quickEquipCosmetic = item
                                                } else {
                                                    ProfileRepository.equipGiftedAvatarExclusive(activeProfile.id, item.key)
                                                    onShowMessage(
                                                        "Equipped ${item.label.replace("Premium Avatar ", "Edition ")} on ${activeProfile.name}",
                                                    )
                                                }
                                            }
                                        },
                                    ),
                            ) {
                                Box(
                                    modifier = Modifier.size(62.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(60.dp)
                                            .clip(CircleShape)
                                            .border(
                                                width = if (isSelected) 2.dp else 0.75.dp,
                                                color = when {
                                                    isSelected -> Color.White
                                                    wornBy != null -> TavroGlassTokens.HairlineBorder
                                                    else -> GoldAccent.copy(alpha = 0.45f)
                                                },
                                                shape = CircleShape,
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        GiftedAvatarThumbnail(
                                            avatarKey = item.key,
                                            label = item.label,
                                            artUrl = item.artUrl,
                                            contentDescription = item.label,
                                            modifier = Modifier
                                                .size(54.dp)
                                                .clip(CircleShape),
                                        )
                                    }
                                    if (isOnActive) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .size(18.dp)
                                                .clip(CircleShape)
                                                .background(Color.White)
                                                .border(Dimens.StrokeWidth, TavroColors.TextDark, CircleShape),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Check,
                                                contentDescription = "Equipped",
                                                tint = TavroColors.TextDark,
                                                modifier = Modifier.size(11.dp),
                                            )
                                        }
                                    } else if (wornBy != null) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .size(18.dp)
                                                .clip(CircleShape)
                                                .background(TavroColors.Background)
                                                .border(0.75.dp, GoldAccent.copy(alpha = 0.55f), CircleShape),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.SwapHoriz,
                                                contentDescription = "On ${wornBy.name}",
                                                tint = GoldAccent,
                                                modifier = Modifier.size(11.dp),
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(5.dp))
                                Text(
                                    text = if (wornBy != null) {
                                        "On ${wornBy.name}"
                                    } else {
                                        item.label.replace("Premium Avatar ", "Edition ")
                                    },
                                    style = AppGlassTypography.caption.copy(
                                        fontSize = 10.sp,
                                        color = when {
                                            wornBy != null -> GoldAccent
                                            isOnActive -> Color.White
                                            else -> TavroColors.TextWhite54
                                        },
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            // A3. Community — free & ad-free (TAVRO-branded; replaces payment cards)
            // A3. Community — free & ad-free (TAVRO-branded; no payment cards, ever)
            Spacer(modifier = Modifier.height(Dimens.spacing20))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ShapeCard)
                    .settingsGlass(shape = ShapeCard, hazeState = hazeState)
                    .border(TavroGlassTokens.HairlineWidth, GoldAccent.copy(alpha = 0.26f), ShapeCard)
                    .padding(Dimens.spacing16),
            ) {
                Text(
                    text = "Keep TAVRO free and ad-free",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = Color.White,
                    ),
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Built by one independent developer with no ads, trackers, or locked streaming features. Every pixel scene and collector avatar in this vault is free \u2014 no purchases, no tiers, no strings.",
                    style = AppGlassTypography.caption.copy(
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = TavroColors.TextWhite72,
                    ),
                )
                Spacer(modifier = Modifier.height(12.dp))
                HairlineDivider()
                Spacer(modifier = Modifier.height(10.dp))
                UtilityActionRow(
                    title = "View the Supporters Wall",
                    trailing = {
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            tint = TavroColors.TextWhite54,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    onClick = { onOpenSupportersWall?.invoke() },
                )
            }

            // A4. Active Passes
            if (activeGrants.isNotEmpty()) {
                Spacer(modifier = Modifier.height(Dimens.spacing20))
                OpenSettingsSectionHeader(title = "Active passes (${activeGrants.size})")
                Spacer(modifier = Modifier.height(Dimens.spacing8))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    activeGrants.forEach { grant ->
                        val accent = categoryAccentColor(grant.categoryEnum, grant.presentation.accentHex)
                        val hasAllAccessFeature = grant.entitlements.any {
                            it is GiftEntitlement.FeatureUnlock &&
                                (it.key == EntitlementSnapshot.ALL_COSMETICS_ACCESS_FEATURE ||
                                    it.key == EntitlementSnapshot.CREATOR_ALL_ACCESS_FEATURE)
                        }
                        val explicitCount = grant.entitlements.count { it is GiftEntitlement.CosmeticUnlock }
                        val nonCosmeticSummary = remember(grant) {
                            grant.entitlements.mapNotNull { ent ->
                                when (ent) {
                                    is GiftEntitlement.BadgeGrant -> ent.label.ifBlank { ent.key }
                                    is GiftEntitlement.FeatureUnlock -> ent.label.ifBlank { ent.key }
                                    is GiftEntitlement.QuotaOverride -> ent.label.ifBlank { "${ent.key}: ${ent.limit}" }
                                    is GiftEntitlement.CustomFlag -> ent.label.ifBlank { ent.key }
                                    else -> null
                                }
                            }.joinToString(" · ")
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(ShapeCard)
                                .settingsGlass(shape = ShapeCard, hazeState = hazeState)
                                .border(TavroGlassTokens.HairlineWidth, accent.copy(alpha = 0.30f), ShapeCard)
                                .padding(Dimens.spacing16),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = categoryDisplayBadge(grant.categoryEnum, grant.presentation.badgeText),
                                    style = AppGlassTypography.caption.copy(
                                        color = accent,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                )
                                Text(
                                    text = formatGiftExpirySummary(grant.expiresAtMs),
                                    style = AppGlassTypography.caption,
                                )
                            }
                            Spacer(modifier = Modifier.height(Dimens.spacing4))
                            Text(
                                text = grant.title,
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp,
                                    color = Color.White,
                                ),
                            )
                            if (hasAllAccessFeature || grant.hasEquippableCosmetics()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = if (hasAllAccessFeature) {
                                            buildString {
                                                append("All ")
                                                append(formatCountNoun(unlockedBanners.size, "scene", "scenes"))
                                                append(", ")
                                                append(formatCountNoun(unlockedAvatars.size, "avatar", "avatars"))
                                                append(" & future drops")
                                            }
                                        } else if (explicitCount == 1) {
                                            "1 cosmetic unlocked"
                                        } else {
                                            "$explicitCount cosmetics unlocked"
                                        },
                                        style = AppGlassTypography.caption.tabularNumbers().copy(
                                            fontSize = 12.sp,
                                            color = if (hasAllAccessFeature) GoldAccent.copy(alpha = 0.88f) else TavroColors.TextWhite72,
                                        ),
                                        modifier = Modifier.weight(1f),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(ShapeFull)
                                            .background(TavroColors.SurfaceElevated)
                                            .border(TavroGlassTokens.HairlineWidth, TavroGlassTokens.HairlineBorder, ShapeFull)
                                            .pressable(
                                                scaleDown = TavroMotionTokens.PressScaleCompact,
                                                role = Role.Button,
                                                onClick = { equipDialogGrant = grant },
                                            )
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "Equip",
                                            style = TextStyle(
                                                fontFamily = AppFontFamily,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 12.sp,
                                                color = Color.White,
                                            ),
                                        )
                                    }
                                }
                            } else if (nonCosmeticSummary.isNotBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = nonCosmeticSummary,
                                    style = AppGlassTypography.caption.copy(color = TavroColors.TextWhite72),
                                )
                            }
                        }
                    }
                }
            }

            // A5. Unified Utilities & Community Card
            Spacer(modifier = Modifier.height(Dimens.spacing20))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ShapeCard)
                    .settingsGlass(shape = ShapeCard, hazeState = hazeState)
                    .padding(Dimens.spacing16),
            ) {
                RedeemCodeExpanderBlock(
                    rowTitle = "Redeem a gift code",
                    expanded = redeemCodeExpanded,
                    onToggleExpanded = { redeemCodeExpanded = !redeemCodeExpanded },
                    codeInput = codeInput,
                    onCodeInputChange = {
                        codeInput = it.uppercase()
                        codeStatusMessage = null
                    },
                    codeStatusMessage = codeStatusMessage,
                    codeIsError = codeIsError,
                    isRedeeming = isRedeeming,
                    onRedeemClick = ::submitCodeRedemption,
                )

            }
        } else {
            // STATE B — Non-Supporter Mode

            // B1. Pending Code Callout
            if (currentSession == null && !pendingCode.isNullOrBlank()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ShapeCard)
                        .settingsGlass(shape = ShapeCard, hazeState = hazeState)
                        .border(TavroGlassTokens.HairlineWidth, GoldAccent.copy(alpha = 0.45f), ShapeCard)
                        .padding(Dimens.spacing16),
                ) {
                    Text(
                        text = "Gift code $pendingCode is saved",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = Color.White,
                        ),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Sign in with Google to claim it automatically.",
                        style = AppGlassTypography.caption.copy(
                            fontSize = 12.sp,
                            color = TavroColors.TextWhite72,
                        ),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = Dimens.minTouchTarget)
                            .clip(ShapeFull)
                            .background(Color.White)
                            .pressable(
                                scaleDown = TavroMotionTokens.PressScaleLarge,
                                role = Role.Button,
                                onClick = ::startGoogleSignIn,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Sign in with Google",
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = TavroColors.TextDark,
                            ),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(Dimens.spacing16))
            }


            // B3. Single Unified Account & Claim Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ShapeCard)
                    .settingsGlass(shape = ShapeCard, hazeState = hazeState)
                    .padding(Dimens.spacing16),
            ) {
                if (currentSession == null) {
                    Text(
                        text = "Google account",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = Color.White,
                        ),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Sign in so unlocked cosmetics stay synced across reinstalls and devices.",
                        style = AppGlassTypography.caption.copy(
                            fontSize = 12.sp,
                            color = TavroColors.TextWhite72,
                        ),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = Dimens.minTouchTarget)
                            .clip(ShapeFull)
                            .background(Color.White)
                            .pressable(
                                scaleDown = TavroMotionTokens.PressScaleLarge,
                                role = Role.Button,
                                onClick = ::startGoogleSignIn,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Sign in with Google",
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = TavroColors.TextDark,
                            ),
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentSession.email ?: "Signed in with Google",
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    color = Color.White,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (clockTampered) {
                                    "Device clock out of sync — tap Refresh to verify"
                                } else {
                                    "Ready for gifts & automatic supporter delivery"
                                },
                                style = AppGlassTypography.caption.copy(
                                    color = if (clockTampered) TavroColors.Warning else TavroColors.TextWhite54,
                                ),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(Dimens.minTouchTarget)
                                .clip(CircleShape)
                                .pressable(
                                    scaleDown = TavroMotionTokens.PressScaleCompact,
                                    role = Role.Button,
                                    onClickLabel = "Refresh Gift Box",
                                    onClick = ::refreshGifts,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = "Refresh",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                HairlineDivider()

                RedeemCodeExpanderBlock(
                    rowTitle = "Have a gift code?",
                    expanded = redeemCodeExpanded,
                    onToggleExpanded = { redeemCodeExpanded = !redeemCodeExpanded },
                    codeInput = codeInput,
                    onCodeInputChange = {
                        codeInput = it.uppercase()
                        codeStatusMessage = null
                    },
                    codeStatusMessage = codeStatusMessage,
                    codeIsError = codeIsError,
                    isRedeeming = isRedeeming,
                    onRedeemClick = ::submitCodeRedemption,
                )

            }
        }

        // Past & Ended (Both States)
        if (pastGrants.isNotEmpty()) {
            Spacer(modifier = Modifier.height(Dimens.spacing20))
            OpenSettingsSectionHeader(title = "Past & ended (${pastGrants.size})")
            Spacer(modifier = Modifier.height(Dimens.spacing8))
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacing8)) {
                pastGrants.forEach { grant ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ShapeM)
                            .background(Color.White.copy(alpha = 0.04f))
                            .border(TavroGlassTokens.HairlineWidth, SettingsTokens.HairlineDivider, ShapeM)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.History,
                            contentDescription = null,
                            tint = TavroColors.TextWhite42,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = grant.title,
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.sp,
                                    color = TavroColors.TextWhite54,
                                ),
                            )
                            Text(
                                text = grant.revokeReason ?: if (grant.statusEnum == GiftStatus.REVOKED) "Revoked" else "Expired",
                                style = AppGlassTypography.caption,
                            )
                        }
                    }
                }
            }
        }
    }

    equipDialogGrant?.let { grant ->
        PostUnboxEquipDialog(
            grant = grant,
            onDismiss = { equipDialogGrant = null },
            onEquippedFeedback = onShowMessage,
        )
    }

    val activeUid = session?.userId
    choicePickerGrant?.let { grant ->
        if (!activeUid.isNullOrBlank()) {
            TierChoicePickerDialog(
                grant = grant,
                userId = activeUid,
                onDismiss = { choicePickerGrant = null },
                onFinalized = { unlockedGrant ->
                    choicePickerGrant = null
                    equipDialogGrant = unlockedGrant
                },
            )
        }
    }

    quickEquipCosmetic?.let { item ->
        QuickCosmeticEquipDialog(
            cosmetic = item,
            onDismiss = { quickEquipCosmetic = null },
            onEquippedFeedback = onShowMessage,
        )
    }

}

@Composable
private fun RedeemCodeExpanderBlock(
    rowTitle: String,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    codeInput: String,
    onCodeInputChange: (String) -> Unit,
    codeStatusMessage: String?,
    codeIsError: Boolean,
    isRedeeming: Boolean,
    onRedeemClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = Dimens.minTouchTarget)
                .pressable(
                    scaleDown = TavroMotionTokens.PressScaleCompact,
                    role = Role.Button,
                    onClick = onToggleExpanded,
                )
                .padding(vertical = Dimens.spacing8),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = Icons.Outlined.ConfirmationNumber,
                    contentDescription = null,
                    tint = TavroColors.TextWhite72,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = rowTitle,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp,
                        color = Color.White,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = TavroColors.TextWhite54,
                modifier = Modifier.size(18.dp),
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = Dimens.spacing8),
            ) {
                Text(
                    text = "Enter a gift or drop code (e.g. EUTH-7K9P-M2XQ-4VTR).",
                    style = AppGlassTypography.caption,
                )
                Spacer(modifier = Modifier.height(10.dp))
                GiftMonochromeInputBox(
                    value = codeInput,
                    onValueChange = onCodeInputChange,
                    placeholder = "EUTH-XXXX-XXXX-XXXX",
                    monospace = true,
                )
                AnimatedVisibility(visible = !codeStatusMessage.isNullOrBlank()) {
                    Column {
                        Spacer(modifier = Modifier.height(Dimens.spacing8))
                        Text(
                            text = codeStatusMessage.orEmpty(),
                            style = AppGlassTypography.caption.copy(
                                color = if (codeIsError) Color(0xFFFF7A7A) else GoldAccent.copy(alpha = 0.92f),
                            ),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = Dimens.minTouchTarget)
                        .clip(ShapeFull)
                        .background(if (codeInput.isBlank()) Color.White.copy(alpha = 0.25f) else Color.White)
                        .pressable(
                            scaleDown = TavroMotionTokens.PressScaleLarge,
                            role = Role.Button,
                            onClick = onRedeemClick,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (isRedeeming) "Redeeming..." else "Redeem Code",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = TavroColors.TextDark,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun UtilityActionRow(
    title: String,
    trailing: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = Dimens.minTouchTarget)
            .pressable(
                scaleDown = TavroMotionTokens.PressScaleCompact,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(vertical = Dimens.spacing8),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                color = TavroColors.TextWhite88,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp),
        )
        trailing()
    }
}

@Composable
private fun GiftMonochromeInputBox(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    monospace: Boolean = false,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = Dimens.buttonHeight)
            .clip(ShapeM)
            .background(TavroColors.SurfaceSubtle)
            .border(TavroGlassTokens.HairlineWidth, TavroGlassTokens.HairlineBorder, ShapeM)
            .padding(horizontal = 14.dp, vertical = Dimens.spacing12),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                style = TextStyle(
                    fontFamily = if (monospace) FontFamily.Monospace else AppFontFamily,
                    fontSize = 14.sp,
                    color = TavroColors.TextWhite42,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            cursorBrush = SolidColor(Color.White),
            textStyle = TextStyle(
                fontFamily = if (monospace) FontFamily.Monospace else AppFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                color = Color.White,
                letterSpacing = if (monospace) 0.8.sp else 0.sp,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun formatCountNoun(count: Int, singular: String, plural: String): String =
    if (count == 1) "$count $singular" else "$count $plural"
