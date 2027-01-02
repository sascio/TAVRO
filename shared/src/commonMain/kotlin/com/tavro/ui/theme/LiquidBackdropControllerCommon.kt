// TAVRO LiquidGlass slice C (sascio, 2026-12-31): verbatim pure-common capture plumbing
// from LiquidGlass.kt (PR #77 copy): BackdropSourceRegistry/LiquidBackdropController/
// LocalLiquidBackdropController/rememberLiquidBackdropController :69-191,
// isLiquidGlassCaptureSupported/rememberActiveScreenLiquidBackdropController :192-216
// (deltas: LocalContext/isLowEndHardware -> platformIsLowEndDevice, TIRAMISU gate ->
// platformSupportsAgslLiquidGlass, GlassStyle -> com.tavro.core),
// LiquidBackdropSourceElement/Node + liquidBackdropSource :218-285 verbatim.
// LocalGlassStyle :67 NOT here (landed GlassStyleCommon). AGSL engine is androidMain
// (GlassWindowPlatform.android.kt); LiquidGlassBackdropLayer held (see REPORT).
// DUPLICATE-DECL WARNING: exclude these decls from LiquidGlass.kt at PR #77 combine.
// Fix B (sascio, 2026-12-31) vs CI head 3891634: added missing ContentDrawScope import
// (cascade: LiquidBackdropSourceNode draw override/drawContent + receiver
// density/layoutDirection/size). Body otherwise verbatim; layer.record{} keeps
// original default density/layoutDirection/size. Compile UNVERIFIED; CI is gate.
package com.tavro.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import com.tavro.core.GlassStyle

/**
 * Pure LIFO source registry ensuring the most recently attached active screen owns backdrop
 * recording and cleanly falls back to any surviving source upon detach.
 */
internal class BackdropSourceRegistry<T : Any> {
    private val orderedSources = LinkedHashSet<T>()

    val activeSource: T?
        get() = orderedSources.lastOrNull()

    fun register(source: T): Boolean {
        val prev = activeSource
        orderedSources.remove(source)
        orderedSources.add(source)
        return activeSource !== prev
    }

    fun unregister(source: T): Boolean {
        val wasActive = activeSource === source
        orderedSources.remove(source)
        return wasActive
    }

    fun isActive(source: T): Boolean = activeSource === source

    fun size(): Int = orderedSources.size
}

/**
 * Coordinates GPU backdrop capture between underlying screen content and floating Liquid Glass chrome.
 * Supports LIFO source ownership during tab crossfades and monotonic [backdropVersion] tracking so
 * static frames skip redundant GPU layer re-recording.
 */
class LiquidBackdropController(
    val layer: GraphicsLayer
) {
    var backdropCoordinates: LayoutCoordinates? = null
    var hasRecordedFrame: Boolean = false
        internal set
    var backdropVersion: Long = 0L
        internal set
    internal var isRecording: Boolean = false

    private val sourceRegistry = BackdropSourceRegistry<DrawModifierNode>()
    private val observers = LinkedHashSet<DrawModifierNode>()

    internal fun isActiveSource(node: DrawModifierNode): Boolean = sourceRegistry.isActive(node)

    internal fun registerSource(node: DrawModifierNode) {
        val changed = sourceRegistry.register(node)
        if (changed) {
            hasRecordedFrame = false
            backdropCoordinates = null
            backdropVersion++
        }
        node.invalidateDraw()
        notifyBackdropUpdated()
    }

    internal fun updateSourceCoordinates(node: DrawModifierNode, coordinates: LayoutCoordinates) {
        if (sourceRegistry.isActive(node)) {
            backdropCoordinates = coordinates
            backdropVersion++
            notifyBackdropUpdated()
        }
    }

    internal fun unregisterSource(node: DrawModifierNode) {
        val wasActive = sourceRegistry.unregister(node)
        if (wasActive) {
            hasRecordedFrame = false
            backdropCoordinates = null
            backdropVersion++
            sourceRegistry.activeSource?.invalidateDraw()
            notifyBackdropUpdated()
        }
    }

    fun hasActiveObservers(): Boolean = observers.isNotEmpty()

    fun registerObserver(node: DrawModifierNode) {
        val wasEmpty = observers.isEmpty()
        observers.add(node)
        if (wasEmpty || !hasRecordedFrame) {
            sourceRegistry.activeSource?.invalidateDraw()
        }
    }

    fun unregisterObserver(node: DrawModifierNode) {
        observers.remove(node)
        if (observers.isEmpty()) {
            hasRecordedFrame = false
        }
    }

    fun forceRefresh() {
        backdropVersion++
        sourceRegistry.activeSource?.invalidateDraw()
        notifyBackdropUpdated()
    }

    internal fun markFrameCaptured() {
        hasRecordedFrame = true
        backdropVersion++
        notifyBackdropUpdated()
    }

    fun notifyBackdropUpdated() {
        observers.forEach { it.invalidateDraw() }
    }
}

