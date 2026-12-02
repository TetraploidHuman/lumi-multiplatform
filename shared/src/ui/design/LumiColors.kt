package org.tetraploid.lumimultiplatform.ui.design

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * Metro 风格的语法高亮配色，与冷色强调色不冲突。
 */
@Immutable
data class LumiSyntaxColors(
    val keyword: Color,
    val string: Color,
    val number: Color,
    val comment: Color,
    val function: Color,
    val type: Color,
    val operator: Color,
    val annotation: Color,
    val plain: Color,
)

/**
 * Metro 外壳专用的配色。
 *
 * 单独一组而不是复用上面的通用令牌：外壳的取值是从参考图逐像素取样来的，
 * 与编辑器/对话框用的语义色并不是同一套（例如分隔线是 #787878 的实色，
 * 而通用 divider 是 8% 的白）。分开之后，两边的取值都能各自保持原样。
 *
 * 深色一列与重构前的 [Metro] 常量逐项一致，因此改造前后画面完全相同；
 * 浅色一列是同一批语义在明亮底上的对应取值。
 */
@Immutable
data class LumiMetroColors(
    val content: Color,
    val chrome: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textNav: Color,
    val textMuted: Color,
    val errorText: Color,
    val navSelected: Color,
    val accentSub: Color,
    val divider: Color,
    val barSelected: Color,
    val iconSelected: Color,
    val hoverWash: Color,
    val navHover: Color,
    val tileSelected: Color,
    val tileHover: Color,
    val glyphSurface: Color,
    val folderTint: Color,
    /**
     * 压在强调色上的文字与图标颜色。
     *
     * 必须由强调色**算**出来，不能沿用主题的主文字色：浅色主题的主文字是近黑色，
     * 压到深蓝选中行上对比度只有 3.1:1，远低于 WCAG 的 4.5:1。
     */
    val onAccent: Color,
)

/**
 * 设计令牌：只描述语义，不出现具体控件名。
 * 通过 [LocalLumiColors] 下发，强调色可运行时替换（Win10 允许用户自选强调色）。
 */
