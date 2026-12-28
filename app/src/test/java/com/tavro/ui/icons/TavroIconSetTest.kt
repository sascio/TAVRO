package com.tavro.ui.icons

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.ArrowForwardIos
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Cable
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.CastConnected
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Storage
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
        TavroIconSet.AutoMirrored.Filled.ArrowForward to Icons.AutoMirrored.Filled.ArrowForward,
        TavroIconSet.AutoMirrored.Outlined.ArrowBack to Icons.AutoMirrored.Outlined.ArrowBack,
        TavroIconSet.AutoMirrored.Outlined.ArrowForward to Icons.AutoMirrored.Outlined.ArrowForward,
        TavroIconSet.AutoMirrored.Outlined.ArrowForwardIos to Icons.AutoMirrored.Outlined.ArrowForwardIos,
        TavroIconSet.AutoMirrored.Outlined.PlaylistAdd to Icons.AutoMirrored.Outlined.PlaylistAdd,
        TavroIconSet.Filled.Check to Icons.Filled.Check,
        TavroIconSet.Filled.CheckCircle to Icons.Filled.CheckCircle,
        TavroIconSet.Filled.CheckCircleOutline to Icons.Filled.CheckCircleOutline,
        TavroIconSet.Filled.Close to Icons.Filled.Close,
        TavroIconSet.Filled.DeleteOutline to Icons.Filled.DeleteOutline,
        TavroIconSet.Filled.Star to Icons.Filled.Star,
        TavroIconSet.Outlined.AccountCircle to Icons.Outlined.AccountCircle,
        TavroIconSet.Outlined.Add to Icons.Outlined.Add,
        TavroIconSet.Outlined.AutoAwesome to Icons.Outlined.AutoAwesome,
        TavroIconSet.Outlined.BookmarkBorder to Icons.Outlined.BookmarkBorder,
        TavroIconSet.Outlined.Cable to Icons.Outlined.Cable,
        TavroIconSet.Outlined.CardGiftcard to Icons.Outlined.CardGiftcard,
        TavroIconSet.Outlined.CastConnected to Icons.Outlined.CastConnected,
        TavroIconSet.Outlined.Check to Icons.Outlined.Check,
        TavroIconSet.Outlined.CheckCircle to Icons.Outlined.CheckCircle,
        TavroIconSet.Outlined.ChevronRight to Icons.Outlined.ChevronRight,
        TavroIconSet.Outlined.Close to Icons.Outlined.Close,
        TavroIconSet.Outlined.ContentPaste to Icons.Outlined.ContentPaste,
        TavroIconSet.Outlined.Delete to Icons.Outlined.Delete,
        TavroIconSet.Outlined.DeleteOutline to Icons.Outlined.DeleteOutline,
        TavroIconSet.Outlined.Description to Icons.Outlined.Description,
        TavroIconSet.Outlined.Download to Icons.Outlined.Download,
        TavroIconSet.Outlined.DownloadDone to Icons.Outlined.DownloadDone,
        TavroIconSet.Outlined.ErrorOutline to Icons.Outlined.ErrorOutline,
        TavroIconSet.Outlined.ExpandLess to Icons.Outlined.ExpandLess,
        TavroIconSet.Outlined.ExpandMore to Icons.Outlined.ExpandMore,
        TavroIconSet.Outlined.Extension to Icons.Outlined.Extension,
        TavroIconSet.Outlined.FileDownload to Icons.Outlined.FileDownload,
        TavroIconSet.Outlined.Forward10 to Icons.Outlined.Forward10,
        TavroIconSet.Outlined.History to Icons.Outlined.History,
        TavroIconSet.Outlined.Info to Icons.Outlined.Info,
        TavroIconSet.Outlined.Key to Icons.Outlined.Key,
        TavroIconSet.Outlined.KeyboardArrowDown to Icons.Outlined.KeyboardArrowDown,
        TavroIconSet.Outlined.KeyboardArrowUp to Icons.Outlined.KeyboardArrowUp,
        TavroIconSet.Outlined.Language to Icons.Outlined.Language,
        TavroIconSet.Outlined.LightMode to Icons.Outlined.LightMode,
        TavroIconSet.Outlined.LinkOff to Icons.Outlined.LinkOff,
        TavroIconSet.Outlined.Lock to Icons.Outlined.Lock,
        TavroIconSet.Outlined.MoreVert to Icons.Outlined.MoreVert,
        TavroIconSet.Outlined.Movie to Icons.Outlined.Movie,
        TavroIconSet.Outlined.OpenInNew to Icons.Outlined.OpenInNew,
        TavroIconSet.Outlined.PlayArrow to Icons.Outlined.PlayArrow,
        TavroIconSet.Outlined.PlaylistAdd to Icons.Outlined.PlaylistAdd,
        TavroIconSet.Outlined.Public to Icons.Outlined.Public,
        TavroIconSet.Outlined.Refresh to Icons.Outlined.Refresh,
        TavroIconSet.Outlined.Remove to Icons.Outlined.Remove,
        TavroIconSet.Outlined.Replay10 to Icons.Outlined.Replay10,
        TavroIconSet.Outlined.Search to Icons.Outlined.Search,
        TavroIconSet.Outlined.Security to Icons.Outlined.Security,
        TavroIconSet.Outlined.Settings to Icons.Outlined.Settings,
        TavroIconSet.Outlined.Share to Icons.Outlined.Share,
        TavroIconSet.Outlined.SkipNext to Icons.Outlined.SkipNext,
        TavroIconSet.Outlined.SkipPrevious to Icons.Outlined.SkipPrevious,
        TavroIconSet.Outlined.Speed to Icons.Outlined.Speed,
        TavroIconSet.Outlined.Storage to Icons.Outlined.Storage,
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
        assertEquals(70, pairs.size)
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
        assertTrue(TavroIconSet.AutoMirrored.Filled.ArrowForward.autoMirror)
        assertTrue(TavroIconSet.AutoMirrored.Outlined.ArrowForwardIos.autoMirror)
        assertTrue(TavroIconSet.AutoMirrored.Outlined.PlaylistAdd.autoMirror)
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
