package com.holoskirmish.app.ui

import androidx.compose.ui.graphics.Color
import com.holoskirmish.app.ui.icons.HoloIcons
import com.holoskirmish.app.ui.theme.HoloColors
import org.junit.Assert.*
import org.junit.Test

class HoloDesignSystemTest {

    @Test
    fun testHoloColorsContrastAndDefinitions() {
        val bgLuminance = HoloColors.BgCanvas.luminance()
        val textLuminance = HoloColors.TextPrimary.luminance()
        assertTrue("Text luminance ($textLuminance) must be much higher than background ($bgLuminance)", textLuminance > bgLuminance * 5)
        assertEquals(Color(0xFF0B0F14), HoloColors.BgCanvas)
        assertEquals(Color(0xFF00E676), HoloColors.TacticalGreen)
    }

    @Test
    fun testHoloIconsCountAndDimensions() {
        val icons = listOf(
            HoloIcons.Crosshair,
            HoloIcons.Wifi,
            HoloIcons.Bluetooth,
            HoloIcons.Usb,
            HoloIcons.Gamepad,
            HoloIcons.ShieldAlert,
            HoloIcons.ShieldCheck,
            HoloIcons.HeartPulse,
            HoloIcons.AmmoBox,
            HoloIcons.Radar,
            HoloIcons.Goggles,
            HoloIcons.Radio,
            HoloIcons.Play,
            HoloIcons.Users,
            HoloIcons.QrLink,
            HoloIcons.ArrowBack,
            HoloIcons.BoltFire,
            HoloIcons.HitTarget,
            HoloIcons.Reload,
            HoloIcons.Unplug,
            HoloIcons.ChevronUp,
            HoloIcons.ChevronDown,
            HoloIcons.Warning
        )

        assertEquals("Must have exactly 23 tactical icons", 23, icons.size)
        icons.forEach { icon ->
            assertNotNull(icon)
            assertEquals(24f, icon.defaultWidth.value)
            assertEquals(24f, icon.defaultHeight.value)
            assertEquals(24f, icon.viewportWidth)
            assertEquals(24f, icon.viewportHeight)
            assertFalse(icon.name.isEmpty())
        }
    }
}

private fun Color.luminance(): Float {
    val r = red
    val g = green
    val b = blue
    return 0.2126f * r + 0.7152f * g + 0.0722f * b
}
