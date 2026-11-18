package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiColors
import org.tetraploid.lumimultiplatform.ui.design.LumiContrast

/**
 * Metro 外壳的设计令牌。
 *
 * 颜色全部是 `@Composable` 取值，从 [LocalLumiColors] 里那一套外壳配色读；
 * 度量与排版是常量，不随主题变化。这样调用点仍是 `Metro.ContentBg` 这样的写法，
 * 但深浅色与强调色切换会自动跟着走，页面里不必逐处取主题。
 *
 * 注意：`background = { ... }` 这类 lambda 不是组合函数，里面不能直接读令牌，
 * 需要先在外面取出来再用。
 */
object Metro {

    /** 内容区底色。 */
    val ContentBg: Color
        @Composable @ReadOnlyComposable get() = LocalLumiColors.current.metro.content

    /** 标题栏 + 命令行共用底色。 */
    val ChromeBg: Color
        @Composable @ReadOnlyComposable get() = LocalLumiColors.current.metro.chrome

    val TextPrimary: Color
        @Composable @ReadOnlyComposable get() = LocalLumiColors.current.metro.textPrimary

    val TextSecondary: Color
        @Composable @ReadOnlyComposable get() = LocalLumiColors.current.metro.textSecondary

    val TextNav: Color
        @Composable @ReadOnlyComposable get() = LocalLumiColors.current.metro.textNav

    val TextMuted: Color
        @Composable @ReadOnlyComposable get() = LocalLumiColors.current.metro.textMuted

    /** 错误提示文字：与诊断列表里的错误级别同一色。 */
    val ErrorText: Color
        @Composable @ReadOnlyComposable get() = LocalLumiColors.current.metro.errorText

    /** 导航选中行的底色。 */
    val NavSelected: Color
        @Composable @ReadOnlyComposable get() = LocalLumiColors.current.metro.navSelected

    /** 次级高亮：比 [NavSelected] 淡一档的强调色。 */
    val Accent: Color
        @Composable @ReadOnlyComposable get() = LocalLumiColors.current.metro.accentSub

    val Divider: Color
        @Composable @ReadOnlyComposable get() = LocalLumiColors.current.metro.divider

    /** 底部命令栏当前项的底色。 */
    val BarItemSelected: Color
        @Composable @ReadOnlyComposable get() = LocalLumiColors.current.metro.barSelected

    /** 底部工具栏当前视图按钮的底色。 */
    val IconItemSelected: Color
        @Composable @ReadOnlyComposable get() = LocalLumiColors.current.metro.iconSelected

    // ---- 交互状态

    /** 深色内容区条目的悬停底色。 */
    val HoverWash: Color
        @Composable @ReadOnlyComposable get() = LocalLumiColors.current.metro.hoverWash

    /** 亚克力面板内条目的悬停底色。 */
    val NavHover: Color
        @Composable @ReadOnlyComposable get() = LocalLumiColors.current.metro.navHover

    /** 网格中选中图块的底色。 */
    val TileSelected: Color
        @Composable @ReadOnlyComposable get() = LocalLumiColors.current.metro.tileSelected

    /** 网格中图块的悬停底色。 */
    val TileHover: Color
        @Composable @ReadOnlyComposable get() = LocalLumiColors.current.metro.tileHover

    /** 关闭按钮悬停：两种主题都是 Windows 的红。 */
    val CloseHover: Color get() = Color(0xFFC42B1C)

    /** 网格中文件类型图标／文件夹色块的底色。 */
    val TileGlyphBg: Color
        @Composable @ReadOnlyComposable get() = LocalLumiColors.current.metro.glyphSurface

    /** 文件夹图标颜色：深色底上取提亮后的强调色，保证对比度。 */
    val FolderTint: Color
        @Composable @ReadOnlyComposable get() = LocalLumiColors.current.metro.folderTint

    /**
     * 压在强调色上的文字与图标颜色。
     *
     * 由强调色算出来（白或黑取其对比度高者），因此任何强调色下都能达到
     * WCAG AA 的 4.5:1。**不要**在这里用 [TextPrimary]：浅色主题下它是近黑色，
     * 压在深蓝选中行上只有 3.1:1。
     */
    val OnAccent: Color
        @Composable @ReadOnlyComposable get() = LocalLumiColors.current.metro.onAccent

    /** 磁贴底色：与导航选中行同源，都取当前主题的强调色。 */
    val AccentFill: Color
        @Composable @ReadOnlyComposable get() = LocalLumiColors.current.accent

    /** 磁贴操作按钮的底衬：压在彩色底板上，因此两种主题都用白色薄膜。 */
    /**
     * 图块上操作按钮的底衬。
     *
     * 不能用固定的半透明白：白色薄膜压在深色字上会糊成一片。
     * 按底色取前景色（白或黑）再加透明度，两种磁贴上都成立。
     */
    @Composable @ReadOnlyComposable
    fun tileActionWash(fill: Color): Color = LumiContrast.onColor(fill).copy(alpha = 0.20f)

    /** 图标位于彩色图块上，两种主题都用纯白。 */
    val StartGlyphTint: Color get() = Color(0xFFFFFFFF)

