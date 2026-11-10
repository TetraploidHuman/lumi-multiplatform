package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 全部数值来自参考截图（窗口 1174x832）的逐像素取样，
 * 页面代码里因此不再出现魔法数字。
 */
object Metro {

    /** 内容区底色 (31,31,31)。 */
    val ContentBg = Color(0xFF1F1F1F)

    /** 标题栏 + 命令行共用底色 (38,38,38)。 */
    val ChromeBg = Color(0xFF262626)

    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFCCCCCC)
    val TextNav = Color(0xFFECECEA)
    val TextMuted = Color(0xFF989896)
    val TextChevron = Color(0xFF8F8F8D)

    /** 导航选中行实测 (92,146,192)。 */
    val NavSelected = Color(0xFF5B92C0)
    val SortAccent = Color(0xFF6B8AA6)
    val Divider = Color(0xFF787878)

    /** 底部命令栏当前项实测 (44,57,66)。 */
    val BarItemSelected = Color(0xFF2C3942)

    /** 底部工具栏当前视图按钮实测 (38,38,38)。 */
    val IconItemSelected = Color(0xFF262626)

    // ---- interaction states -------------------------------------------------

    /** Hover wash for items on the dark content area. */
    val HoverWash = Color(0x14FFFFFF)

    /** Hover wash for items inside the acrylic panel. */
    val NavHover = Color(0x1FFFFFFF)

    /** Selected tile background in the grid. */
    val TileSelected = Color(0x335B94BF)

    /** Hover background for a grid tile. */
    val TileHover = Color(0x14FFFFFF)

    /** Close button hover, Windows uses a red fill. */
    val CloseHover = Color(0xFFC42B1C)

    /** Backdrop behind a file-type glyph in the grid. */
    val TileGlyphBg = Color(0xFF2A2A2A)

    /** Folder glyph colour, the Metro accent blue. */
    val FolderTint = Color(0xFF7EB6DC)

    /**
     * 导航栏是亚克力面板：壁纸透过率实测 0.2（即 tint 不透明度 0.8），
     * tint 自上而下 32,31,30 → 43,39,38，透出的就是桌面壁纸的明暗。
     */
    val NavTintTop = Color(0xFF201F1E)
    val NavTintBottom = Color(0xFF2B2726)
    const val NavWallpaperAlpha = 0.2f

    /** tint 与壁纸按 [NavWallpaperAlpha] 混合后的等效底色，用于自绘渐变兜底。 */
    val NavTintGradient = Brush.verticalGradient(
        0.000f to Color(0xFF3FA9A6A4),
        1.000f to Color(0xFF332B2726),
    )

    val NavWidth = 281.dp

    /** Width of the sidebar when collapsed to an icon rail. */
    val NavRailWidth = 48.dp
    val TitleHeight = 33.dp
    val ToolsHeight = 40.dp
    val NavRowHeight = 44.dp

    val SortHeight = 57.dp
    val ToolBarHeight = 40.dp
    val BottomHeight = 40.dp

    /** Command bar icon button width; the button itself is full bar height. */
    val CommandButtonWidth = 56.dp

    /** Horizontal gap between command bar buttons (reference pitch is 56 + 12 = 68dp). */
    val CommandButtonGap = 6.dp

    val TileWidth = 106.dp
    val TileHeight = 68.dp
    val TileGap = 36.dp
    val GridLeft = 24.dp
    val GridTop = 0.dp

    // ---- start screen ------------------------------------------------------

    /**
     * Side of one 1x1 tile. The reference grid is ~108px cells, so this is the single
     * knob that scales the whole Start screen.
     */
    val StartUnit = 108.dp

    /** Gutter between tiles, matching the thin dark line in the reference. */
    val StartTileGap = 4.dp

    /** Left icon rail width on the Start screen. */
    val StartRailWidth = 48.dp

    /** Top offset of the group titles. */
    val StartContentTop = 90.dp

    /** Gap between the two tile groups. */
    val StartGroupGap = 91.dp

    val LabelGap = 8.dp
    val LabelTail = 8.dp

    /** One line of the tile caption. */
    val LabelLineHeight = 14.dp

    /** Vertical pitch of a tile cell: thumbnail + gap + up-to-two caption lines + tail. */
    val CellHeight = TileHeight + LabelGap + LabelLineHeight * 2 + LabelTail

    /** Horizontal pitch of a tile cell: thumbnail + column gap. */
    val CellWidth = TileWidth + TileGap

    /**
     * System font stack.
     *
     * `FontFamily.SansSerif` on CanvasKit can fall back to downloading Noto glyphs
     * from Google Fonts, which fails offline and renders CJK text as tofu boxes.
     * CanvasKit resolves `sans-serif` through the browser, so asking for the generic
     * family keeps CJK glyphs coming from the platform instead of a remote font.
     */
    private val sans = FontFamily.SansSerif

    val MenuText = TextStyle(fontFamily = sans, fontSize = 12.sp, color = TextPrimary)
    val NavText = TextStyle(fontFamily = sans, fontSize = 14.sp, color = TextNav)
    val CrumbText = TextStyle(fontFamily = sans, fontSize = 14.sp, color = TextSecondary)
    val CrumbCurrent = TextStyle(fontFamily = sans, fontSize = 14.sp, color = TextPrimary)
    val SortText = TextStyle(fontFamily = sans, fontSize = 14.sp, color = TextPrimary)
    val SortValue = SortText.copy(color = SortAccent)
    val TileLabel = TextStyle(
        fontFamily = sans,
        fontSize = 12.sp,
        lineHeight = 14.sp,
        color = TextPrimary,
    )
    val BarText = TextStyle(fontFamily = sans, fontSize = 14.sp, color = TextPrimary)

    // ---- start screen ------------------------------------------------------

    val StartGroupTitle = TextStyle(
        fontFamily = sans,
        fontSize = 15.sp,
        color = TextPrimary,
    )

    val StartTileCaption = TextStyle(
        fontFamily = sans,
        fontSize = 11.sp,
        color = TextPrimary,
    )

    val StartGlyphLetter = TextStyle(
        fontFamily = sans,
        fontSize = 40.sp,
        color = Color(0xFFFFFFFF),
    )

    /** Glyphs sit on a coloured tile, so they are plain white/very light. */
    val StartGlyphTint = Color(0xFFFFFFFF)
}
