package com.goreecloud.apkinstaller

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Original line glyphs, drawn on one 24-unit grid with one stroke weight. */
internal object Glyphs {
    private fun glyph(name: String, vararg paths: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            paths.forEach {
                addPath(addPathNodes(it), stroke = SolidColor(Color.Black), strokeLineWidth = 1.75f,
                    strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            }
        }.build()

    val Open = glyph("Open", "M12 3v10", "M8 9.5l4 4 4-4", "M4 14v4a3 3 0 0 0 3 3h10a3 3 0 0 0 3-3v-4")
    val Apps = glyph("Apps", "M5.5 4h3A1.5 1.5 0 0 1 10 5.5v3A1.5 1.5 0 0 1 8.5 10h-3A1.5 1.5 0 0 1 4 8.5v-3A1.5 1.5 0 0 1 5.5 4z",
        "M15.5 4h3A1.5 1.5 0 0 1 20 5.5v3A1.5 1.5 0 0 1 18.5 10h-3A1.5 1.5 0 0 1 14 8.5v-3A1.5 1.5 0 0 1 15.5 4z",
        "M5.5 14h3a1.5 1.5 0 0 1 1.5 1.5v3A1.5 1.5 0 0 1 8.5 20h-3A1.5 1.5 0 0 1 4 18.5v-3A1.5 1.5 0 0 1 5.5 14z",
        "M14 17a3 3 0 1 0 6 0a3 3 0 1 0-6 0")
    val History = glyph("History", "M12 7.5V12l3.2 2", "M3.6 12a8.4 8.4 0 1 0 2.5-6", "M3.5 3.5v3.7h3.7")
    val Settings = glyph("Settings", "M4 7h7.5M17 7h3M4 17h3M12.500 17H20",
        "M11.700 7a2.600 2.600 0 1 0 5.200 0a2.600 2.600 0 1 0-5.200 0", "M7.100 17a2.600 2.600 0 1 0 5.200 0a2.600 2.600 0 1 0-5.200 0")
    val Close = glyph("Close", "M6 6l12 12M18 6L6 18")
    val Back = glyph("Back", "M19.500 12h-15M11 5.500L4.500 12l6.500 6.500")
    val Down = glyph("Down", "M6 9.500l6 6 6-6")
    val Next = glyph("Next", "M9.500 6l6 6-6 6")
    val Arrow = glyph("Arrow", "M4.500 12h15M13.500 6l6 6-6 6")
    val Check = glyph("Check", "M4.500 12.500l5 5L19.500 7")
    val Caution = glyph("Caution", "M12 4.200L2.900 19.800h18.200z", "M12 10v4.300M12 16.900v.1")
    val Stop = glyph("Stop", "M8.300 3.200h7.400l5.100 5.100v7.400l-5.100 5.100H8.300l-5.100-5.100V8.300z", "M12 7.800v5M12 16.100v.1")
    val Info = glyph("Info", "M3.500 12a8.500 8.500 0 1 0 17 0a8.500 8.500 0 1 0-17 0", "M12 11v5M12 7.900v.1")
    val Key = glyph("Key", "M3.800 15.500a4.200 4.200 0 1 0 8.400 0a4.200 4.200 0 1 0-8.400 0", "M11 12.500L19.500 4M15.700 7.800l2.800 2.800")
    val Shield = glyph("Shield", "M12 3l7.300 2.700v5.400c0 4.600-3 7.900-7.300 9.900-4.300-2-7.300-5.300-7.300-9.900V5.700z")
    val Layers = glyph("Layers", "M12 3.500l8.700 4.700L12 12.900 3.300 8.200z", "M3.300 12.200L12 16.900l8.700-4.700", "M3.300 16.100L12 20.800l8.700-4.700")
    val Device = glyph("Device", "M8.200 3h7.600a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H8.200a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z", "M10.800 18h2.400")
    val Hash = glyph("Hash", "M9.300 4L7.300 20M16.700 4l-2 16M4.500 9h16M3.500 15h16")
    val Box = glyph("Box", "M12 3l8 4.500v9L12 21l-8-4.500v-9z", "M4 7.500l8 4.500 8-4.500M12 12v9")
    val Search = glyph("Search", "M4 10.500a6.500 6.500 0 1 0 13 0a6.500 6.500 0 1 0-13 0", "M15.300 15.300L20 20")
    val Link = glyph("Link", "M14 4h6v6M20 4l-8.500 8.500", "M18.500 14v4a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V7.500a2 2 0 0 1 2-2h4")
    val Trash = glyph("Trash", "M4 7h16M9.500 7V4h5v3M6.200 7l.9 13h9.800l.9-13M10.200 11v5.500M13.800 11v5.500")
    val Message = glyph("Message", "M5.500 5h13A1.500 1.500 0 0 1 20 6.500v8a1.500 1.500 0 0 1-1.500 1.500H10l-4.500 4v-4A1.500 1.500 0 0 1 4 14.500v-8A1.500 1.500 0 0 1 5.500 5z")
}