    /**
     * 标准外壳底色：悬停时为悬停色，否则透明。
     *
     * Metro 只有一种反馈模型，所以每个单元格都用这些函数取底色，
     * 而不是各自重复同样的二分支 `when`。
     *
     * 颜色在返回 lambda 之前先取好：lambda 本身不是组合函数。
     */
    val HoverBackground: (Boolean) -> Color
        @Composable @ReadOnlyComposable get() {
            val wash = HoverWash
            return { hovered -> if (hovered) wash else Color.Transparent }
        }

    /** 与 [HoverBackground] 相同，但当前项保持实心 [fill]。 */
    @Composable
    @ReadOnlyComposable
    fun selectedBackground(
        selected: Boolean,
        fill: Color,
        hover: Color? = null,
    ): (Boolean) -> Color {
        val wash = hover ?: HoverWash
        return { hovered ->
            when {
                selected -> fill
                hovered -> wash
                else -> Color.Transparent
            }
        }
    }

    /** 控件禁用时恒为透明的 [HoverBackground]。 */
    @Composable
    @ReadOnlyComposable
    fun enabledBackground(enabled: Boolean): (Boolean) -> Color {
        val wash = HoverWash
        return { hovered -> if (enabled && hovered) wash else Color.Transparent }
    }

    // ---- 度量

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

    // ---- 排版
    //
    // 字体族与字号是常量，颜色随主题走。颜色在读取时才写入 TextStyle，
    // 因此样式对象总是对应“当前主题”。

    /**
     * 系统字体栈。
     *
     * CanvasKit 上的 `FontFamily.SansSerif` 可能会去 Google Fonts 下载 Noto 字形，
     * 离线时失败，中文会变成豆腐块。CanvasKit 的 `sans-serif` 由浏览器解析，
     * 因此请求通用字族能让中文字形来自系统而不是远程字体。
     */
    private val sans = FontFamily.SansSerif

    val MenuText: TextStyle
        @Composable @ReadOnlyComposable get() =
            TextStyle(fontFamily = sans, fontSize = 12.sp, color = TextPrimary)

    val NavText: TextStyle
        @Composable @ReadOnlyComposable get() =
            TextStyle(fontFamily = sans, fontSize = 14.sp, color = TextNav)

    val CrumbText: TextStyle
        @Composable @ReadOnlyComposable get() =
            TextStyle(fontFamily = sans, fontSize = 14.sp, color = TextSecondary)

    val CrumbCurrent: TextStyle
        @Composable @ReadOnlyComposable get() =
            TextStyle(fontFamily = sans, fontSize = 14.sp, color = TextPrimary)

    /** 正文：命令栏、设置行、说明文字共用的 14sp 常规字。 */
    val BodyText: TextStyle
        @Composable @ReadOnlyComposable get() =
            TextStyle(fontFamily = sans, fontSize = 14.sp, color = TextPrimary)

    val BodyMuted: TextStyle
        @Composable @ReadOnlyComposable get() = BodyText.copy(color = TextMuted)

    /** 页面标题：比正文大一档，是命令栏上的视觉起点。 */
    val PageTitle: TextStyle
        @Composable @ReadOnlyComposable get() =
            TextStyle(fontFamily = sans, fontSize = 18.sp, color = TextPrimary)

    val TileLabel: TextStyle
        @Composable @ReadOnlyComposable get() = TextStyle(
            fontFamily = sans,
            fontSize = 12.sp,
            lineHeight = 14.sp,
            color = TextPrimary,
        )

    val BarText: TextStyle
        @Composable @ReadOnlyComposable get() =
            TextStyle(fontFamily = sans, fontSize = 14.sp, color = TextPrimary)

    // ---- 开始屏幕

    val StartGroupTitle: TextStyle
        @Composable @ReadOnlyComposable get() =
            TextStyle(fontFamily = sans, fontSize = 15.sp, color = TextPrimary)

    val StartTileCaption: TextStyle
        @Composable @ReadOnlyComposable get() =
            TextStyle(fontFamily = sans, fontSize = 11.sp, color = TextPrimary)

    /** 磁贴字母压在彩色底板上，两种主题都用白色。 */
    val StartGlyphLetter: TextStyle
        @Composable @ReadOnlyComposable get() =
            TextStyle(fontFamily = sans, fontSize = 40.sp, color = Color(0xFFFFFFFF))

    // ---- 项目磁贴

    /**
     * 磁贴标题。
     *
     * 系统开始屏幕的磁贴标题是版面里最重的一档，比正文明显大。
     * 这里用 15sp 半粗，配合两行折行，长项目名也能读全。
     */
    val TileTitle: TextStyle
        @Composable @ReadOnlyComposable get() = TextStyle(
            fontFamily = sans,
            fontSize = 15.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFFFFFFFF),
        )

    /** 磁贴正文：说明文字，比标题弱一档，略微透明。 */
    val TileBody: TextStyle
        @Composable @ReadOnlyComposable get() = TextStyle(
            fontFamily = sans,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            color = Color(0xCCFFFFFF),
        )

    /** 磁贴元信息：语言与时间，三级层次里最弱的一档。 */
    val TileMeta: TextStyle
        @Composable @ReadOnlyComposable get() = TextStyle(
            fontFamily = sans,
            fontSize = 10.sp,
            color = Color(0x99FFFFFF),
        )
}
