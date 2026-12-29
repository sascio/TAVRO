package com.tavro.data.icons

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.tavro.core.gifts.EntitlementSnapshot
import java.util.concurrent.ConcurrentHashMap

data class AppIconOption(
    val id: String,
    val label: String,
    val subtitle: String,
    val accentHex: String,
    val isFree: Boolean,
    val cosmeticKey: String?,
    val assetPath: String,
    val aliasClassName: String,
    val vaultStoragePath: String? = null,
) {
    val accentColor: Color
        get() = try {
            Color(android.graphics.Color.parseColor(accentHex))
        } catch (_: Throwable) {
            Color.White
        }
}

/** TAVRO launcher variants use the same official mark and are all free. */
object AppIconManager {

    const val DEFAULT_ICON_ID = "default"

    val allIcons: List<AppIconOption> = listOf(
        AppIconOption(
            id = "default",
            label = "TAVRO Crimson",
            subtitle = "Official TAVRO icon",
            accentHex = "#FB0115",
            isFree = true,
            cosmeticKey = null,
            assetPath = "app_icons/icon_obsidian.png",
            aliasClassName = "com.tavro.MainActivityAliasDefault",
        ),
        AppIconOption(
            id = "arctic_slate",
            label = "Arctic Slate",
            subtitle = "Titanium mist sheen",
            accentHex = "#A8BED6",
            isFree = true,
            cosmeticKey = null,
            assetPath = "app_icons/icon_arctic_slate.png",
            aliasClassName = "com.tavro.MainActivityAliasArcticSlate",
        ),
        AppIconOption(
            id = "midnight_sapphire",
            label = "Midnight Sapphire",
            subtitle = "Cinema cobalt glow",
            accentHex = "#5484FF",
            isFree = true,
            cosmeticKey = null,
            assetPath = "app_icons/icon_midnight_sapphire.png",
            aliasClassName = "com.tavro.MainActivityAliasMidnightSapphire",
        ),
        AppIconOption(
            id = "glacier_cyan",
            label = "Glacier Cyan",
            subtitle = "Prism ambient light",
            accentHex = "#46D2FF",
            isFree = true,
            cosmeticKey = null,
            assetPath = "app_icons/icon_glacier_cyan.png",
            aliasClassName = "com.tavro.MainActivityAliasGlacierCyan",
        ),
        AppIconOption(
            id = "emerald_mint",
            label = "Emerald Mint",
            subtitle = "Member velvet sheen",
            accentHex = "#6EF2B7",
            isFree = true,
            cosmeticKey = null,
            assetPath = "app_icons/icon_emerald_mint.png",
            aliasClassName = "com.tavro.MainActivityAliasEmeraldMint",
        ),
        AppIconOption(
            id = "amethyst_glow",
            label = "Amethyst Glow",
            subtitle = "Ultraviolet glass depth",
            accentHex = "#B388FF",
            isFree = true,
            cosmeticKey = null,
            assetPath = "app_icons/icon_amethyst_glow.png",
            aliasClassName = "com.tavro.MainActivityAliasAmethystGlow",
        ),
        AppIconOption(
            id = "imperial_gold",
            label = "Imperial Gold",
            subtitle = "Gilded premiere finish",
            accentHex = "#FFB84D",
            isFree = true,
            cosmeticKey = null,
            assetPath = "app_icons/icon_imperial_gold.png",
            aliasClassName = "com.tavro.MainActivityAliasImperialGold",
        ),
        AppIconOption(
            id = "rose_crimson",
            label = "Rose Crimson",
            subtitle = "Velvet ruby glass glow",
            accentHex = "#FF4D6D",
            isFree = true,
            cosmeticKey = null,
            assetPath = "app_icons/icon_rose_crimson.png",
            aliasClassName = "com.tavro.MainActivityAliasRoseCrimson",
        ),
    )

    val freeIcons: List<AppIconOption> = allIcons.filter { it.isFree }
    val premiumIcons: List<AppIconOption> = allIcons.filter { !it.isFree }

    private val bitmapCache = ConcurrentHashMap<String, ImageBitmap>()

    fun findById(id: String?): AppIconOption? {
        val clean = id?.trim()?.lowercase().orEmpty()
        if (clean.isEmpty()) return allIcons.first()
        return allIcons.firstOrNull {
            it.id == clean || it.cosmeticKey?.equals(clean, ignoreCase = true) == true
        }
    }


    fun isUnlocked(option: AppIconOption, entitlements: EntitlementSnapshot): Boolean = option.isFree

    fun resolveIconIdOrFallback(requestedId: String?, entitlements: EntitlementSnapshot): String {
        val option = findById(requestedId) ?: return DEFAULT_ICON_ID
        return if (isUnlocked(option, entitlements)) option.id else DEFAULT_ICON_ID
    }


    fun isAliasInstalled(context: Context, option: AppIconOption): Boolean {
        return runCatching {
            val component = ComponentName(context.packageName, option.aliasClassName)
            context.packageManager.getActivityInfo(component, PackageManager.MATCH_DISABLED_COMPONENTS)
            true
        }.getOrDefault(false)
    }

    /** Returns the bundled launcher variants. */
    fun availableIcons(context: Context): List<AppIconOption> =
        allIcons.filter { it.isFree || isAliasInstalled(context, it) }

    fun getActiveIconId(context: Context): String {
        val pm = context.packageManager
        val pkg = context.packageName
        for (icon in allIcons) {
            if (!isAliasInstalled(context, icon)) continue
            val state = runCatching {
                pm.getComponentEnabledSetting(ComponentName(pkg, icon.aliasClassName))
            }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
            if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                return icon.id
            }
        }
        return DEFAULT_ICON_ID
    }

    /**
     * Enables the target `<activity-alias>` FIRST before disabling sibling aliases so the
     * launcher always keeps a valid entry point and avoids blanking the home-screen shortcut.
     */
    fun applyAppIcon(context: Context, requestedId: String): Boolean {
        val target = findById(requestedId) ?: allIcons.first()
        if (!isAliasInstalled(context, target)) return false
        val pm = context.packageManager
        val pkg = context.packageName
        return runCatching {
            val targetComponent = ComponentName(pkg, target.aliasClassName)
            pm.setComponentEnabledSetting(
                targetComponent,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
            for (icon in allIcons) {
                if (icon.id == target.id || !isAliasInstalled(context, icon)) continue
                val other = ComponentName(pkg, icon.aliasClassName)
                val current = pm.getComponentEnabledSetting(other)
                if (current != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                    pm.setComponentEnabledSetting(
                        other,
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP,
                    )
                }
            }
            true
        }.getOrDefault(false)
    }

    /**
     * Fallback to the default if a stored icon is unknown.
     */
    fun enforceEntitlementIfNeeded(context: Context, entitlements: EntitlementSnapshot) {
        val activeId = getActiveIconId(context)
        val safeId = resolveIconIdOrFallback(activeId, entitlements)
        if (safeId != activeId) {
            applyAppIcon(context, safeId)
        }
    }

    fun loadLocalOrVaultBitmap(context: Context, option: AppIconOption): ImageBitmap? = loadPreviewBitmap(context, option.assetPath)

    fun loadPreviewBitmap(context: Context, assetPath: String): ImageBitmap? {
        bitmapCache[assetPath]?.let { return it }
        val decoded = runCatching {
            context.applicationContext.assets.open(assetPath).use { stream ->
                BitmapFactory.decodeStream(stream)?.asImageBitmap()
            }
        }.getOrNull()
        if (decoded != null) {
            bitmapCache[assetPath] = decoded
        }
        return decoded
    }
}