val LocalLiquidBackdropController = staticCompositionLocalOf<LiquidBackdropController?> { null }

@Composable
fun rememberLiquidBackdropController(): LiquidBackdropController {
    val graphicsLayer = rememberGraphicsLayer()
    return remember(graphicsLayer) { LiquidBackdropController(graphicsLayer) }
}

/**
 * Returns true when optical AGSL Liquid Glass header/chrome capture is enabled on this device
 * (`GlassStyle.LIQUID`, UI blur enabled, non-low-end hardware, Android 13+ Tiramisu).

 */
@Composable
fun isLiquidGlassCaptureSupported(): Boolean {
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val glassStyle = LocalGlassStyle.current
    val isLowEnd = remember { platformIsLowEndDevice() }
    return uiBlurEnabled &&
        glassStyle == GlassStyle.LIQUID &&
        platformSupportsAgslLiquidGlass() &&
        !isLowEnd
}

/**
 * Resolves an active non-nested [LiquidBackdropController] for screens with sticky headers
 * (returning `null` when AGSL Liquid Glass capture is inactive).
 */
@Composable
fun rememberActiveScreenLiquidBackdropController(
    sharedOverride: LiquidBackdropController? = null
): LiquidBackdropController? {
    val isSupported = isLiquidGlassCaptureSupported()
    val localController = rememberLiquidBackdropController()
    return if (isSupported) (sharedOverride ?: localController) else null
}

private data class LiquidBackdropSourceElement(
    val controller: LiquidBackdropController
) : ModifierNodeElement<LiquidBackdropSourceNode>() {
    override fun create(): LiquidBackdropSourceNode = LiquidBackdropSourceNode(controller)

    override fun update(node: LiquidBackdropSourceNode) {
        node.updateController(controller)
    }
}

private class LiquidBackdropSourceNode(
    private var controller: LiquidBackdropController
) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {

    override fun onAttach() {
        controller.registerSource(this)
    }

    override fun onDetach() {
        controller.unregisterSource(this)
    }

    fun updateController(next: LiquidBackdropController) {
        if (controller !== next) {
            controller.unregisterSource(this)
            controller = next
            if (isAttached) controller.registerSource(this)
        }
        invalidateDraw()
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        controller.updateSourceCoordinates(this, coordinates)
    }

    override fun ContentDrawScope.draw() {
        val selfNode: DrawModifierNode = this@LiquidBackdropSourceNode
        if (!controller.isActiveSource(selfNode) || controller.isRecording || !controller.hasActiveObservers()) {
            if (controller.isActiveSource(selfNode) && !controller.isRecording) {
                controller.hasRecordedFrame = false
            }
            drawContent()
            return
        }
        controller.isRecording = true
        try {
            controller.layer.record {
                this@draw.drawContent()
            }
        } finally {
            controller.isRecording = false
        }
        drawLayer(controller.layer)
        controller.markFrameCaptured()
    }
}

/**
 * Records the content subtree into [controller.layer] whenever [active] is true AND at least one
 * floating Liquid Glass surface is actively attached & visible; bypasses recording completely otherwise.
 */
fun Modifier.liquidBackdropSource(
    controller: LiquidBackdropController?,
    active: Boolean
): Modifier {
    if (!active || controller == null) return this
    return this then LiquidBackdropSourceElement(controller)
}
