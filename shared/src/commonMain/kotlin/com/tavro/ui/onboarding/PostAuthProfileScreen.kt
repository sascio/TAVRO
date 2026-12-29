package com.tavro.ui.onboarding

import com.tavro.ui.components.PlatformBackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.stringResource
import tavro.shared.generated.resources.Res
import com.tavro.data.profile.DEFAULT_AVATAR_ID
import com.tavro.data.profile.ProfileManager
import com.tavro.data.profile.ProfileType
import com.tavro.data.profile.UserProfile
import com.tavro.data.sync.supabase.SupabaseSyncManager
import com.tavro.ui.components.tvFocusable
import com.tavro.ui.profile.AvatarWithThinRing
import com.tavro.ui.profile.DetroitProfileUnlockDialog
import com.tavro.ui.theme.LocalAmoledMode
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.rememberWindowDimensions
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

internal enum class PostAuthDestination { SELECT_PROFILE, SET_UP_PROFILE }

internal fun postAuthDestination(confirmedSignup: Boolean, restoredIds: Set<String>?): PostAuthDestination =
    if (confirmedSignup || restoredIds?.isEmpty() == true) PostAuthDestination.SET_UP_PROFILE
    else PostAuthDestination.SELECT_PROFILE

@Composable
internal fun PostAuthProfileSelector(restoredIds: Set<String>?, onSelected: () -> Unit) {
    val context = LocalContext.current
    val manager = remember(context) { ProfileManager.getInstance(context) }
    val profiles by manager.profiles.collectAsState()
    val allowed = if (restoredIds.isNullOrEmpty()) profiles else profiles.filter { it.id in restoredIds }
    var pendingProfileId by remember { mutableStateOf<String?>(null) }
    var finished by remember { mutableStateOf(false) }
    // Authentication is done; a selection (and PIN if required) is mandatory before browsing.
    BackHandler { }
    fun proceed(profile: UserProfile, verifiedPin: Boolean) {
        if (finished || (profile.isPinLocked && !verifiedPin)) return
        if (manager.selectProfile(profile.id)) {
            if (profile.isPinLocked) manager.unlockProfile(profile.id)
            finished = true
            onSelected()
        }
    }
    PostAuthProfileGrid(allowed, onProfileClick = { profile ->
        if (!finished) {
            if (profile.isPinLocked) pendingProfileId = profile.id
            else proceed(profile, false)
        }
    })
    val target = allowed.firstOrNull { it.id == pendingProfileId }
    if (target != null) {
        key(target.id, target.pinHash) {
            DetroitProfileUnlockDialog(
                profile = target,
                onDismissRequest = { pendingProfileId = null },
                onUnlocked = { pendingProfileId = null; proceed(target, true) },
            )
        }
    }
}

