package com.vittix.drishtivnc.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * CP-17 monoline icon set matching the approved V2.1-R2 prototype SVG symbols
 * (24dp viewport, 2px stroke). Icons are tinted by [androidx.compose.material3.Icon].
 */
internal object DrishtiIcons {
    private fun strokeIcon(name: String, mirrored: Boolean = false, path: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            // Points the other way in right-to-left layouts.
            autoMirror = mirrored,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = path,
        ).build()

    private fun filledIcon(name: String, path: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).path(
            fill = SolidColor(Color.Black),
            pathBuilder = path,
        ).build()

    private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
        moveTo(cx - r, cy)
        arcToRelative(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, dx1 = r * 2, dy1 = 0f)
        arcToRelative(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, dx1 = -r * 2, dy1 = 0f)
        close()
    }

    val Add: ImageVector = strokeIcon("DrishtiAdd") {
        moveTo(12f, 5f); lineTo(12f, 19f); moveTo(5f, 12f); lineTo(19f, 12f)
    }

    val Search: ImageVector = strokeIcon("DrishtiSearch") {
        circle(11f, 11f, 7f)
        moveTo(20f, 20f); lineTo(16.5f, 16.5f)
    }

    val Close: ImageVector = strokeIcon("DrishtiClose") {
        moveTo(6f, 6f); lineTo(18f, 18f); moveTo(18f, 6f); lineTo(6f, 18f)
    }

    val More: ImageVector = filledIcon("DrishtiMore") {
        circle(12f, 5f, 2f)
        circle(12f, 12f, 2f)
        circle(12f, 19f, 2f)
    }

    val Edit: ImageVector = strokeIcon("DrishtiEdit") {
        moveTo(4f, 20f); lineTo(8f, 20f); lineTo(20f, 8f); lineTo(16f, 4f); lineTo(4f, 16f); close()
    }

    val Delete: ImageVector = strokeIcon("DrishtiDelete") {
        moveTo(4f, 7f); lineTo(20f, 7f)
        moveTo(9f, 7f); lineTo(9f, 4f); lineTo(15f, 4f); lineTo(15f, 7f)
        moveTo(6f, 7f); lineTo(7f, 20f); lineTo(17f, 20f); lineTo(18f, 7f)
        moveTo(10f, 11f); lineTo(10f, 16f)
        moveTo(14f, 11f); lineTo(14f, 16f)
    }

    val Server: ImageVector = strokeIcon("DrishtiServer") {
        moveTo(5f, 4f); lineTo(19f, 4f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = 2f, dy1 = 2f)
        lineTo(21f, 9f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = -2f, dy1 = 2f)
        lineTo(5f, 11f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = -2f, dy1 = -2f)
        lineTo(3f, 6f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = 2f, dy1 = -2f)
        close()
        moveTo(5f, 13f); lineTo(19f, 13f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = 2f, dy1 = 2f)
        lineTo(21f, 18f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = -2f, dy1 = 2f)
        lineTo(5f, 20f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = -2f, dy1 = -2f)
        lineTo(3f, 15f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = 2f, dy1 = -2f)
        close()
    }

    val Shield: ImageVector = strokeIcon("DrishtiShield") {
        moveTo(12f, 3f); lineTo(20f, 6f); lineTo(20f, 12f)
        curveTo(20f, 17f, 16.6f, 20f, 12f, 21f)
        curveTo(7.4f, 20f, 4f, 17f, 4f, 12f)
        lineTo(4f, 6f); close()
        moveTo(9f, 12f); lineTo(11f, 14f); lineTo(15f, 10f)
    }

    val Lock: ImageVector = strokeIcon("DrishtiLock") {
        moveTo(7f, 11f); lineTo(17f, 11f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = 2f, dy1 = 2f)
        lineTo(19f, 19f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = -2f, dy1 = 2f)
        lineTo(7f, 21f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = -2f, dy1 = -2f)
        lineTo(5f, 13f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = 2f, dy1 = -2f)
        close()
        moveTo(8f, 11f); lineTo(8f, 8f)
        arcToRelative(4f, 4f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = 8f, dy1 = 0f)
        lineTo(16f, 11f)
    }

    val Eye: ImageVector = strokeIcon("DrishtiEye") { eye() }

    val EyeOff: ImageVector = strokeIcon("DrishtiEyeOff") {
        eye()
        moveTo(4f, 20f); lineTo(20f, 4f)
    }

    private fun PathBuilder.eye() {
        moveTo(2.5f, 12f)
        curveTo(5f, 7.5f, 8.2f, 5.5f, 12f, 5.5f)
        curveTo(15.8f, 5.5f, 19f, 7.5f, 21.5f, 12f)
        curveTo(19f, 16.5f, 15.8f, 18.5f, 12f, 18.5f)
        curveTo(8.2f, 18.5f, 5f, 16.5f, 2.5f, 12f)
        close()
        moveTo(9f, 12f)
        arcToRelative(3f, 3f, 0f, isMoreThanHalf = true, isPositiveArc = true, dx1 = 6f, dy1 = 0f)
        arcToRelative(3f, 3f, 0f, isMoreThanHalf = true, isPositiveArc = true, dx1 = -6f, dy1 = 0f)
        close()
    }

    val Warn: ImageVector = strokeIcon("DrishtiWarn") {
        moveTo(12f, 4f); lineTo(21f, 20f); lineTo(3f, 20f); close()
        moveTo(12f, 10f); lineTo(12f, 14f)
        moveTo(12f, 17f); lineTo(12.01f, 17f)
    }

    val ChevronRight: ImageVector = strokeIcon("DrishtiChevronRight", mirrored = true) {
        moveTo(9f, 5f); lineTo(16f, 12f); lineTo(9f, 19f)
    }

    val ChevronDown: ImageVector = strokeIcon("DrishtiChevronDown") {
        moveTo(5f, 9f); lineTo(12f, 16f); lineTo(19f, 9f)
    }

    val Back: ImageVector = strokeIcon("DrishtiBack", mirrored = true) {
        moveTo(15f, 5f); lineTo(8f, 12f); lineTo(15f, 19f)
    }

    val Info: ImageVector = strokeIcon("DrishtiInfo") {
        circle(12f, 12f, 9f)
        moveTo(12f, 11f); lineTo(12f, 16f)
        moveTo(12f, 8f); lineTo(12.01f, 8f)
    }

    val Person: ImageVector = strokeIcon("DrishtiPerson") {
        circle(12f, 8f, 4f)
        moveTo(4f, 21f)
        curveTo(4f, 17f, 7.6f, 14f, 12f, 14f)
        curveTo(16.4f, 14f, 20f, 17f, 20f, 21f)
    }

    val Key: ImageVector = strokeIcon("DrishtiKey") {
        circle(8f, 15f, 4f)
        moveTo(11f, 12f); lineTo(20f, 3f)
        moveTo(16f, 7f); lineTo(19f, 10f)
    }

    val Monitor: ImageVector = strokeIcon("DrishtiMonitor") {
        moveTo(4f, 5f); lineTo(20f, 5f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = 2f, dy1 = 2f)
        lineTo(20f, 14f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = -2f, dy1 = 2f)
        lineTo(4f, 16f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = -2f, dy1 = -2f)
        lineTo(2f, 7f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = 2f, dy1 = -2f)
        close()
        moveTo(8f, 21f); lineTo(16f, 21f)
        moveTo(12f, 16f); lineTo(12f, 21f)
    }

    val Copy: ImageVector = strokeIcon("DrishtiCopy") {
        moveTo(9f, 9f); lineTo(19f, 9f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = 2f, dy1 = 2f)
        lineTo(21f, 20f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = -2f, dy1 = 2f)
        lineTo(9f, 22f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = -2f, dy1 = -2f)
        lineTo(7f, 11f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = 2f, dy1 = -2f)
        close()
        moveTo(5f, 15f); lineTo(3f, 15f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = -2f, dy1 = -2f)
        lineTo(1f, 4f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = 2f, dy1 = -2f)
        lineTo(13f, 2f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = 2f, dy1 = 2f)
        lineTo(15f, 5f)
    }

    val Keyboard: ImageVector = strokeIcon("DrishtiKeyboard") {
        moveTo(5f, 6f); lineTo(19f, 6f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = 2f, dy1 = 2f)
        lineTo(21f, 16f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = -2f, dy1 = 2f)
        lineTo(5f, 18f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = -2f, dy1 = -2f)
        lineTo(3f, 8f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = 2f, dy1 = -2f)
        close()
        moveTo(7f, 10f); lineTo(7.01f, 10f)
        moveTo(11f, 10f); lineTo(11.01f, 10f)
        moveTo(15f, 10f); lineTo(15.01f, 10f)
        moveTo(7f, 14f); lineTo(17f, 14f)
    }

    /** A key cap with the Ctrl caret; the prototype has no extra-keys symbol. */
    val ExtraKeys: ImageVector = strokeIcon("DrishtiExtraKeys") {
        moveTo(7f, 4f); lineTo(17f, 4f)
        arcToRelative(3f, 3f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = 3f, dy1 = 3f)
        lineTo(20f, 17f)
        arcToRelative(3f, 3f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = -3f, dy1 = 3f)
        lineTo(7f, 20f)
        arcToRelative(3f, 3f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = -3f, dy1 = -3f)
        lineTo(4f, 7f)
        arcToRelative(3f, 3f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = 3f, dy1 = -3f)
        close()
        moveTo(8f, 13f); lineTo(12f, 9f); lineTo(16f, 13f)
    }

    val Mouse: ImageVector = strokeIcon("DrishtiMouse") {
        moveTo(12f, 3f); lineTo(12f, 3f)
        arcToRelative(5f, 5f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = 5f, dy1 = 5f)
        lineTo(17f, 16f)
        arcToRelative(5f, 5f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = -5f, dy1 = 5f)
        lineTo(12f, 21f)
        arcToRelative(5f, 5f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = -5f, dy1 = -5f)
        lineTo(7f, 8f)
        arcToRelative(5f, 5f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = 5f, dy1 = -5f)
        close()
        moveTo(12f, 7f); lineTo(12f, 11f)
    }

    /** A fingertip with a tap ring. */
    val Touch: ImageVector = strokeIcon("DrishtiTouch") {
        moveTo(9f, 21f); lineTo(9f, 10f)
        arcToRelative(3f, 3f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = 6f, dy1 = 0f)
        lineTo(15f, 21f)
        moveTo(5f, 10f)
        arcToRelative(7f, 7f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = 14f, dy1 = 0f)
    }

    /** The prototype draws "fit" exactly like fullscreen, so this one is distinct. */
    val FitScreen: ImageVector = strokeIcon("DrishtiFitScreen") {
        moveTo(5f, 5f); lineTo(19f, 5f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = 2f, dy1 = 2f)
        lineTo(21f, 17f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = -2f, dy1 = 2f)
        lineTo(5f, 19f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = -2f, dy1 = -2f)
        lineTo(3f, 7f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = 2f, dy1 = -2f)
        close()
        moveTo(8f, 10f); lineTo(16f, 10f); lineTo(16f, 14f); lineTo(8f, 14f); close()
    }

    /** "1:1", drawn as paths so it does not grow with the font scale. */
    val ActualSize: ImageVector = strokeIcon("DrishtiActualSize") {
        moveTo(4f, 9f); lineTo(6.5f, 7f); lineTo(6.5f, 17f)
        moveTo(15.5f, 9f); lineTo(18f, 7f); lineTo(18f, 17f)
        moveTo(11f, 10f); lineTo(11.01f, 10f)
        moveTo(11f, 14f); lineTo(11.01f, 14f)
    }

    val Fullscreen: ImageVector = strokeIcon("DrishtiFullscreen") {
        moveTo(4f, 9f); lineTo(4f, 4f); lineTo(9f, 4f)
        moveTo(20f, 9f); lineTo(20f, 4f); lineTo(15f, 4f)
        moveTo(4f, 15f); lineTo(4f, 20f); lineTo(9f, 20f)
        moveTo(20f, 15f); lineTo(20f, 20f); lineTo(15f, 20f)
    }

    val ExitFullscreen: ImageVector = strokeIcon("DrishtiExitFullscreen") {
        moveTo(9f, 4f); lineTo(9f, 9f); lineTo(4f, 9f)
        moveTo(15f, 4f); lineTo(15f, 9f); lineTo(20f, 9f)
        moveTo(9f, 20f); lineTo(9f, 15f); lineTo(4f, 15f)
        moveTo(15f, 20f); lineTo(15f, 15f); lineTo(20f, 15f)
    }

    val Disconnect: ImageVector = strokeIcon("DrishtiDisconnect") {
        moveTo(12f, 3f); lineTo(12f, 11f)
        moveTo(6.3f, 7.3f)
        arcToRelative(8f, 8f, 0f, isMoreThanHalf = true, isPositiveArc = false, dx1 = 11.4f, dy1 = 0f)
    }

    val Clipboard: ImageVector = strokeIcon("DrishtiClipboard") {
        moveTo(7f, 4f); lineTo(17f, 4f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = 2f, dy1 = 2f)
        lineTo(19f, 19f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = -2f, dy1 = 2f)
        lineTo(7f, 21f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = -2f, dy1 = -2f)
        lineTo(5f, 6f)
        arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = 2f, dy1 = -2f)
        close()
        moveTo(9f, 4f); lineTo(9f, 3f); lineTo(15f, 3f); lineTo(15f, 4f)
        moveTo(9f, 10f); lineTo(15f, 10f)
        moveTo(9f, 14f); lineTo(15f, 14f)
    }
}