@Immutable
data class LumiColors(
    val isDark: Boolean,
    val base: Color,
    val surface: Color,
    val layer: Color,
    val layerAlt: Color,
    val divider: Color,
    val hover: Color,
    val pressed: Color,
    val accent: Color,
    /**
     * 小面积强调色：primary 角色，比 [accent] 的容器色更深（深色主题则更亮）。
     *
     * 用于光标、输入框下划线、图标这类「一两像素宽」的元素。
     * [accent] 是容器角色，浅色主题下接近白底，画一根细线根本看不见。
     */
    val accentStrong: Color,
    val accentPressed: Color,
    val accentSubtle: Color,
    val onAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val error: Color,
    val warning: Color,
    val success: Color,
    val editorBackground: Color,
    val gutterBackground: Color,
    val currentLine: Color,
    val selection: Color,
    /** 编辑器的方块光标：实心大块，因此沿用强调色本身（容器色）。 */
    val caret: Color,
    val syntax: LumiSyntaxColors,
    /** 查找命中的底色（非当前项）。 */
    val findMatch: Color,
    /** 当前选中的那一处命中的底色。 */
    val findCurrent: Color,
    /** 当前命中底色上的文字：压在高饱和底上必须自己算，不能沿用语法色。 */
    val findCurrentText: Color,
    /** Metro 外壳那一套取值。 */
    val metro: LumiMetroColors,
) {
    /**
     * 换一套强调色。
     *
     * 传色位而不是色值：深浅两个主题的取值由 [LumiAccents.Bucket] 按 MD3 的
     * tone 表算好，调用方（设置页、持久化层）只关心「哪个色位」。
     */
    fun withAccent(bucket: LumiAccents.Bucket): LumiColors {
        // 界面里的色块（选中行、开关、磁贴）面积大，按 MD3 的容器角色取值：
        // 深色主题 tone 30 + 文字 tone 90，浅色主题 tone 90 + 文字 tone 10。
        // 这样色块与文字都被规范钉死，不必再逐个试。
        val accent = bucket.of(isDark, forContainer = true)
        val onAccent = bucket.on(isDark, forContainer = true)
        // 小面积元素（下划线、图标）走 primary 角色：
        // 容器色是「大块浅底」，拿它画一根一像素的线条必然看不清。
        val accentStrong = bucket.of(isDark, forContainer = false)
        return copy(
            accent = accent,
            accentStrong = accentStrong,
            accentPressed = LumiTone.atTone(accent, LumiTone.toneOf(accent) - 8),
            accentSubtle = accent.copy(alpha = if (isDark) 0.22f else 0.12f),
            selection = accent.copy(alpha = if (isDark) 0.35f else 0.26f),
            caret = accent,
            onAccent = onAccent,
            findMatch = accent.copy(alpha = if (isDark) 0.22f else 0.14f),
            // 当前命中要在一堆同类色块里跳出来：不透明底 + 保证可读的对比文字。
            findCurrent = accent,
            findCurrentText = onAccent,
            // 强调色一换，外壳里所有由它派生的项必须一起走，
            // 否则会留下上一套主题的颜色。
            metro = metro.copy(
                navSelected = accent,
                accentSub = LumiTone.atTone(accent, LumiTone.toneOf(accent) + 10),
                barSelected = accent.copy(alpha = if (isDark) 0.20f else 0.14f),
                tileSelected = accent.copy(alpha = if (isDark) 0.20f else 0.14f),
                folderTint = if (isDark) LumiTone.atTone(accent, 80.0) else accent,
                onAccent = onAccent,
            ),
        )
    }

    companion object {
        /**
         * 一套主题。
         *
         * 深浅两版逐项并排给出：同一个令牌在一行里同时写明深色与浅色取值，
         * 因此新增令牌时不会出现只改了一个主题的漂移。
         *
         * [accent] 是色桶而不是单个色值：同一个色相在深色底上要提亮、
         * 在浅色底上要压深才能都有足够对比度，所以由 [accentFor] 先挑出这一主题的版本。
         */
        fun of(
            isDark: Boolean,
            accent: () -> Color = LumiAccents.defaultFor(isDark),
        ): LumiColors {
            val accent = accent()
            // 强调色的文字按 MD3 的 tone 表取，而不是现场比较黑白：
            // 规范保证 tone(10/90) 压在 tone(90/30) 上必然达到 AA 以上。
            val onAccent = LumiAccents.Default.on(isDark, forContainer = true)
        // primary 角色：同一色相、更极端的 tone（深色主题更亮、浅色主题更深）。
        // 输入框下划线这类一两像素宽的线条用它，容器色在白底上根本看不见。
        val strong = LumiTone.atTone(accent, if (isDark) 80.0 else 40.0)
            return LumiColors(
                isDark = isDark,
                base = shade(isDark, Color(0xFF000000), Color(0xFFFFFFFF)),
                surface = shade(isDark, Color(0xFF1F1F1F), Color(0xFFF2F2F2)),
                layer = shade(isDark, Color(0xFF272727), Color(0xFFFFFFFF)),
                layerAlt = shade(isDark, Color(0xFF303030), Color(0xFFE6E6E6)),
                divider = shade(isDark, Color(0x14FFFFFF), Color(0x1A000000)),
                hover = shade(isDark, Color(0x0FFFFFFF), Color(0x0A000000)),
                pressed = shade(isDark, Color(0x1FFFFFFF), Color(0x14000000)),
                accent = accent,
                accentStrong = strong,
                accentPressed = LumiTone.atTone(accent, LumiTone.toneOf(accent) - 8),
                accentSubtle = accent.copy(alpha = if (isDark) 0.22f else 0.12f),
                onAccent = onAccent,
                textPrimary = shade(isDark, Color(0xFFFFFFFF), Color(0xFF000000)),
                textSecondary = shade(isDark, Color(0x99FFFFFF), Color(0x99000000)),
                textTertiary = shade(isDark, Color(0x61FFFFFF), Color(0x61000000)),
                error = shade(isDark, Color(0xFFE81123), Color(0xFFC42B1C)),
                warning = shade(isDark, Color(0xFFFFB900), Color(0xFF9D5D00)),
                success = shade(isDark, Color(0xFF107C10), Color(0xFF0F7B0F)),
                editorBackground = shade(isDark, Color(0xFF1B1B1B), Color(0xFFFFFFFF)),
                gutterBackground = shade(isDark, Color(0xFF1B1B1B), Color(0xFFF2F2F2)),
                currentLine = shade(isDark, Color(0x0FFFFFFF), Color(0x08000000)),
                selection = accent.copy(alpha = if (isDark) 0.35f else 0.26f),
                // 编辑器方块光标沿用强调色本身：它是实心大块，
                // 换任何其他 tone 都会与主题色块脱节。
                caret = accent,
                findMatch = accent.copy(alpha = if (isDark) 0.22f else 0.14f),
                findCurrent = accent,
                findCurrentText = onAccent,
                metro = metroColors(isDark, accent),
                syntax = if (isDark) DarkSyntax else LightSyntax,
            )
        }

        fun dark(accent: () -> Color = LumiAccents.defaultFor(isDark = true)): LumiColors =
            of(isDark = true, accent = accent)

        fun light(accent: () -> Color = LumiAccents.defaultFor(isDark = false)): LumiColors =
            of(isDark = false, accent = accent)
    }
}