@Composable
internal fun PostAuthProfileGrid(profiles: List<UserProfile>, onProfileClick: (UserProfile) -> Unit) {
    val dims = rememberWindowDimensions()
    val columns = if (dims.isWideViewport) 4 else 2
    val backdrop = Brush.verticalGradient(listOf(Color(0xFF35171B), Color(0xFF170D10), Color.Black, Color.Black))
    Box(Modifier.fillMaxSize().background(backdrop).statusBarsPadding().navigationBarsPadding(), contentAlignment = Alignment.TopCenter) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth().fillMaxHeight().padding(horizontal = 24.dp),
            contentPadding = PaddingValues(top = if (dims.isCompactHeight) 24.dp else 48.dp, bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(painterResource(Res.drawable.app_logo), contentDescription = null, modifier = Modifier.size(42.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(Res.string.app_name), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(28.dp))
                    Text(stringResource(Res.string.post_auth_whos_watching), color = Color.White, fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
                    Spacer(Modifier.height(12.dp))
                }
            }
            items(profiles, key = { it.id }) { profile ->
                Column(
                    modifier = Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                        .clickable(role = Role.Button) { onProfileClick(profile) }
                        .tvFocusable(shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                        .testTag("post_auth_profile_" + profile.id).padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(contentAlignment = Alignment.BottomEnd) {
                        AvatarWithThinRing(
                            avatarId = profile.avatarId,
                            avatarSize = if (dims.isCompactHeight) 92.dp else 120.dp,
                            ringGap = 2.dp,
                            ringBorderWidth = 3.dp,
                            ringColor = profile.getAvatarColor().copy(alpha = 0.72f),
                        )
                        if (profile.isPinLocked) {
                            Box(Modifier.size(34.dp).clip(CircleShape).background(Color(0xFF26262A)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.Lock, contentDescription = stringResource(Res.string.post_auth_profile_locked), tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(profile.name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 2)
                }
            }
            if (profiles.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(stringResource(Res.string.post_auth_profiles_unavailable), color = Color.White, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** New-account setup from Settings uses the existing complete onboarding profile editor. */
@Composable
internal fun PostAuthProfileSetup(email: String?, suggestedName: String?, onComplete: () -> Unit) {
    val context = LocalContext.current
    val manager = remember(context) { ProfileManager.getInstance(context) }
    val sync = remember(context) { SupabaseSyncManager.getInstance(context) }
    val isAmoled = LocalAmoledMode.current
    val haze = remember { HazeState() }
    var name by remember { mutableStateOf(suggestedName?.takeIf { it.isNotBlank() } ?: email?.substringBefore('@').orEmpty()) }
    var avatar by remember { mutableStateOf(DEFAULT_AVATAR_ID) }
    var banner by remember { mutableStateOf<String?>(null) }
    var role by remember { mutableStateOf(ProfileType.STANDARD) }
    var kids by remember { mutableStateOf(false) }
    var pinHash by remember { mutableStateOf<String?>(null) }
    var plainPin by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    BackHandler { }
    val background = if (isAmoled) TavroColors.AmoledBackground else TavroColors.Background
    Box(Modifier.fillMaxSize().background(background).statusBarsPadding()) {
        Box(Modifier.matchParentSize().background(background).hazeSource(state = haze))
        OnboardingPage2Profile(
            profileName = name, onProfileNameChange = { name = it },
            avatarId = avatar, onAvatarIdChange = { avatar = it },
            pixelBannerKey = banner, onPixelBannerKeyChange = { banner = it },
            signedInEmail = email,
            role = role, onRoleChange = { role = it },
            isKids = kids, onKidsChange = { kids = it },
            pinHash = pinHash, plainPin = plainPin, onPinChange = { hash, plain -> pinHash = hash; plainPin = plain },
            onContinue = {
                if (!saving && name.trim().isNotBlank()) {
                    saving = true
                    val cosmetics = banner?.let { mapOf("pixel_banner" to it) } ?: emptyMap()
                    val profileType = if (kids) ProfileType.KIDS else role
                    val initial = manager.profiles.value.firstOrNull { it.id == "default_user" && it.name == "Primary" && !it.isPinLocked && it.avatarId == DEFAULT_AVATAR_ID }
                    if (initial != null) {
                        // Preserve the placeholder's ID (and associated library) without deleting any other profile.
                        manager.updateProfile(initial.copy(name = name.trim(), type = profileType, isKids = profileType == ProfileType.KIDS, avatarId = avatar, avatarPresetId = avatar, pin = null, pinHash = pinHash, isLocked = !pinHash.isNullOrBlank(), equippedCosmetics = cosmetics))
                        manager.selectProfile(initial.id)
                        if (!pinHash.isNullOrBlank()) manager.unlockProfile(initial.id)
                    } else {
                        manager.addProfile(UserProfile(name = name.trim(), type = profileType, isKids = profileType == ProfileType.KIDS, avatarId = avatar, avatarPresetId = avatar, pinHash = pinHash, isLocked = !pinHash.isNullOrBlank(), equippedCosmetics = cosmetics))
                    }
                    sync.scheduleSync(500L)
                    onComplete()
                }
            },
            hazeState = haze, isAmoled = isAmoled,
        )
    }
}
