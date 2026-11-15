package org.tetraploid.lumimultiplatform.ui.metro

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

    /** 错误提示文字：与诊断列表里的错误级别同一色。 */
    val ErrorText = Color(0xFFE06C75)

    /** 导航选中行实测 (92,146,192)。 */
    val NavSelected = Color(0xFF5B92C0)

    /** 强调用的浅蓝，用于开关轨道这类次级高亮。 */
    val Accent = Color(0xFF6B8AA6)

    val Divider = Color(0xFF787878)

    /** 底部命令栏当前项实测 (44,57,66)。 */
    val BarItemSelected = Color(0xFF2C3942)

    /** 底部工具栏当前视图按钮实测 (38,38,38)。 */
    val IconItemSelected = Color(0xFF262626)

    // ---- 交互状态

    /** 深色内容区条目的悬停底色。 */
    val HoverWash = Color(0x14FFFFFF)

    /** 亚克力面板内条目的悬停底色。 */
    val NavHover = Color(0x1FFFFFFF)

    /** 网格中选中图块的底色。 */
    val TileSelected = Color(0x335B94BF)

    /** 网格中图块的悬停底色。 */
    val TileHover = Color(0x14FFFFFF)

    /** 关闭按钮悬停：Windows 用红色实心。 */
    val CloseHover = Color(0xFFC42B1C)

    /**
     * 标准外壳底色：悬停时为悬停色，否则透明。
     *
     * Metro 只有一种反馈模型，所以每个单元格都用这些函数取底色，
     * 而不是各自重复同样的二分支 `when`。
     */
    val HoverBackground: (Boolean) -> Color = { hovered -> if (hovered) HoverWash else Color.Transparent }

    /** 与 [HoverBackground] 相同，但当前项保持实心 [fill]。 */
    fun selectedBackground(
        selected: Boolean,
        fill: Color,
        hover: Color = HoverWash,
    ): (Boolean) -> Color = { hovered ->
        when {
            selected -> fill
            hovered -> hover
            else -> Color.Transparent
        }
    }

    /** 控件禁用时恒为透明的 [HoverBackground]。 */
    fun enabledBackground(enabled: Boolean): (Boolean) -> Color = { hovered ->
        if (enabled && hovered) HoverWash else Color.Transparent
    }

    /** 网格中文件类型图标的底色。 */
    val TileGlyphBg = Color(0xFF2A2A2A)

    /** 文件夹图标颜色，取 Metro 强调蓝。 */
    val FolderTint = Color(0xFF7EB6DC)

    val NavWidth = 281.dp

    /** 侧栏收起为图标轨道时的宽度。 */
    val NavRailWidth = 48.dp
    val TitleHeight = 33.dp
    val NavRowHeight = 44.dp

    val ToolBarHeight = 40.dp
    val BottomHeight = 40.dp

    /** 命令栏图标按钮宽度；按钮本身占满栏高。 */
    val CommandButtonWidth = 56.dp

    /** 编辑器底部面板按钮宽度；三个标签因此等宽。 */
    val EditorPanelTabWidth = 96.dp

    /** 命令栏按钮之间的水平间距（参考图节距 56 + 12 = 68dp）。 */
    val CommandButtonGap = 6.dp

    val TileWidth = 106.dp
    val TileHeight = 68.dp
    val TileGap = 36.dp
    val GridLeft = 24.dp

    // ---- 图块单元格

    val LabelGap = 8.dp
    val LabelTail = 8.dp

    /** 图块标题的一行高度。 */
    val LabelLineHeight = 14.dp

    /** 图块单元格的纵向节距：缩略图 + 间距 + 至多两行标题 + 尾部留白。 */
    val CellHeight = TileHeight + LabelGap + LabelLineHeight * 2 + LabelTail

    /**
     * 系统字体栈。
     *
     * CanvasKit 上的 `FontFamily.SansSerif` 可能会去 Google Fonts 下载 Noto 字形，
     * 离线时失败，中文会变成豆腐块。CanvasKit 的 `sans-serif` 由浏览器解析，
     * 因此请求通用字族能让中文字形来自系统而不是远程字体。
     */
    private val sans = FontFamily.SansSerif

    val MenuText = TextStyle(fontFamily = sans, fontSize = 12.sp, color = TextPrimary)
    val NavText = TextStyle(fontFamily = sans, fontSize = 14.sp, color = TextNav)
    val CrumbText = TextStyle(fontFamily = sans, fontSize = 14.sp, color = TextSecondary)
    val CrumbCurrent = TextStyle(fontFamily = sans, fontSize = 14.sp, color = TextPrimary)

    /** 正文：命令栏、设置行、说明文字共用的 14sp 常规字。 */
    val BodyText = TextStyle(fontFamily = sans, fontSize = 14.sp, color = TextPrimary)
    val BodyMuted = BodyText.copy(color = TextMuted)

    /** 页面标题：比正文大一档，是命令栏上的视觉起点。 */
    val PageTitle = TextStyle(fontFamily = sans, fontSize = 18.sp, color = TextPrimary)

    val TileLabel = TextStyle(
        fontFamily = sans,
        fontSize = 12.sp,
        lineHeight = 14.sp,
        color = TextPrimary,
    )
    val BarText = TextStyle(fontFamily = sans, fontSize = 14.sp, color = TextPrimary)

    // ---- 开始屏幕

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

    // ---- 项目磁贴

    /**
     * 磁贴标题。
     *
     * 系统开始屏幕的磁贴标题是版面里最重的一档，比正文明显大。
     * 这里用 15sp 半粗，配合两行折行，长项目名也能读全。
     */
    val TileTitle = TextStyle(
        fontFamily = sans,
        fontSize = 15.sp,
        lineHeight = 18.sp,
        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
        color = TextPrimary,
    )

    /** 磁贴正文：说明文字，比标题弱一档，略微透明。 */
    val TileBody = TextStyle(
        fontFamily = sans,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        color = Color(0xCCFFFFFF),
    )

    /** 磁贴元信息：语言与时间，三级层次里最弱的一档。 */
    val TileMeta = TextStyle(
        fontFamily = sans,
        fontSize = 10.sp,
        color = Color(0x99FFFFFF),
    )

    /** 磁贴操作按钮的底衬：比常规悬停更明显，因为它压在彩色底板上。 */
    val TileActionWash = Color(0x33FFFFFF)

    /** 图标位于彩色图块上，因此使用纯白或极浅色。 */
    val StartGlyphTint = Color(0xFFFFFFFF)
}