/** 深色与浅色之间二选一，让每个令牌的两种取值留在同一行。 */
private fun shade(dark: Boolean, whenDark: Color, whenLight: Color): Color =
    if (dark) whenDark else whenLight

/**
 * 外壳配色。
 *
 * 深色一列就是重构前 `Metro` 里那些常量，因此深色主题的画面与改造前一致；
 * 浅色一列是同一批语义在明亮底上的对应取值。
 * 由强调色派生的项在这里一并算好，切换强调色时整套跟着变色。
 */
private fun metroColors(isDark: Boolean, accent: Color): LumiMetroColors = LumiMetroColors(
    content = shade(isDark, Color(0xFF1F1F1F), Color(0xFFF7F7F7)),
    chrome = shade(isDark, Color(0xFF262626), Color(0xFFEDEDED)),
    textPrimary = shade(isDark, Color(0xFFFFFFFF), Color(0xFF1A1A1A)),
    textSecondary = shade(isDark, Color(0xFFCCCCCC), Color(0xFF3A3A3A)),
    textNav = shade(isDark, Color(0xFFECECEA), Color(0xFF1A1A1A)),
    textMuted = shade(isDark, Color(0xFF989896), Color(0xFF6B6B6B)),
    errorText = shade(isDark, Color(0xFFE06C75), Color(0xFFC42B1C)),
    navSelected = accent,
    accentSub = LumiTone.atTone(accent, LumiTone.toneOf(accent) + 10),
    divider = shade(isDark, Color(0xFF787878), Color(0xFFB8B8B8)),
    barSelected = accent.copy(alpha = if (isDark) 0.20f else 0.14f),
    iconSelected = shade(isDark, Color(0xFF262626), Color(0xFFDEDEDE)),
    hoverWash = shade(isDark, Color(0x14FFFFFF), Color(0x14000000)),
    navHover = shade(isDark, Color(0x1FFFFFFF), Color(0x1A000000)),
    tileSelected = accent.copy(alpha = if (isDark) 0.20f else 0.14f),
    tileHover = shade(isDark, Color(0x14FFFFFF), Color(0x14000000)),
    glyphSurface = shade(isDark, Color(0xFF2A2A2A), Color(0xFFE4E4E4)),
    folderTint = if (isDark) LumiTone.atTone(accent, 80.0) else accent,
    // 压在强调色块上的文字同样按 MD3 的容器角色取。
    onAccent = LumiAccents.Default.on(isDark, forContainer = true),
)

/** 深色语法配色：沿用 Visual Studio 的深色主题取值。 */
private val DarkSyntax = LumiSyntaxColors(
    keyword = Color(0xFF569CD6),
    string = Color(0xFFCE9178),
    number = Color(0xFFB5CEA8),
    comment = Color(0xFF6A9955),
    function = Color(0xFFDCDCAA),
    type = Color(0xFF4EC9B0),
    operator = Color(0xFFD4D4D4),
    annotation = Color(0xFFC586C0),
    plain = Color(0xFFD4D4D4),
)

/** 浅色语法配色：同样的九个语义槽位，换成浅底上可读的取值。 */
private val LightSyntax = LumiSyntaxColors(
    keyword = Color(0xFF0000FF),
    string = Color(0xFFA31515),
    number = Color(0xFF098658),
    comment = Color(0xFF008000),
    function = Color(0xFF795E26),
    type = Color(0xFF267F99),
    operator = Color(0xFF000000),
    annotation = Color(0xFFAF00DB),
    plain = Color(0xFF1F1F1F),
)

