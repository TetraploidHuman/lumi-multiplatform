package org.tetraploid.lumimultiplatform.ui.design

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * 代码编辑器的排版与缩进参数，缩进相关取值照搬 IntelliJ IDEA 的默认设置：
 *
 * - 字体 JetBrains Mono、行距 1.2（IDEA 默认字号是 13，这里放大到 15 便于阅读）
 * - Tab 宽度 4、缩进 4、续行缩进 8，用空格而不是制表符
 * - 右边距 120 列，超出时画一条参考线
 *
 * 之所以把这些值集中成数据而不是散在各处的字面量：编辑器的行号、高亮带、
 * 制表位与参考线必须共用同一套数字，任何一处单独改动都会让它们错位。
 */
@Immutable
data class LumiEditorMetrics(
    val fontSize: Int = 15,
    val lineHeightRatio: Double = 1.2,
    val tabSize: Int = 4,
    val indentSize: Int = 4,
    val continuationIndent: Int = 8,
    val rightMargin: Int = 120,
    /**
     * 是否让长行自动折行。
     *
     * 折行打开后文本域不再横向滚动；行号槽与当前行高亮改为按**布局行**定位，
     * 因为一个源码行可能被排成多条布局行。
     */
    val softWrap: Boolean = false,
) {
    /** 实际行高；IDEA 的「行距 1.2」是相对字号的比例。 */
    val lineHeight: Double get() = fontSize * lineHeightRatio

    /** Tab 键推进到下一个制表位的空格数。 */
    fun spacesToNextTabStop(column: Int): Int =
        tabSize - column.coerceAtLeast(0) % tabSize
}

/**
 * Metro 的字号梯度：对比来自字号而不是字重，小号一律放大字距。
 *
 * [code] 是代码字体族，由 [LumiTheme] 从打包资源里注入，
 * 这样排版令牌本身不依赖 Composable 上下文，便于在测试里直接构造。
 */
@Immutable
data class LumiTypography(
    val display: TextStyle,
    val title: TextStyle,
    val subtitle: TextStyle,
    val body: TextStyle,
    val bodyStrong: TextStyle,
    val caption: TextStyle,
    val captionStrong: TextStyle,
    val button: TextStyle,
    val mono: TextStyle,
    val monoSmall: TextStyle,
) {
    companion object {
        private val ui = FontFamily.SansSerif

        /**
         * 一个字号档位：[weight] 与 [letterSpacing] 只有需要时才写明。
         *
         * [lineHeight] 传 null 表示**不设行高**，让行框等于字体自身的
         * ascent + descent；代码档位则显式给出 IDEA 的行距，
         * 并用 [LineHeightStyle] 把多出来的空间平分到上下，
         * 字形因此保持垂直居中，不会贴顶。
         */
        private fun style(
            size: Number,
            lineHeight: Number? = null,
            weight: FontWeight = FontWeight.Normal,
            letterSpacing: Double = 0.0,
            family: FontFamily = ui,
        ): TextStyle = TextStyle(
            fontFamily = family,
            fontSize = size.toFloat().sp,
            lineHeight = lineHeight?.let { it.toFloat().sp } ?: TextUnit.Unspecified,
            fontWeight = weight,
            letterSpacing = letterSpacing.em,
        )

        /**
         * [code] 为 null 时回落到系统等宽字体，保证没有资源的环境
         * （例如纯逻辑测试）也能构造出排版令牌。
         *
         * [ui] 由 [LumiTheme] 注入：Web 端必须带上随包的中文字体，
         * 否则汉字没有字形可用。
         */
        fun default(
            code: FontFamily? = null,
            metrics: LumiEditorMetrics = LumiEditorMetrics(),
            ui: FontFamily = FontFamily.SansSerif,
        ): LumiTypography {
            val codeFamily = code ?: FontFamily.Monospace
            val codeLineHeight = metrics.lineHeight
            return LumiTypography(
                display = style(46, 52, FontWeight.Light, letterSpacing = -0.01, family = ui),
                title = style(28, 34, FontWeight.Light, family = ui),
                subtitle = style(20, 26, FontWeight.SemiBold, family = ui),
                body = style(14, 20, family = ui),
                bodyStrong = style(14, 20, FontWeight.SemiBold, family = ui),
                caption = style(12, 16, letterSpacing = 0.04, family = ui),
                captionStrong = style(12, 16, FontWeight.SemiBold, letterSpacing = 0.08, family = ui),
                button = style(14, 18, FontWeight.SemiBold, family = ui),
                // 代码与行号共用这一档：字号与行高都来自 IDEA 的默认设置。
                // 行高显式给出后靠 LineHeightStyle 居中分配，字形仍在行框中央。
                // 中文注释由平台回退处理：桌面走系统字族，Web 字形回退到随包的
                // Noto Sans SC —— 这里不做合成，`FontFamily(...)` 只接受资源字体。
                mono = style(
                    metrics.fontSize,
                    codeLineHeight,
                    family = codeFamily,
                ).copy(lineHeightStyle = CodeLineHeightStyle),
                monoSmall = style(
                    metrics.fontSize - 1,
                    metrics.lineHeight - metrics.lineHeightRatio,
                    family = codeFamily,
                ).copy(lineHeightStyle = CodeLineHeightStyle),
            )
        }

        /**
         * 行高多出的空间上下平分；不裁剪 ascent/descent，避免切到字形。
         *
         * 只在代码正文上用。行号必须改用 [GutterLineHeightStyle]：
         * 正文带 `Trim.None` 时首行的 ascent 会比实测行距多出一截，
         * 行号槽若照抄这个样式并按行距累加，两套坐标会以每行约 2px 的差
         * 越错越开（第 17 行就能看出半行）。裁剪掉首行顶、末行底之后，
         * 行框高度就等于行距，与行号槽的算法一致。
         */
        private val CodeLineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.None,
        )

        /**
         * 行号用的行高样式：与正文同字号、同行距，但把首行顶与末行底裁掉，
         * 使「一行 = 一个行距」。行号槽正是按行距逐行累加的。
         */
        val GutterLineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.Both,
        )
    }
}

/**
 * 度量令牌：4dp 栅格、直角、Metro 允许的最小点击区域。
 */
@Immutable
data class LumiDimens(
    val grid: Int = 4,
    val commandBarHeight: Int = 48,
    val pivotHeight: Int = 40,
    val navPaneWidth: Int = 280,
    val navRailWidth: Int = 48,
    val statusBarHeight: Int = 24,
    val touchTarget: Int = 40,
    val gutterWidth: Int = 52,
    val hairline: Int = 1,
    val accentStripe: Int = 4,
)

val LocalLumiTypography = staticCompositionLocalOf { LumiTypography.default() }
val LocalLumiDimens = staticCompositionLocalOf { LumiDimens() }
val LocalLumiEditorMetrics = staticCompositionLocalOf { LumiEditorMetrics() }
