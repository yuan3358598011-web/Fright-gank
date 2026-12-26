package com.holoskirmish.app.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object HoloIcons {
    private fun buildIcon(name: String, pathData: String): ImageVector {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).addPath(
            pathData = PathParser().parsePathString(pathData).toNodes(),
            fill = null,
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ).build()
    }

    val Crosshair: ImageVector by lazy {
        ImageVector.Builder(
            name = "Crosshair",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).addPath(
            pathData = PathParser().parsePathString(
                "M 14.07 4.79 A 7.5 7.5 0 0 1 19.21 9.93 M 19.21 14.07 A 7.5 7.5 0 0 1 14.07 19.21 M 9.93 19.21 A 7.5 7.5 0 0 1 4.79 14.07 M 4.79 9.93 A 7.5 7.5 0 0 1 9.93 4.79"
            ).toNodes(),
            fill = null,
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.5f,
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Miter
        ).addPath(
            pathData = PathParser().parsePathString(
                "M 12 1.5 L 13.39 8.57 A 3.7 3.7 0 0 1 15.43 10.61 L 22.5 12 L 15.43 13.39 A 3.7 3.7 0 0 1 13.39 15.43 L 12 22.5 L 10.61 15.43 A 3.7 3.7 0 0 1 8.57 13.39 L 1.5 12 L 8.57 10.61 A 3.7 3.7 0 0 1 10.61 8.57 Z"
            ).toNodes(),
            fill = SolidColor(Color.White),
            stroke = null
        ).build()
    }

    val Wifi: ImageVector by lazy {
        buildIcon("Wifi", "M 12 20 L 12 20.01 M 5 12.59 A 10 10 0 0 1 19 12.59 M 8.5 16.1 A 5 5 0 0 1 15.5 16.1")
    }

    val Bluetooth: ImageVector by lazy {
        buildIcon("Bluetooth", "M 6.5 6.5 L 17.5 17.5 L 12 23 L 12 1 L 17.5 6.5 L 6.5 17.5")
    }

    val Usb: ImageVector by lazy {
        buildIcon("Usb", "M 10 17 L 7 14 L 10 11 M 7 14 L 17 14 L 17 3 M 12 21 L 12 14 M 9 3 L 15 3")
    }

    val Gamepad: ImageVector by lazy {
        buildIcon("Gamepad", "M 6 12 L 10 12 M 8 10 L 8 14 M 15 11 L 15.01 11 M 18 13 L 18.01 13 M 21 12 A 9 9 0 0 0 3 12 A 9 9 0 0 0 21 12")
    }

    val ShieldAlert: ImageVector by lazy {
        buildIcon("ShieldAlert", "M 12 22 C 12 22 20 18 20 12 V 7 L 12 4 L 4 7 V 12 C 4 18 12 22 12 22 Z M 12 8 V 12 M 12 16 H 12.01")
    }

    val ShieldCheck: ImageVector by lazy {
        buildIcon("ShieldCheck", "M 12 22 C 12 22 20 18 20 12 V 7 L 12 4 L 4 7 V 12 C 4 18 12 22 12 22 Z M 9 12 L 11 14 L 15 9")
    }

    val HeartPulse: ImageVector by lazy {
        buildIcon("HeartPulse", "M 19.5 12.57 L 12 20 L 4.5 12.57 A 5.4 5.4 0 1 1 12.13 4.94 L 12.5 5.31 L 12.87 4.94 A 5.4 5.4 0 1 1 20.5 12.57 Z M 3 12 H 8 L 10 9 L 13 15 L 15 12 H 21")
    }

    val AmmoBox: ImageVector by lazy {
        buildIcon("AmmoBox", "M 4 7 H 20 V 20 H 4 Z M 9 7 V 4 H 15 V 7 M 8 12 H 16")
    }

    val Radar: ImageVector by lazy {
        buildIcon("Radar", "M 12 3 A 9 9 0 1 1 12 21 A 9 9 0 1 1 12 3 M 12 7 A 5 5 0 1 1 12 17 A 5 5 0 1 1 12 7 M 11 12 A 1 1 0 1 1 13 12 A 1 1 0 1 1 11 12 M 12 12 L 19 5")
    }

    val Goggles: ImageVector by lazy {
        buildIcon("Goggles", "M 2 10 A 2 2 0 0 1 4 8 H 8 A 2 2 0 0 1 10 10 V 14 A 2 2 0 0 1 8 16 H 4 A 2 2 0 0 1 2 14 Z M 14 10 A 2 2 0 0 1 16 8 H 20 A 2 2 0 0 1 22 10 V 14 A 2 2 0 0 1 20 16 H 16 A 2 2 0 0 1 14 14 Z M 10 12 H 14")
    }

    val Radio: ImageVector by lazy {
        buildIcon("Radio", "M 5 8 A 2 2 0 0 1 7 6 H 17 A 2 2 0 0 1 19 8 V 19 A 2 2 0 0 1 17 21 H 7 A 2 2 0 0 1 5 19 Z M 12 8 V 3 M 9 3 H 15 M 12 14 A 3 3 0 1 1 12 17 A 3 3 0 1 1 12 14")
    }

    val Play: ImageVector by lazy {
        buildIcon("Play", "M 5 3 L 19 12 L 5 21 Z")
    }

    val Users: ImageVector by lazy {
        buildIcon("Users", "M 9 7 A 4 4 0 1 1 9 3 A 4 4 0 1 1 9 7 Z M 17 11 A 4 4 0 1 0 17 3 M 3 21 V 19 A 4 4 0 0 1 7 15 H 11 A 4 4 0 0 1 15 19 V 21 M 16 21 V 19 A 4 4 0 0 0 13 15.13")
    }

    val QrLink: ImageVector by lazy {
        buildIcon("QrLink", "M 3 3 H 10 V 10 H 3 Z M 14 3 H 21 V 10 H 14 Z M 3 14 H 10 V 21 H 3 Z M 14 14 H 17 V 17 H 14 Z M 17 17 L 21 21")
    }

    val ArrowBack: ImageVector by lazy {
        buildIcon("ArrowBack", "M 19 12 H 5 M 12 19 L 5 12 L 12 5")
    }

    val BoltFire: ImageVector by lazy {
        buildIcon("BoltFire", "M 13 2 L 3 14 H 12 L 10 22 L 21 10 H 12 Z")
    }

    val HitTarget: ImageVector by lazy {
        buildIcon("HitTarget", "M 12 2 A 10 10 0 1 1 12 22 A 10 10 0 1 1 12 2 M 12 6 A 6 6 0 1 1 12 18 A 6 6 0 1 1 12 6 M 12 10 A 2 2 0 1 1 12 14 A 2 2 0 1 1 12 10")
    }

    val Reload: ImageVector by lazy {
        buildIcon("Reload", "M 21 12 A 9 9 0 1 1 18 5.3 M 21 3 V 9 H 15")
    }

    val Unplug: ImageVector by lazy {
        buildIcon("Unplug", "M 19 5 L 12 12 M 15 3 L 21 9 M 11 13 L 5 19 L 7 21 L 13 15 M 9 17 L 7 15 M 17 9 L 19 11")
    }

    val ChevronUp: ImageVector by lazy {
        buildIcon("ChevronUp", "M 18 15 L 12 9 L 6 15")
    }

    val ChevronDown: ImageVector by lazy {
        buildIcon("ChevronDown", "M 6 9 L 12 15 L 18 9")
    }

    val Warning: ImageVector by lazy {
        buildIcon("Warning", "M 10.29 3.86 L 1.89 18.36 A 1 1 0 0 0 2.76 19.86 H 19.24 A 1 1 0 0 0 20.11 18.36 L 11.71 3.86 A 1 1 0 0 0 10.29 3.86 Z M 12 9 V 13 M 12 17 H 12.01")
    }
}
