package org.tetraploid.lumimultiplatform.ui.design

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * Metro 的字号梯度：对比来自字号而不是字重，小号一律放大字距。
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
        private val monoFamily = FontFamily.Monospace

        /**
         * 一个字号档位：[weight] 与 [letterSpacing] 只有需要时才写明。
         *
         * [lineHeight] 传 null 表示**不设行高**，让行框等于字体自身的
         * ascent + descent。代码编辑器必须这样写：显式加大行高时，
         * Compose 会把字形贴顶排、把 leading 留在下方，行号与代码因此对不齐。
         */
        private fun style(
            size: Number,
            lineHeight: Int? = null,
            weight: FontWeight = FontWeight.Normal,
            letterSpacing: Double = 0.0,
            family: FontFamily = ui,
        ): TextStyle = TextStyle(
            fontFamily = family,
            fontSize = size.toFloat().sp,
            lineHeight = lineHeight?.let { it.sp } ?: TextUnit.Unspecified,
            fontWeight = weight,
            letterSpacing = letterSpacing.em,
        )

        fun default(): LumiTypography = LumiTypography(
            display = style(46, 52, FontWeight.Light, letterSpacing = -0.01),
            title = style(28, 34, FontWeight.Light),
            subtitle = style(20, 26, FontWeight.SemiBold),
            body = style(14, 20),
            bodyStrong = style(14, 20, FontWeight.SemiBold),
            caption = style(12, 16, letterSpacing = 0.04),
            captionStrong = style(12, 16, FontWeight.SemiBold, letterSpacing = 0.08),
            button = style(14, 18, FontWeight.SemiBold),
            // 代码与行号共用这一档：不设行高，行框即字体自身行高，
            // 行号与代码因此天然对齐（参考 LumiCode 编辑器的排版结论）。
            mono = style(14, family = monoFamily),
            monoSmall = style(12, family = monoFamily),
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
