package io.github.artcraftandroid.provizadian.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object PvTheme {
    var dark by mutableStateOf(true)
    var rightHandedLayout by mutableStateOf(true)

    private fun pick(d: Long, l: Long): Color = Color(if (dark) d else l)

    val BrandBlue = Color(0xFF0076FD)
    val AccentCyan = Color(0xFF32B5FF)
    val CanvasSurround: Color get() = pick(0xFF000000, 0xFFCCCCCC)
    val TopBarSurface: Color get() = pick(0xE81C1C1C, 0xE8EAEAEA)
    val BarInk: Color get() = pick(0xFFEAEAEA, 0xFF1F1F1F)
    val ActiveToolTint: Color get() = BrandBlue
    val PopoverFill: Color get() = pick(0xF51D1D1F, 0xF5EFEFEF)
    val PopoverEdge: Color get() = pick(0x28FFFFFF, 0x1F000000)
    val CardSurface: Color get() = pick(0xFF28282B, 0xFFE2E2E6)
    val CardSurfaceAlt: Color get() = pick(0xFF343439, 0xFFD5D5DA)
    val RowSelected: Color get() = BrandBlue
    val PrimaryText: Color get() = pick(0xFFF3F3F5, 0xFF161618)
    val SecondaryText: Color get() = pick(0xFFA6A6AD, 0xFF56565C)
    val MutedText: Color get() = pick(0xFF75757C, 0xFF7E7E86)
    val DividerLine: Color get() = pick(0x1EFFFFFF, 0x1A000000)
    val SideBarBg: Color get() = pick(0xE8171719, 0xDCE6E6E8)
    val SliderTrackBg: Color get() = pick(0xC93E3E42, 0xC9D8D8DC)
    val SliderThumbBg: Color get() = pick(0xFFA8A8AE, 0xFFFFFFFF)
    val DangerRed = Color(0xFFE84F51)
    val SuccessGreen = Color(0xFF34C759)
    val WarningAmber = Color(0xFFFF9F0A)

    val GalleryBackground: Color get() = pick(0xFF1A1A1D, 0xFFF2F2F5)
    val GalleryCard: Color get() = pick(0xFF252529, 0xFFFFFFFF)

    val BarHeight: Dp = 48.dp
    val PopoverCorner: Dp = 24.dp
    val SideBarWidth: Dp = 54.dp
    val SliderHeight: Dp = 172.dp
}
