package com.tavro.ui.icons

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.CastConnected
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.SystemUpdateAlt
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorNode
import androidx.compose.ui.graphics.vector.VectorPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The generated TAVRO icon set must render exactly like the material icons
 * it replaces: same name, viewport, default size, autoMirror flag and path
 * data. If this fails, a call-site swap would change the UI look.
 */
class TavroIconSetTest {

    private val pairs: List<Pair<ImageVector, ImageVector>> = listOf(
        TavroIconSet.AutoMirrored.Filled.ArrowBack to Icons.AutoMirrored.Filled.ArrowBack,
        TavroIconSet.AutoMirrored.Outlined.ArrowBack to Icons.AutoMirrored.Outlined.ArrowBack,
        TavroIconSet.AutoMirrored.Outlined.ArrowForward to Icons.AutoMirrored.Outlined.ArrowForward,
        TavroIconSet.Filled.Check to Icons.Filled.Check,
        TavroIconSet.Filled.Close to Icons.Filled.Close,
        TavroIconSet.Outlined.Add to Icons.Outlined.Add,
        TavroIconSet.Outlined.AutoAwesome to Icons.Outlined.AutoAwesome,
        TavroIconSet.Outlined.CardGiftcard to Icons.Outlined.CardGiftcard,
        TavroIconSet.Outlined.CastConnected to Icons.Outlined.CastConnected,
        TavroIconSet.Outlined.Check to Icons.Outlined.Check,
        TavroIconSet.Outlined.CheckCircle to Icons.Outlined.CheckCircle,
        TavroIconSet.Outlined.ChevronRight to Icons.Outlined.ChevronRight,
        TavroIconSet.Outlined.Close to Icons.Outlined.Close,
        TavroIconSet.Outlined.ContentPaste to Icons.Outlined.ContentPaste,
        TavroIconSet.Outlined.Delete to Icons.Outlined.Delete,
        TavroIconSet.Outlined.DeleteOutline to Icons.Outlined.DeleteOutline,
        TavroIconSet.Outlined.Download to Icons.Outlined.Download,
        TavroIconSet.Outlined.ErrorOutline to Icons.Outlined.ErrorOutline,
        TavroIconSet.Outlined.Extension to Icons.Outlined.Extension,
        TavroIconSet.Outlined.Info to Icons.Outlined.Info,
        TavroIconSet.Outlined.Key to Icons.Outlined.Key,
        TavroIconSet.Outlined.KeyboardArrowDown to Icons.Outlined.KeyboardArrowDown,
        TavroIconSet.Outlined.Language to Icons.Outlined.Language,
        TavroIconSet.Outlined.LinkOff to Icons.Outlined.LinkOff,
        TavroIconSet.Outlined.Lock to Icons.Outlined.Lock,
        TavroIconSet.Outlined.MoreVert to Icons.Outlined.MoreVert,
        TavroIconSet.Outlined.OpenInNew to Icons.Outlined.OpenInNew,
        TavroIconSet.Outlined.PlayArrow to Icons.Outlined.PlayArrow,
        TavroIconSet.Outlined.PlaylistAdd to Icons.Outlined.PlaylistAdd,
        TavroIconSet.Outlined.Refresh to Icons.Outlined.Refresh,
        TavroIconSet.Outlined.Remove to Icons.Outlined.Remove,
        TavroIconSet.Outlined.Search to Icons.Outlined.Search,
        TavroIconSet.Outlined.Settings to Icons.Outlined.Settings,
        TavroIconSet.Outlined.Share to Icons.Outlined.Share,
        TavroIconSet.Outlined.SkipNext to Icons.Outlined.SkipNext,
        TavroIconSet.Outlined.Speed to Icons.Outlined.Speed,
        TavroIconSet.Outlined.SwapHoriz to Icons.Outlined.SwapHoriz,
        TavroIconSet.Outlined.Sync to Icons.Outlined.Sync,
        TavroIconSet.Outlined.SystemUpdateAlt to Icons.Outlined.SystemUpdateAlt,
        TavroIconSet.Outlined.Tune to Icons.Outlined.Tune,
        TavroIconSet.Outlined.Tv to Icons.Outlined.Tv,
        TavroIconSet.Outlined.VideoLibrary to Icons.Outlined.VideoLibrary,
        TavroIconSet.Outlined.Visibility to Icons.Outlined.Visibility,
        TavroIconSet.Outlined.VisibilityOff to Icons.Outlined.VisibilityOff,
        TavroIconSet.Outlined.Widgets to Icons.Outlined.Widgets,
    )

    @Test
    fun `generated icons match the icons they replace`() {
        assertEquals(45, pairs.size)
        for ((generated, upstream) in pairs) {
            assertEquals(upstream.name, generated.name)
            assertEquals(upstream.viewportWidth, generated.viewportWidth, 0f)
            assertEquals(upstream.viewportHeight, generated.viewportHeight, 0f)
            assertEquals(upstream.defaultWidth, generated.defaultWidth)
            assertEquals(upstream.defaultHeight, generated.defaultHeight)
            assertEquals(upstream.autoMirror, generated.autoMirror)
            assertEquals(
                "path data differs for ${upstream.name}",
                describe(upstream.root),
                describe(generated.root),
            )
        }
    }

    @Test
    fun `auto mirrored arrow back keeps RTL mirroring`() {
        assertTrue(TavroIconSet.AutoMirrored.Outlined.ArrowBack.autoMirror)
        assertTrue(TavroIconSet.AutoMirrored.Filled.ArrowBack.autoMirror)
        assertTrue(TavroIconSet.AutoMirrored.Outlined.ArrowForward.autoMirror)
    }

    @Suppress("UNCHECKED_CAST")
    private fun describe(node: VectorNode): String = when (node) {
        // VectorGroup.children is private in the public API; read it
        // reflectively in this JVM test so path data can be compared.
        is VectorGroup -> {
            val field = VectorGroup::class.java.getDeclaredField("children")
            field.isAccessible = true
            (field.get(node) as List<VectorNode>).joinToString(
                prefix = "group(${node.name})[",
                postfix = "]",
            ) { describe(it) }
        }
        is VectorPath -> buildString {
            append("path(fill=").append(node.fill)
            append(",fillAlpha=").append(node.fillAlpha)
            append(",stroke=").append(node.stroke)
            append(",strokeAlpha=").append(node.strokeAlpha)
            append(",strokeLineWidth=").append(node.strokeLineWidth)
            append(",strokeLineCap=").append(node.strokeLineCap)
            append(",strokeLineJoin=").append(node.strokeLineJoin)
            append(",strokeLineMiter=").append(node.strokeLineMiter)
            append(",pathFillType=").append(node.pathFillType)
            append(",data=").append(node.pathData.toString())
            append(")")
        }
    }
}