/**
 * 主题强调色。
 *
 * 这里只保存**色相种子**（seed），深浅两版由 [LumiTone] 按 Material Design 3
 * 的规范机械地算出来，不再逐个人手挑亮度。
 *
 * MD3（`typescript/scheme/scheme.ts`）里相关角色的 tone 分配：
 *
 * | 角色 | 浅色主题 | 深色主题 |
 * |---|---|---|
 * | primary | 40 | 80 |
 * | onPrimary | 100 | 20 |
 * | primaryContainer | 90 | 30 |
 * | onPrimaryContainer | 10 | 90 |
 *
 * 关键点：MD3 的深色主题给 `onPrimary` 用的是 **tone 20（深色文字）**，
 * 也就是「亮色块 + 深色文字」。这不是随手决定，而是为了让强调色在深色底上
 * 依然醒目——若把强调色压暗去迁就白字，色块就会糊进背景。
 *
 * 因此这里照搬规范：深色主题的色块取 tone 80，文字取 tone 20。
 */
object LumiAccents {

    /** 一个色位：种子的色相决定深浅两版，彩度由规范给定的 tone 裁剪。 */
    data class Bucket(val seed: Color) {
        /** 色块底色。@param forContainer true 时取容器角色的 tone（面积大的块）。 */
        fun of(isDark: Boolean, forContainer: Boolean = false): Color = when {
            forContainer && isDark -> LumiTone.atTone(seed, 30.0)
            forContainer -> LumiTone.atTone(seed, 90.0)
            isDark -> LumiTone.atTone(seed, 80.0)
            else -> LumiTone.atTone(seed, 40.0)
        }

        /** 压在 [of] 那个底色上的文字。 */
        fun on(isDark: Boolean, forContainer: Boolean = false): Color = when {
            forContainer && isDark -> LumiTone.atTone(seed, 90.0)
            forContainer -> LumiTone.atTone(seed, 10.0)
            isDark -> LumiTone.atTone(seed, 20.0)
            else -> LumiTone.atTone(seed, 100.0)
        }
    }

    /** 界面外壳的默认蓝色，与原取样值 #5B92C0 同色相。 */
    val Shell = Bucket(Color(0xFF5B92C0))

    val WindowsBlue = Bucket(Color(0xFF0078D7))
    val Cobalt = Bucket(Color(0xFF0050EF))
    val Teal = Bucket(Color(0xFF00B7C3))
    val Green = Bucket(Color(0xFF107C10))
    val Orange = Bucket(Color(0xFFEA4300))
    val Red = Bucket(Color(0xFFE81123))
    val Purple = Bucket(Color(0xFF7160E8))

    /** 选择器里的排列顺序。第一项是默认。 */
    val All: List<Bucket> = listOf(
        Shell,
        WindowsBlue,
        Cobalt,
        Teal,
        Green,
        Orange,
        Red,
        Purple,
    )

    val Default: Bucket = Shell

    /**
     * 深色或浅色主题的默认强调色，作为 `LumiColors.of` 的默认参数。
     *
     * 必须与 [LumiColors.withAccent] 取同一个角色，否则 `LumiColors.dark()` 与
     * `LumiColors.dark().withAccent(Default)` 会给出两种不同的颜色。
     */
    fun defaultFor(isDark: Boolean): () -> Color = { Default.of(isDark, forContainer = true) }

    /**
     * 名字与色位的对照表。
     *
     * 持久化时存名字：色值将来微调不应让用户的设置失效，配置文件也保持可读。
     */
    private val registry: Map<String, Bucket> = mapOf(
        "Shell" to Shell,
        "WindowsBlue" to WindowsBlue,
        "Cobalt" to Cobalt,
        "Teal" to Teal,
        "Green" to Green,
        "Orange" to Orange,
        "Red" to Red,
        "Purple" to Purple,
    )

    fun nameOf(bucket: Bucket): String =
        registry.entries.firstOrNull { it.value == bucket }?.key ?: "Shell"

    fun byName(name: String): Bucket? = registry[name]
}

val LocalLumiColors = staticCompositionLocalOf { LumiColors.dark() }
